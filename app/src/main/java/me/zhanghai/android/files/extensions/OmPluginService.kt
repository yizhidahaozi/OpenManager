/*
 * Copyright (c) 2026 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.extensions

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.NotificationIds
import me.zhanghai.android.files.compat.mainExecutorCompat
import me.zhanghai.android.files.compat.stopForegroundCompat
import me.zhanghai.android.files.util.NotificationChannelTemplate
import me.zhanghai.android.files.util.NotificationTemplate
import me.zhanghai.android.files.util.WakeWifiLock
import java.util.concurrent.Executors

val pluginServiceNotificationTemplate =
    NotificationTemplate(
        NotificationChannelTemplate(
            "plugin_service",
            R.string.om_plugin_service_channel,
            NotificationManagerCompat.IMPORTANCE_LOW,
            showBadge = false
        ),
        colorRes = R.color.color_primary,
        smallIcon = R.drawable.notification_icon,
        ongoing = true,
        onlyAlertOnce = true,
        category = NotificationCompat.CATEGORY_SERVICE,
        priority = NotificationCompat.PRIORITY_LOW
    )

/** Keeps the [PluginService] of a plugin going in the background until the person stops it. */
class OmPluginService : Service() {
    class Status(val pluginId: String?, val isRunning: Boolean, val text: String, val error: String?)

    // One after the other: what starts slowly is stopped once it has started.
    private val executor = Executors.newSingleThreadExecutor()
    private var plugin: PluginService? = null
    @Volatile
    private var manifest: OmPluginManifest? = null
    @Volatile
    private var isDestroyed = false
    private lateinit var wakeWifiLock: WakeWifiLock

    override fun onCreate() {
        super.onCreate()
        wakeWifiLock = WakeWifiLock(OmPluginService::class.java.simpleName)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        OmPluginManager.initialize(this)
        val chosen = OmPluginManager.installedPlugins()
            .firstOrNull { it.manifest.id == intent?.getStringExtra(EXTRA_PLUGIN) }?.manifest
        val current = manifest
        // Always: what is started like this has some seconds to be in the foreground.
        startForeground(NotificationIds.PLUGIN_SERVICE, buildNotification(current ?: chosen, ""))
        if (intent?.action == ACTION_STOP || chosen == null && current == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (current != null || chosen == null) {
            _status.value?.let { update(it.text) }
            return START_NOT_STICKY
        }
        manifest = chosen
        setAwake(!OmPluginCode.rests(chosen.code))
        _status.value = Status(chosen.id, false, "", null)
        executor.execute {
            val error = try {
                plugin = OmPluginCode.loadService(applicationContext, chosen)
                plugin!!.start(host)
                null
            } catch (e: Exception) {
                e.message ?: e.toString()
            }
            mainExecutorCompat.execute {
                if (isDestroyed) return@execute
                _status.value = Status(chosen.id, error == null, _status.value!!.text, error)
                if (error != null) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isDestroyed = true
        OmPluginPrompter.cancelAll()
        executor.execute {
            runCatching { plugin?.stop() }
            plugin = null
            // Stopped because it was removed: what it wrote until now goes away too.
            manifest?.takeIf { m -> OmPluginManager.installedPlugins().none { it.manifest.id == m.id } }
                ?.let { OmPluginCode.forget(applicationContext, it.code) }
        }
        executor.shutdown()
        setAwake(false)
        stopForegroundCompat(ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Why it did not start is still told.
        _status.value = Status(null, false, "", _status.value?.error)
    }

    private fun setAwake(isAwake: Boolean) = synchronized(wakeWifiLock) { wakeWifiLock.isAcquired = isAwake && !isDestroyed }

    private val host = object : PluginService.Host {
        override fun context(): Context = applicationContext

        override fun awake(isAwake: Boolean) = setAwake(isAwake)

        override fun status(text: String) = mainExecutorCompat.execute { if (!isDestroyed) update(text) }

        override fun ask(title: String, text: String, more: String?): Int =
            ask(title, text, more, getString(R.string.om_guard_allow), getString(R.string.om_guard_block))

        override fun ask(title: String, text: String, more: String?, yes: String, no: String?): Int =
            OmPluginPrompter.ask(applicationContext, manifest!!, title, text, more, yes, no)
    }

    private fun update(text: String) {
        val status = _status.value!!
        _status.value = Status(status.pluginId, status.isRunning, text, status.error)
        startForeground(NotificationIds.PLUGIN_SERVICE, buildNotification(manifest, text))
    }

    private fun buildNotification(manifest: OmPluginManifest?, text: String): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val stop = PendingIntent.getService(this, 1, Intent(this, OmPluginService::class.java).setAction(ACTION_STOP), flags)
        return pluginServiceNotificationTemplate.createBuilder(this)
            .setContentTitle(manifest?.name ?: getString(R.string.app_name))
            .setContentText(text.ifEmpty { getString(R.string.loading) })
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.ifEmpty { getString(R.string.loading) }))
            .apply {
                if (manifest != null) {
                    val open = OmPluginScreenActivity.createIntent(this@OmPluginService, manifest.id)
                    setContentIntent(PendingIntent.getActivity(this@OmPluginService, 50, open, flags))
                }
                // Over the lock screen it is not told what is connected.
                setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                // Shown at once: it is what the person has just turned on.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) foregroundServiceBehavior = NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
            }
            .addAction(R.drawable.stop_icon_white_24dp, getString(R.string.stop), stop)
            .build()
    }

    companion object {
        private const val ACTION_STOP = "me.zhanghai.android.files.extensions.action.STOP_PLUGIN"
        private const val EXTRA_PLUGIN = "om.plugin"

        private val _status = MutableLiveData(Status(null, false, "", null))
        val status: LiveData<Status> get() = _status

        /** From something the person sees or has just touched. */
        fun start(context: Context, pluginId: String) = ContextCompat.startForegroundService(
            context, Intent(context, OmPluginService::class.java).putExtra(EXTRA_PLUGIN, pluginId)
        )

        fun stop(context: Context) {
            context.stopService(Intent(context, OmPluginService::class.java))
        }

        /** Only if it is the one of this plugin. */
        fun stop(context: Context, pluginId: String) {
            if (status.value?.pluginId == pluginId) stop(context)
        }
    }
}
