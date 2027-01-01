/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.format.Formatter
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java8.nio.file.Path
import me.zhanghai.android.files.extensions.OmPluginManager
import me.zhanghai.android.files.extensions.OmPluginScreenActivity
import me.zhanghai.android.files.extensions.OmPluginService
import me.zhanghai.android.files.extensions.PluginScreen
import java.io.File
import java.util.concurrent.Executors

/** Receiving, what is going to be sent, the devices of the network to send it to, and how it goes. */
class LocalSendScreen : PluginScreen {
    private lateinit var host: PluginScreen.Host
    private lateinit var activity: Activity
    private lateinit var node: Node
    private lateinit var views: Views
    private val main = Handler(Looper.getMainLooper())
    @Volatile
    private var isOpen = false
    private val observer = Observer<OmPluginService.Status> { show() }
    private val rows = HashMap<Transfer, Views.Progress>()

    private var isCounting = false

    override fun open(host: PluginScreen.Host) {
        this.host = host
        activity = host.activity()
        node = Node.get(activity)
        views = Views(activity)
        isOpen = true
        val chosen = OmPluginScreenActivity.chosenFiles
        if (chosen.isNotEmpty()) {
            OmPluginScreenActivity.chosenFiles = emptyList()
            count(chosen)
        }
        host.busy(Texts.LOOKING.get())
        // Also when it comes back, and not while something else is in front.
        (activity as LifecycleOwner).lifecycle.addObserver(life)
    }

    private val life = object : LifecycleEventObserver {
        override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
            if (event == Lifecycle.Event.ON_START) start() else if (event == Lifecycle.Event.ON_STOP) stop()
        }
    }
    @Volatile
    private var isStarted = false
    // One after the other: what was started is always let go.
    private val order = Executors.newSingleThreadExecutor()

    private fun start() {
        isStarted = true
        order.execute {
            val error = runCatching { node.use(this) }.exceptionOrNull()
            main.post {
                if (!isStarted) return@post
                // What is there can be the wait, or the error of another time.
                shown = null
                if (error != null) {
                    host.clear()
                    host.card(PluginScreen.BAD, "LocalSend", error.message ?: error.toString())
                    return@post
                }
                node.onChange = ::showSoon
                OmPluginService.status.observeForever(observer)
                node.look(false)
            }
        }
    }

    private fun stop() {
        isStarted = false
        // Not what counts the files, which goes on.
        main.removeCallbacks(showLater)
        main.removeCallbacks(tick)
        node.onChange = null
        OmPluginService.status.removeObserver(observer)
        order.execute { node.release(this) }
    }

    override fun close() {
        isOpen = false
        (activity as LifecycleOwner).lifecycle.removeObserver(life)
        if (isStarted) stop()
        order.shutdown()
    }

    /** What is going to be sent stays when the phone is turned. */
    private fun count(paths: List<Path>) {
        isCounting = true
        chosen = null
        val resolver = Chosen.Counter(paths)
        Thread({
            val result = resolver.count()
            main.post {
                isCounting = false
                chosen = result
                if (isOpen) show()
            }
        }, "om-localsend-count").start()
    }

    private val showLater = Runnable { show() }

    /** Many changes at once are shown once. */
    private fun showSoon() {
        main.removeCallbacks(showLater)
        main.postDelayed(showLater, 120)
    }

    /** What is on the screen now. */
    private var shown: List<Any?>? = null

    /**
     * Only what is new is drawn again: a finger that is on a row when it is taken away touches
     * nothing, and while something is sent this is called each second.
     */
    private fun show() {
        if (!isOpen) return
        val store = node.store
        val status = OmPluginService.status.value!!
        val state = listOf(
            isCounting, chosen, node.devices, node.transfers.map { it to it.state }, node.lastReceived, node.isReceiving, status.pluginId,
            status.error, store.alias, store.folder, store.pin, Discovery.ownAddresses()
        )
        if (state == shown) return
        shown = state
        host.clear()
        rows.clear()
        showReceive()

        host.heading(Texts.TO_SEND.get())
        val chosen = chosen
        val what = when {
            isCounting -> views.row(Views.Icon.FILES, Texts.COUNTING.get(), null)
            chosen == null -> views.row(Views.Icon.FILES, "", Texts.HOW.get())
            else -> views.row(
                if (chosen.text != null) Views.Icon.EDIT else Views.Icon.FILES, chosen.title,
                listOfNotNull(
                    if (chosen.text == null) Texts.FILES.get(chosen.items.size, size(chosen.items.sumOf { it.size })) else null,
                    if (chosen.failed > 0) Texts.NOT_READ.get(chosen.failed) else null
                ).joinToString("\n")
            )
        }
        host.view(views.card(what, views.buttons(views.button(Views.Icon.EDIT, Texts.TEXT.get()) { writeText() })))

        host.heading(Texts.DEVICES.get())
        val devices = node.devices
        val list = if (devices.isEmpty()) listOf(views.row(Views.Icon.WIFI, "", Texts.LOOKING.get())) else devices.map { device ->
            val isPhone = device.type == "mobile"
            val detail = listOf(device.model, device.address?.hostAddress.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
            views.row(if (isPhone) Views.Icon.PHONE else Views.Icon.COMPUTER, device.alias, if (device.isHttps) detail else detail + "\n" + Texts.PLAIN.get()) { send(device, null) }
        }
        host.view(views.card(*list.toTypedArray(), views.buttons(
            views.button(Views.Icon.REFRESH, Texts.SEARCH.get()) { node.look(true) },
            views.button(Views.Icon.ADD, Texts.ADDRESS.get()) { askAddress() }
        )))

        showTransfers()

        host.heading(Texts.OPTIONS.get())
        host.view(views.card(
            views.row(Views.Icon.PHONE, Texts.NAME.get(), node.store.alias) {
                ask(Texts.NAME.get(), node.store.alias) { node.store.setAlias(it); changed() }
            },
            views.row(Views.Icon.FILES, Texts.FOLDER.get(), node.store.folder.path) { ask(Texts.FOLDER.get(), node.store.folder.path) { setFolder(it) } },
            views.row(Views.Icon.LOCK, Texts.PIN.get(), node.store.pin.ifEmpty { Texts.NO_PIN.get() }) {
                ask(Texts.PIN.get(), node.store.pin) { node.store.setPin(it); changed() }
            }
        ))
    }

    private fun changed() {
        show()
        // The others see the new name.
        node.look(false)
        node.service?.showStatus()
    }

    private fun showReceive() {
        val status = OmPluginService.status.value!!
        val other = status.pluginId?.takeIf { it != LocalSendService.PLUGIN_ID }
        val isOn = node.isReceiving && status.pluginId == LocalSendService.PLUGIN_ID
        val detail = when {
            isOn -> Texts.LISTENING.get(node.store.alias) + Discovery.ownAddresses().joinToString("") { "\n" + it.hostAddress }
            other != null -> Texts.OTHER_ON.get(OmPluginManager.installedPlugins().firstOrNull { it.manifest.id == other }?.manifest?.name ?: other)
            else -> status.error ?: Texts.RECEIVE_OFF.get()
        }
        host.view(views.card(views.switch(Views.Icon.DOWN, Texts.RECEIVE.get(), detail, isOn) { turn(it) }))
    }

    private fun turn(isOn: Boolean) {
        val current = OmPluginService.status.value?.pluginId
        if (isOn && current != null && current != LocalSendService.PLUGIN_ID) {
            // The switch goes back.
            shown = null
            return show()
        }
        node.isReceiving = isOn
        if (isOn) {
            // Without them nobody could be asked with the screen closed.
            if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) activity.requestPermissions(arrayOf(NOTIFICATIONS), 1)
            if (current == null) OmPluginService.start(activity, LocalSendService.PLUGIN_ID) else changed()
        } else if (!node.isBusy) OmPluginService.stop(activity, LocalSendService.PLUGIN_ID) else changed()
    }

    private fun showTransfers() {
        val transfers = node.transfers
        if (transfers.isEmpty()) return
        host.heading(Texts.TRANSFERS.get())
        val list = transfers.take(8).map { transfer ->
            val who = (if (transfer.isSending) Texts.TO else Texts.FROM).get(transfer.device.alias)
            val row = views.Progress(if (transfer.isSending) Views.Icon.UP else Views.Icon.DOWN, who, if (transfer.isOver) null else ({ node.cancel(transfer) }))
            rows[transfer] = row
            update(transfer, row)
            row.view
        }
        val folder = node.lastReceived.firstOrNull()
        host.view(views.card(*list.toTypedArray()))
        if (transfers.any { it.isOver }) host.view(views.buttons(
            *listOfNotNull(
                folder?.let { views.button(Views.Icon.FILES, it.name.take(40)) { host.show(it) } },
                views.button(Views.Icon.CLOSE, Texts.CLEAR.get()) { node.clearTransfers() }
            ).toTypedArray()
        ))
        main.removeCallbacks(tick)
        if (transfers.any { !it.isOver }) main.postDelayed(tick, 500)
    }

    /** Only with something under way, and only if it can be seen. */
    private val tick = object : Runnable {
        override fun run() {
            if (!isStarted) return
            for ((transfer, row) in rows) update(transfer, row)
            if (rows.keys.any { !it.isOver }) main.postDelayed(this, 500) else showSoon()
        }
    }

    private fun update(transfer: Transfer, row: Views.Progress) {
        val count = "${transfer.filesDone}/${transfer.fileCount} · ${size(transfer.moved.get())}"
        val text = when (transfer.state) {
            Transfer.State.WAITING -> Texts.WAITING.get()
            Transfer.State.RUNNING -> "$count / ${size(transfer.totalSize)}" + transfer.currentName?.let { "\n" + it.take(80) }.orEmpty()
            Transfer.State.DONE -> Texts.DONE.get(count)
            Transfer.State.REFUSED -> Texts.REFUSED.get()
            Transfer.State.CANCELLED -> Texts.CANCELLED.get(count)
            Transfer.State.FAILED -> Texts.FAILED.get(count) + transfer.error?.let { "\n" + it.take(200) }.orEmpty()
        }
        row.show(text, if (transfer.state == Transfer.State.WAITING) null else if (transfer.totalSize == 0L) 1f else transfer.moved.get() / transfer.totalSize.toFloat())
    }

    private fun size(bytes: Long): String = Formatter.formatFileSize(activity, bytes)

    private fun send(device: Device, pin: String?) {
        val chosen = chosen
        if (chosen == null || chosen.items.isEmpty()) return host.toast(Texts.CHOOSE_FIRST.get())
        node.send(device, chosen.items, pin) { isWrong ->
            if (isOpen) ask((if (isWrong) Texts.WRONG_PIN.get() + "\n" else "") + Texts.ASK_PIN.get(device.alias), "") { if (it.isNotEmpty()) send(device, it) }
        }
    }

    private fun writeText() = ask(Texts.TEXT.get(), chosen?.text.orEmpty(), isLong = true) {
        if (it.isNotBlank()) chosen = Chosen(it.trim().lineSequence().first().take(60), listOf(Sender.message(it)), 0, it)
        show()
    }

    private fun askAddress() = ask(Texts.ADDRESS.get(), Discovery.ownAddresses().firstOrNull()?.hostAddress?.substringBeforeLast('.')?.plus(".").orEmpty()) { address ->
        node.find(address) { why -> if (isOpen) host.toast((Texts.NOBODY.get(address) + "\n" + why.take(120)).trim()) }
    }

    private fun setFolder(path: String) {
        val folder = File(path)
        // It is made only if it is going to be used: what can be known now is whether it is possible.
        val existing = generateSequence(folder) { it.parentFile }.firstOrNull { it.exists() }
        if (!folder.isAbsolute || existing?.isDirectory != true || !existing.canWrite()) return host.toast(Texts.BAD_FOLDER.get())
        node.store.setFolder(folder.path)
        show()
    }

    private fun ask(title: String, value: String, isLong: Boolean = false, onDone: (String) -> Unit) {
        val edit = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or if (isLong) InputType.TYPE_TEXT_FLAG_MULTI_LINE else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            if (isLong) maxLines = 8
            setText(value)
            setSelection(text.length)
        }
        val frame = FrameLayout(activity).apply {
            setPadding(views.dp(24), views.dp(8), views.dp(24), 0)
            addView(edit)
        }
        val dialog = MaterialAlertDialogBuilder(activity).setTitle(title).setView(frame)
            .setPositiveButton(android.R.string.ok) { _, _ -> if (isOpen) onDone(if (isLong) edit.text.toString() else edit.text.toString().trim()) }
            .setNegativeButton(android.R.string.cancel, null).show()
        edit.requestFocus()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    }

    private companion object {
        const val NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        var chosen: Chosen? = null
    }
}
