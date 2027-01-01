/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import me.zhanghai.android.files.extensions.OmPluginService
import me.zhanghai.android.files.extensions.PluginService

/** Receives with the screen closed, and keeps a delivery going until it ends. */
class LocalSendService : PluginService {
    private lateinit var host: PluginService.Host
    private lateinit var node: Node

    override fun start(host: PluginService.Host) {
        this.host = host
        node = Node.get(host.context())
        node.use(this)
        node.attach(this)
        if (node.isReceiving) {
            Receiver.clean(node.store.folder)
            node.look(false)
        }
        showStatus()
        // What it was started for ended before it was ready.
        if (!node.isReceiving && !node.isBusy) Handler(Looper.getMainLooper()).post { OmPluginService.stop(host.context(), PLUGIN_ID) }
    }

    override fun stop() {
        if (!::node.isInitialized) return
        if (node.detach(this)) {
            node.isReceiving = false
            node.cancelDeliveries()
        }
        node.release(this)
    }

    fun awake(isAwake: Boolean) = host.awake(isAwake)

    private var lastStatus = ""

    @Synchronized
    fun showStatus() {
        val transfer = node.transfers.firstOrNull { !it.isOver }
        val status = when {
            transfer != null -> progress(host.context(), transfer)
            node.isReceiving -> Texts.LISTENING.get(node.store.alias)
            else -> Texts.SENDING.get()
        }
        // Each one is work for the system: only what is new.
        if (status == lastStatus) return
        lastStatus = status
        host.status(status)
    }

    internal fun ask(offer: Receiver.Offer): Receiver.Answer {
        val context = host.context()
        val who = offer.device.alias
        if (offer.message != null) {
            val answer = host.ask(Texts.MESSAGE_FROM.get(who), offer.message.take(4000), Texts.COPY.get(), Texts.CLOSE.get(), null)
            if (answer == PluginService.MORE) {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("LocalSend", offer.message))
            }
            return Receiver.Answer.DONE
        }
        val names = offer.names.take(5).joinToString("\n") { "• " + it.takeLast(80) } + if (offer.names.size > 5) "\n…" else ""
        val text = Texts.FILES.get(offer.names.size, Formatter.formatFileSize(context, offer.totalSize)) + "\n" + names + "\n\n" + Texts.TO_FOLDER.get(node.store.folder.path)
        return if (host.ask(Texts.WANTS.get(who), text, null, Texts.ACCEPT.get(), Texts.REFUSE.get()) == PluginService.YES) Receiver.Answer.ACCEPT else Receiver.Answer.REFUSE
    }

    internal companion object {
        const val PLUGIN_ID = "org.openmanager.localsend"

        fun progress(context: Context, transfer: Transfer): String {
            val who = (if (transfer.isSending) Texts.TO else Texts.FROM).get(transfer.device.alias)
            if (transfer.state == Transfer.State.WAITING) return who + " · " + Texts.WAITING.get()
            val percent = if (transfer.totalSize > 0) (transfer.moved.get() * 100 / transfer.totalSize).coerceIn(0, 100) else 100
            return "$who · $percent % · ${transfer.filesDone}/${transfer.fileCount} · ${Formatter.formatFileSize(context, transfer.totalSize)}"
        }
    }
}
