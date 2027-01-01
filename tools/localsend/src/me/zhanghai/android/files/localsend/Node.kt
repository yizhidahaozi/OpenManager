/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import me.zhanghai.android.files.extensions.OmPluginService
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * The plugin while it is being used: by its screen, or by [LocalSendService] to receive or to
 * finish a delivery. When neither is there, nothing of it runs.
 *
 * What costs battery is on only while it is of use: packets for the whole network are listened to
 * with the screen of the phone on, and the processor and the Wi-Fi are kept awake in a transfer.
 */
internal class Node private constructor(private val context: Context) {
    val store = Store(context)
    private val main = Handler(Looper.getMainLooper())
    private val users = HashSet<Any>()
    private val work = Executors.newSingleThreadScheduledExecutor { Thread(it, "om-localsend-work").apply { isDaemon = true } }

    private class Running(val identity: Identity, val receiver: Receiver, val sender: Sender, val discovery: Discovery)

    private var running: Running? = null
    private var multicast: WifiManager.MulticastLock? = null
    private val devicesFound = LinkedHashMap<String, Device>()
    /** Where the last ones were: they are asked first the next time, also if the network lets no multicast through. */
    private var lastAddresses: List<java.net.InetAddress> = emptyList()
    private val transfersDone = ArrayList<Transfer>()
    private val deliveries = HashMap<Transfer, Sender.Delivery>()

    @Volatile
    var service: LocalSendService? = null
        private set
    /** The person wants to receive: the service can also be on only to finish a delivery. */
    @Volatile
    var isReceiving = false
    /** Told on the main thread that something of this has changed. */
    @Volatile
    var onChange: (() -> Unit)? = null
    /** Where what was last received is. */
    @Volatile
    var lastReceived: List<File> = emptyList()
        private set

    val devices: List<Device> get() = synchronized(devicesFound) { devicesFound.values.toList() }
    val transfers: List<Transfer> get() = synchronized(transfersDone) { transfersDone.toList() }
    private var busyCount = 0
    val isBusy: Boolean get() = synchronized(deliveries) { busyCount > 0 }

    private fun changed() {
        main.post { onChange?.invoke() }
    }

    private fun self(identity: Identity, port: Int) = Device(store.alias, android.os.Build.BRAND ?: "Android", "mobile", identity.fingerprint, port, true)

    /** Off the main thread: the first time it makes a key. */
    @Synchronized
    fun use(user: Any) {
        users += user
        if (running != null) {
            listen()
            return
        }
        val identity = Identity.get(store.keyFile)
        lateinit var receiver: Receiver
        receiver = Receiver(identity, Device.PORT, object : Receiver.Host {
            override fun device() = self(identity, receiver.port)
            override fun folder(): File? = if (!isReceiving) null else store.folder.takeIf { it.isDirectory || it.mkdirs() }
            override fun pin(): String? = store.pin.ifEmpty { null }
            override fun ask(offer: Receiver.Offer) = service?.ask(offer) ?: Receiver.Answer.REFUSE
            override fun onDevice(device: Device) = found(device)
            override fun onBusy(isBusy: Boolean) = busy(isBusy)
            override fun onTransfer(transfer: Transfer) = add(transfer)
            override fun onReceived(transfer: Transfer, files: List<File>) {
                if (files.isNotEmpty()) {
                    lastReceived = files
                    MediaScannerConnection.scanFile(context, files.map { it.path }.toTypedArray(), null, null)
                }
                changed()
            }
        })
        val sender = Sender(identity) { self(identity, receiver.port) }
        val discovery = Discovery(sender, { self(identity, receiver.port) }, ::found)
        running = Running(identity, receiver, sender, discovery)
        receiver.start()
        discovery.start()
        context.registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) })
        runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) }
        listen()
    }

    /** Off the main thread. When it returns the port is free: the next one that opens it finds it so. */
    @Synchronized
    fun release(user: Any) {
        users -= user
        if (users.isNotEmpty()) {
            listen()
            return
        }
        val running = running ?: return
        this.running = null
        runCatching { context.unregisterReceiver(screenReceiver) }
        runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        listen()
        running.discovery.close()
        running.receiver.close()
        synchronized(devicesFound) {
            if (devicesFound.isNotEmpty()) lastAddresses = devicesFound.values.mapNotNull { it.address }.distinct().takeLast(MAX_LAST)
            devicesFound.clear()
        }
    }

    private val connectivity get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            later { it.discovery.join() }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = synchronized(this@Node) { listen() }
    }

    /** The Wi-Fi leaves out what is for the whole network unless an app asks for it, and then it wakes the phone. */
    private fun listen() {
        val isOn = running != null && (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        if (isOn == (multicast != null)) return
        if (isOn) {
            val wifi = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicast = runCatching { wifi.createMulticastLock("om-localsend").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        } else {
            runCatching { multicast?.release() }
            multicast = null
        }
    }

    private fun later(delayMs: Long = 0, block: (Running) -> Unit): ScheduledFuture<*> = work.schedule({
        synchronized(this) { running }?.let { runCatching { block(it) } }
    }, delayMs, TimeUnit.MILLISECONDS)

    private fun found(device: Device) {
        synchronized(devicesFound) {
            if (devicesFound.size > 100) devicesFound.clear()
            // Only one can be at each place: the one that was there before is gone.
            devicesFound.values.removeAll { it.fingerprint != device.fingerprint && it.address == device.address && it.port == device.port }
            if (devicesFound.put(device.fingerprint, device) == device) return
        }
        changed()
    }

    /** Says that this device is here; if nobody answers, they are looked for one by one. */
    fun look(isThorough: Boolean) {
        if (isThorough) synchronized(devicesFound) { devicesFound.clear() }
        later { it.discovery.announce() }
        val running = synchronized(this) { running }
        if (running != null) synchronized(devicesFound) { if (devicesFound.isEmpty()) lastAddresses else emptyList() }.forEach { address ->
            Thread({ runCatching { running.discovery.find(address) } }, "om-localsend-ask").start()
        }
        later(1500) {
            if (isThorough || devices.isEmpty()) it.discovery.scan()
            changed()
        }
    }

    /** [onFailed] is told on the main thread why there was none. */
    fun find(address: String, onFailed: (String) -> Unit) {
        val running = synchronized(this) { running } ?: return
        // On its own: a search of the whole network can be going on.
        Thread({
            runCatching {
                // Only an address: a name could take long, and nobody has one here.
                if (!(Regex("[0-9a-fA-F:.%\\w]+").matches(address) && (address.any { it == ':' } || Regex("\\d+(\\.\\d+){3}").matches(address)))) throw IOException("")
                running.discovery.find(java.net.InetAddress.getByName(address))
            }.onFailure { e ->
                Log.i(TAG, "$address: $e, ${e.cause}")
                main.post { onFailed(e.message ?: e.toString()) }
            }
        }, "om-localsend-ask").start()
    }

    private fun add(transfer: Transfer) {
        synchronized(transfersDone) {
            transfersDone.add(0, transfer)
            while (transfersDone.size > 20 && transfersDone.last().isOver) transfersDone.removeAt(transfersDone.size - 1)
        }
        changed()
    }

    private var ticker: ScheduledFuture<*>? = null

    /** With the same lock as [busy]: the phone is never left awake because something ended meanwhile. */
    fun attach(service: LocalSendService) = synchronized(deliveries) {
        this.service = service
        service.awake(busyCount > 0)
    }

    /** Whether it was still this one: another can have been started already. */
    fun detach(service: LocalSendService): Boolean = synchronized(deliveries) {
        if (this.service !== service) return false
        this.service = null
        true
    }

    private fun busy(isBusy: Boolean) {
        synchronized(deliveries) {
            busyCount += if (isBusy) 1 else -1
            service?.awake(busyCount > 0)
            if (busyCount == 1 && isBusy) {
                // The notification follows it once a second, and only now.
                ticker = work.scheduleWithFixedDelay({ service?.showStatus() }, 300, 1000, TimeUnit.MILLISECONDS)
            } else if (busyCount == 0) {
                ticker?.cancel(false)
                ticker = null
            }
        }
        service?.showStatus()
        changed()
        if (!isBusy) main.post { if (!this.isBusy && !isReceiving) OmPluginService.stop(context, LocalSendService.PLUGIN_ID) }
    }

    /** [onPin] is told on the main thread when the other device wants one: true if the one given was wrong. */
    fun send(target: Device, items: List<Sender.Item>, pin: String?, onPin: (Boolean) -> Unit) {
        val running = synchronized(this) { running } ?: return
        val delivery = running.sender.Delivery(target, items)
        val transfer = delivery.transfer
        synchronized(deliveries) { deliveries[transfer] = delivery }
        add(transfer)
        use(transfer)
        // It goes on when the person leaves the screen.
        if (OmPluginService.status.value?.pluginId == null) OmPluginService.start(context, LocalSendService.PLUGIN_ID)
        busy(true)
        Thread({
            try {
                delivery.run(pin)
            } catch (e: Sender.PinException) {
                synchronized(transfersDone) { transfersDone -= transfer }
                main.post { onPin(e.isWrong) }
            } finally {
                synchronized(deliveries) { deliveries -= transfer }
                release(transfer)
                busy(false)
            }
        }, "om-localsend-send").start()
    }

    fun cancel(transfer: Transfer) {
        val delivery = synchronized(deliveries) { deliveries[transfer] }
        if (delivery != null) delivery.cancel() else later { it.receiver.cancel(transfer) }
        changed()
    }

    fun cancelDeliveries() {
        synchronized(deliveries) { deliveries.values.toList() }.forEach { it.cancel() }
    }

    fun clearTransfers() {
        synchronized(transfersDone) { transfersDone.removeAll { it.isOver } }
        changed()
    }

    companion object {
        private const val TAG = "OMLocalSend"
        private const val MAX_LAST = 6
        private var instance: Node? = null

        @Synchronized
        fun get(context: Context): Node = instance ?: Node(context.applicationContext).also { instance = it }
    }
}
