/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import org.json.JSONException
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Finds the devices of the network and is found by them. It only listens: it says that it is here
 * when [announce] is called, never by itself.
 */
internal class Discovery(private val sender: Sender, private val device: () -> Device, private val onDevice: (Device) -> Unit) : Closeable {
    private val group = InetAddress.getByName(Device.GROUP)
    private val socket: MulticastSocket? = try {
        MulticastSocket(null).apply {
            reuseAddress = true
            bind(InetSocketAddress(Device.PORT))
            timeToLive = 1
        }
    } catch (e: IOException) {
        // Without it the devices are looked for one by one.
        null
    }
    /** Not the socket itself: on Android, whoever waits for a packet has that one locked. */
    private val sending = Any()
    private val joined = HashSet<String>()
    private val answers = ThreadPoolExecutor(0, 4, 5, TimeUnit.SECONDS, SynchronousQueue())
    private val lastAnswers = ConcurrentHashMap<String, Long>()
    @Volatile
    private var isClosed = false

    fun start() {
        join()
        val socket = socket ?: return
        Thread({
            val packet = DatagramPacket(ByteArray(MAX_PACKET), MAX_PACKET)
            while (!isClosed) {
                try {
                    packet.length = MAX_PACKET
                    socket.receive(packet)
                    heard(packet)
                } catch (e: IOException) {
                    if (isClosed) break
                    Thread.sleep(1000)
                }
            }
        }, "om-localsend-find").start()
    }

    override fun close() {
        isClosed = true
        socket?.close()
        answers.shutdownNow()
    }

    /** In the networks there are now: call it again when they change. */
    @Synchronized
    fun join() {
        val socket = socket ?: return
        val networks = networks()
        val names = networks.mapTo(HashSet()) { it.name + it.index }
        joined.retainAll(names)
        for (network in networks) {
            if (!joined.add(network.name + network.index)) continue
            try {
                socket.joinGroup(InetSocketAddress(group, 0), network)
            } catch (e: IOException) {
                joined -= network.name + network.index
            }
        }
    }

    private fun heard(packet: DatagramPacket) {
        val address = packet.address ?: return
        val found = try {
            Device.fromJson(JSONObject(String(packet.data, 0, packet.length, Charsets.UTF_8)), address)
        } catch (e: JSONException) {
            return
        }
        if (found.fingerprint == device().fingerprint) return
        // They repeat it: one answer for each few seconds, and never many at once.
        val now = System.nanoTime()
        val last = lastAnswers[found.fingerprint]
        if (last != null && now - last < ANSWER_EVERY_NANOS) return
        if (lastAnswers.size > 500) lastAnswers.clear()
        lastAnswers[found.fingerprint] = now
        runCatching {
            answers.execute { sender.register(address, found.port, found.isHttps, ANSWER_MS)?.let { if (!isClosed) onDevice(it) } }
        }
    }

    /** Says that this device is here, as LocalSend does: three times, since a packet can be lost. */
    fun announce() {
        val socket = socket ?: return
        val bytes = device().toJson().put("announce", true).toString().toByteArray()
        for (waitMs in longArrayOf(100, 400, 1500)) {
            Thread.sleep(waitMs)
            if (isClosed) return
            for (network in networks()) {
                if (isClosed) return
                try {
                    synchronized(sending) {
                        socket.networkInterface = network
                        socket.send(DatagramPacket(bytes, bytes.size, group, Device.PORT))
                    }
                } catch (e: IOException) {
                    // That network does not take it.
                }
            }
        }
    }

    /**
     * Asks each address of the network, for the ones that let no multicast through. First only
     * whether the port is open: a secure connection with each would keep the phone busy.
     */
    fun scan() {
        val own = ownAddresses()
        val targets = own.take(3).flatMap { address ->
            val bytes = address.address
            (1..254).map { bytes.copyOf().apply { this[3] = it.toByte() } }.map { InetAddress.getByAddress(it) }.filter { it !in own }
        }.distinct()
        val pool = Executors.newFixedThreadPool(32)
        try {
            val found = Collections.synchronizedList(ArrayList<InetAddress>())
            targets.map { target ->
                pool.submit {
                    if (isClosed) return@submit
                    try {
                        Socket().use { it.connect(InetSocketAddress(target, Device.PORT), 500) }
                        found += target
                    } catch (e: IOException) {
                        // Nobody there.
                    }
                }
            }.forEach { it.get() }
            found.toList().map { target ->
                pool.submit {
                    try {
                        if (!isClosed) find(target)
                    } catch (e: IOException) {
                        // Something else uses that port.
                    }
                }
            }.forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }

    /** Looks for a device where the person says. */
    @Throws(IOException::class)
    fun find(address: InetAddress, port: Int = Device.PORT): Device {
        val found = try {
            sender.greet(address, port, true, ANSWER_MS)
        } catch (e: IOException) {
            sender.register(address, port, false, ANSWER_MS) ?: throw e
        }
        if (found.fingerprint == device().fingerprint) throw IOException("It is this device")
        if (!isClosed) onDevice(found)
        return found
    }

    companion object {
        private const val MAX_PACKET = 8 * 1024
        private const val ANSWER_MS = 3000
        private val ANSWER_EVERY_NANOS = TimeUnit.SECONDS.toNanos(3)

        private fun networks(): List<NetworkInterface> = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { network ->
                try {
                    // Not the one of the phone company: nobody of the network is there.
                    network.isUp && !network.isLoopback && !network.isPointToPoint && network.supportsMulticast() &&
                        network.inetAddresses.asSequence().any { it is Inet4Address && !it.isLoopbackAddress } && !network.name.startsWith("rmnet")
                } catch (e: IOException) {
                    false
                }
            }
        } catch (e: IOException) {
            emptyList()
        }

        fun ownAddresses(): List<InetAddress> =
            networks().flatMap { it.inetAddresses.asSequence() }.filter { it is Inet4Address && it.isSiteLocalAddress }
    }
}
