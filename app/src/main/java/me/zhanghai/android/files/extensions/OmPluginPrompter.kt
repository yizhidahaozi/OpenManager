/*
 * Copyright (c) 2026 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.extensions

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.NotificationIds
import me.zhanghai.android.files.ui.isUiAlive
import me.zhanghai.android.files.util.NotificationChannelTemplate
import me.zhanghai.android.files.util.NotificationTemplate
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

val pluginQuestionNotificationTemplate =
    NotificationTemplate(
        NotificationChannelTemplate(
            "plugin_question",
            R.string.om_plugin_question_channel,
            NotificationManagerCompat.IMPORTANCE_HIGH,
            showBadge = true
        ),
        colorRes = R.color.color_primary,
        smallIcon = R.drawable.notification_icon,
        category = NotificationCompat.CATEGORY_ALARM,
        priority = NotificationCompat.PRIORITY_HIGH
    )

/**
 * The questions of a [PluginService]: a dialog on the screen of the plugin, and a notification when
 * the person is somewhere else. One at a time; without an answer it is no.
 */
object OmPluginPrompter {
    private const val TIMEOUT_SECONDS = 90L
    private const val ACTION_ANSWER = "me.zhanghai.android.files.extensions.action.ANSWER"
    private const val EXTRA_ID = "id"
    private const val EXTRA_ANSWER = "answer"

    private class Question(val id: Long, val manifest: OmPluginManifest, val title: String, val text: String, val more: String?, val yes: String, val no: String?) {
        private val latch = CountDownLatch(1)
        @Volatile
        private var answer = PluginService.NO
        var dialog: AlertDialog? = null

        @Synchronized
        fun answer(value: Int) {
            if (latch.count == 0L) return
            answer = value
            latch.countDown()
        }

        fun await(): Int = if (latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) answer else PluginService.NO
        val isAnswered: Boolean get() = latch.count == 0L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val turn = ReentrantLock(true)
    private var lastId = System.currentTimeMillis()
    @Volatile
    private var current: Question? = null
    private var screen: WeakReference<OmPluginScreenActivity>? = null

    fun ask(context: Context, manifest: OmPluginManifest, title: String, text: String, more: String?, yes: String, no: String?): Int {
        turn.lockInterruptibly()
        val question = Question(++lastId, manifest, title, text, more, yes, no)
        try {
            current = question
            handler.post {
                val activity = screen?.get()?.takeIf { it.isUiAlive }
                if (activity != null) show(activity, question) else notify(context, question)
            }
            return question.await()
        } finally {
            // Also when the one that asked is gone.
            question.answer(PluginService.NO)
            current = null
            turn.unlock()
            handler.post {
                runCatching { question.dialog?.dismiss() }
                if (current == null) NotificationManagerCompat.from(context).cancel(NotificationIds.PLUGIN_QUESTION)
            }
        }
    }

    fun cancelAll() {
        current?.answer(PluginService.NO)
    }

    /** The screen of a plugin is in front: what was being asked is asked there. */
    internal fun attach(activity: OmPluginScreenActivity) {
        screen = WeakReference(activity)
        current?.let { show(activity, it) }
    }

    internal fun detach(activity: OmPluginScreenActivity) {
        if (screen?.get() !== activity) return
        screen = null
        val question = current ?: return
        runCatching { question.dialog?.dismiss() }
        question.dialog = null
        if (!question.isAnswered) notify(activity.applicationContext, question)
    }

    private fun show(activity: OmPluginScreenActivity, question: Question) {
        if (question.isAnswered || question.dialog?.isShowing == true) return
        NotificationManagerCompat.from(activity).cancel(NotificationIds.PLUGIN_QUESTION)
        question.dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(question.title)
            .setMessage(question.text)
            .setCancelable(false)
            .setPositiveButton(question.yes) { _, _ -> question.answer(PluginService.YES) }
            .apply { question.no?.let { setNegativeButton(it) { _, _ -> question.answer(PluginService.NO) } } }
            .apply { question.more?.let { setNeutralButton(it) { _, _ -> question.answer(PluginService.MORE) } } }
            .show()
    }

    private fun notify(context: Context, question: Question) {
        if (question.isAnswered) return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun action(answer: Int, label: String, icon: Int) = NotificationCompat.Action.Builder(
            icon, label,
            PendingIntent.getBroadcast(
                context, 60 + answer,
                Intent(context, AnswerReceiver::class.java).setAction(ACTION_ANSWER)
                    .putExtra(EXTRA_ID, question.id).putExtra(EXTRA_ANSWER, answer),
                flags
            )
        )
            // Who finds the phone locked cannot allow anything.
            .setAuthenticationRequired(answer != PluginService.NO)
            .build()
        val open = OmPluginScreenActivity.createIntent(context, question.manifest.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = pluginQuestionNotificationTemplate.createBuilder(context)
            .setContentTitle(question.title)
            .setContentText(question.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(question.text))
            .setContentIntent(PendingIntent.getActivity(context, 51, open, flags))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .apply { question.no?.let { addAction(action(PluginService.NO, it, R.drawable.close_icon_white_24dp)) } }
            .addAction(action(PluginService.YES, question.yes, R.drawable.check_icon_control_normal_24dp))
            .apply { question.more?.let { addAction(action(PluginService.MORE, it, R.drawable.check_icon_control_normal_24dp)) } }
            .setTimeoutAfter(TIMEOUT_SECONDS * 1000)
            .build()
        val manager = NotificationManagerCompat.from(context)
        // Nobody would see it: there is no need to wait for them.
        if (!manager.areNotificationsEnabled()) return question.answer(PluginService.NO)
        try {
            manager.notify(NotificationIds.PLUGIN_QUESTION, notification)
        } catch (e: SecurityException) {
            question.answer(PluginService.NO)
        }
    }

    class AnswerReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val question = current ?: return
            // An old notification does not answer another question.
            if (intent.action == ACTION_ANSWER && intent.getLongExtra(EXTRA_ID, 0) == question.id) {
                question.answer(intent.getIntExtra(EXTRA_ANSWER, PluginService.NO))
            }
        }
    }
}
