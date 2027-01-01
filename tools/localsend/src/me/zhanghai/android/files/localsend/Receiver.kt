/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import org.json.JSONException
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket

/**
 * The side that receives. While nobody sends anything it is one thread asleep on a socket: no
 * timer runs and nothing keeps the phone awake.
 */
internal class Receiver(private val identity: Identity?, port: Int, private val host: Host) : Closeable {
    interface Host {
        /** This device, as the others see it. */
        fun device(): Device

        /** Where to leave what comes, or null if nothing is being accepted. */
        fun folder(): File?

        fun pin(): String?

        /** Waits for the person; interrupted if the other device gives up. */
        fun ask(offer: Offer): Answer

        fun onDevice(device: Device)

        /** From true to false, all that needs the phone awake happens. */
        fun onBusy(isBusy: Boolean)

        fun onTransfer(transfer: Transfer)

        fun onReceived(transfer: Transfer, files: List<File>)
    }

    enum class Answer { ACCEPT, DONE, REFUSE }

    class Offer(val device: Device, val names: List<String>, val totalSize: Long, val message: String?)

    private class Incoming(val token: String, val parts: List<String>, val size: Long, val sha256: String?, val modified: Long) {
        var isBusy = false
        var isDone = false
        var attempts = 0
    }

    private inner class Session(val address: InetAddress, val fingerprint: String?) {
        val id: String = UUID.randomUUID().toString()
        var files: Map<String, Incoming> = emptyMap()
        var transfer: Transfer? = null
        lateinit var folder: File
        var asking: Thread? = null
        val received = ArrayList<File>()
        val connections: MutableSet<Socket> = Collections.synchronizedSet(HashSet())
        @Volatile
        var lastUse = System.nanoTime()
        var timer: ScheduledExecutorService? = null
    }

    private val context = identity?.context()
    private val socket = bind(port)
    val port: Int get() = socket.localPort

    private val open = Collections.synchronizedSet(HashSet<Socket>())
    private val connections = ThreadPoolExecutor(0, MAX_CONNECTIONS, 10, TimeUnit.SECONDS, SynchronousQueue())
    private val lock = Any()
    private var session: Session? = null
    private val refusals = Refusals()

    /** The usual port can be taken by LocalSend itself: the others are told which one it is. */
    private fun bind(port: Int): ServerSocket {
        val socket = ServerSocket().apply { reuseAddress = true }
        try {
            socket.bind(InetSocketAddress(port), 32)
        } catch (e: IOException) {
            runCatching { socket.close() }
            return ServerSocket(0, 32)
        }
        return socket
    }

    fun start() {
        Thread({
            while (!socket.isClosed) {
                val connection = try {
                    socket.accept()
                } catch (e: IOException) {
                    if (socket.isClosed) break
                    // Too many open files, for example: it is not tried in a loop.
                    Thread.sleep(500)
                    continue
                }
                open += connection
                try {
                    connections.execute { serve(connection) }
                } catch (e: RejectedExecutionException) {
                    discard(connection)
                }
            }
        }, "om-localsend").start()
    }

    override fun close() {
        runCatching { socket.close() }
        synchronized(lock) { session }?.let { end(it, Transfer.State.CANCELLED) }
        synchronized(open) { open.toList() }.forEach { discard(it) }
        connections.shutdownNow()
    }

    /** What is being received is not wanted any more. */
    fun cancel(transfer: Transfer) {
        synchronized(lock) { session?.takeIf { it.transfer === transfer } }?.let { end(it, Transfer.State.CANCELLED) }
    }

    private fun discard(connection: Socket) {
        open -= connection
        runCatching { connection.close() }
    }

    private class Peer(val socket: Socket, val address: InetAddress, val fingerprint: String?)

    private fun serve(connection: Socket) {
        try {
            connection.tcpNoDelay = true
            connection.soTimeout = HANDSHAKE_MS
            var used = connection
            var fingerprint: String? = null
            if (context != null) {
                val secure = context.socketFactory.createSocket(connection, null, connection.port, true) as SSLSocket
                secure.useClientMode = false
                // The ones that have no certificate are as good as with plain HTTP.
                secure.wantClientAuth = true
                secure.startHandshake()
                used = secure
                fingerprint = try {
                    (secure.session.peerCertificates.firstOrNull() as? X509Certificate)?.let { Identity.fingerprint(it) }
                } catch (e: SSLPeerUnverifiedException) {
                    null
                }
            }
            val reader = HttpReader(used.inputStream)
            val output = used.outputStream
            val peer = Peer(connection, connection.inetAddress, fingerprint)
            while (true) {
                connection.soTimeout = IDLE_MS
                val (request, body) = try {
                    val request = reader.next() ?: break
                    request to reader.body(request, output)
                } catch (e: HttpException) {
                    write(output, e.status, message(e.message), false)
                    linger(connection, used)
                    break
                }
                val (status, answer) = try {
                    handle(request, body, peer)
                } catch (e: HttpException) {
                    e.status to message(e.message)
                } catch (e: JSONException) {
                    400 to message("Bad JSON")
                }
                // What was not read would be taken for the next request.
                val keepsOpen = request.keepsOpen && body.isDone
                write(output, status, answer, keepsOpen)
                if (!body.isDone) linger(connection, used)
                if (!keepsOpen) break
            }
        } catch (e: IOException) {
            // It left, or said nothing more.
        } catch (e: InterruptedException) {
            // This is being closed.
        } catch (e: OutOfMemoryError) {
            // A list that does not fit: this one is let go.
        } catch (e: RuntimeException) {
            // Some versions of the security provider throw these from a connection that breaks.
        } finally {
            discard(connection)
        }
    }

    /** Closed with something unread, the answer could be lost: it is given a moment to arrive. */
    private fun linger(connection: Socket, used: Socket) {
        connection.soTimeout = 300
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
        val buffer = ByteArray(16 * 1024)
        try {
            while (System.nanoTime() < end && used.inputStream.read(buffer) != -1) Unit
        } catch (e: IOException) {
            // Nothing more came.
        }
    }

    private fun message(text: String?): JSONObject = JSONObject().put("message", text.orEmpty())

    private fun write(output: OutputStream, status: Int, answer: JSONObject?, keepsOpen: Boolean) {
        val body = answer?.toString()?.toByteArray() ?: ByteArray(0)
        val head = "HTTP/1.1 $status ${REASONS[status] ?: "Error"}\r\n" +
            (if (body.isEmpty()) "" else "Content-Type: application/json\r\n") +
            (if (status == 204) "" else "Content-Length: ${body.size}\r\n") +
            "Connection: ${if (keepsOpen) "keep-alive" else "close"}\r\n\r\n"
        // In one piece: two would wait for each other.
        output.write(head.toByteArray() + body)
        output.flush()
    }

    private fun handle(request: HttpReader.Request, body: HttpReader.Body, peer: Peer): Pair<Int, JSONObject?> {
        val isPost = request.method == "POST"
        return when (request.path) {
            "/api/localsend/v1/info", "/api/localsend/v2/info" ->
                if (request.method == "GET") 200 to host.device().toJson() else 405 to null
            "/api/localsend/v1/register", "/api/localsend/v2/register" -> if (isPost) register(body, peer) else 405 to null
            "/api/localsend/v2/prepare-upload" -> if (isPost) prepare(request, body, peer) else 405 to null
            "/api/localsend/v2/upload" -> if (isPost) upload(request, body, peer) else 405 to null
            "/api/localsend/v2/cancel" -> if (isPost) cancel(request, body, peer) else 405 to null
            else -> 404 to null
        }
    }

    private fun register(body: HttpReader.Body, peer: Peer): Pair<Int, JSONObject?> {
        val device = Device.fromJson(JSONObject(body.text(MAX_SMALL)), peer.address)
        if (device.fingerprint != host.device().fingerprint && isTheOne(device, peer)) host.onDevice(device)
        return 200 to host.device().toJson()
    }

    private fun isTheOne(device: Device, peer: Peer): Boolean =
        peer.fingerprint == null || peer.fingerprint.equals(device.fingerprint, true)

    private fun prepare(request: HttpReader.Request, body: HttpReader.Body, peer: Peer): Pair<Int, JSONObject?> {
        val folder = host.folder() ?: throw HttpException(403, "Rejected")
        if (refusals.isBlocked(peer.address)) throw HttpException(429, "Too many requests")
        host.pin()?.let { pin ->
            val given = request.query["pin"]
            if (given.isNullOrEmpty()) throw HttpException(401, "PIN required")
            if (!MessageDigest.isEqual(given.toByteArray(), pin.toByteArray())) {
                refusals.add(peer.address)
                throw HttpException(401, "Invalid PIN")
            }
        }
        val session = Session(peer.address, peer.fingerprint)
        synchronized(lock) {
            if (this.session != null) throw HttpException(409, "Blocked by another session")
            session.asking = Thread.currentThread()
            this.session = session
        }
        host.onBusy(true)
        var isAccepted = false
        try {
            val json = JSONObject(body.text(MAX_OFFER))
            val device = Device.fromJson(json.getJSONObject("info"), peer.address)
            if (!isTheOne(device, peer)) throw HttpException(403, "Fingerprint does not match the client certificate")
            val files = json.getJSONObject("files")
            val incoming = LinkedHashMap<String, Incoming>()
            val names = ArrayList<String>()
            var total = 0L
            var message: String? = null
            for (id in files.keys()) {
                val file = files.getJSONObject(id)
                val name = file.getString("fileName")
                val parts = Names.split(name) ?: throw HttpException(400, "Bad file name")
                val size = file.optLong("size", 0).coerceAtLeast(0)
                total = (total + size).let { if (it < 0) Long.MAX_VALUE else it }
                names += parts.joinToString("/")
                incoming[id] = Incoming(
                    UUID.randomUUID().toString(), parts, size, text(file, "sha256"),
                    file.optJSONObject("metadata")?.let { text(it, "modified") }?.let { Dates.parse(it) } ?: 0
                )
                if (files.length() == 1 && file.optString("fileType").let { it == "text" || it.startsWith("text/") }) message = text(file, "preview")
            }
            if (incoming.isEmpty()) throw HttpException(400, "No files provided")
            if (message == null && total > folder.usableSpace - SPACE_LEFT) throw HttpException(507, "Not enough space")
            val answer = host.ask(Offer(device, names, total, message))
            synchronized(lock) {
                session.asking = null
                // The other device may have given up just now.
                Thread.interrupted()
                if (this.session !== session) throw HttpException(403, "Cancelled by sender")
                if (answer != Answer.ACCEPT) {
                    if (answer == Answer.DONE) return 204 to null
                    refusals.add(peer.address)
                    throw HttpException(403, "Rejected")
                }
                refusals.forget(peer.address)
                session.folder = folder
                session.files = incoming
                session.lastUse = System.nanoTime()
                session.transfer = Transfer(device, false, incoming.size, total).apply { state = Transfer.State.RUNNING }
                isAccepted = true
                watch(session)
            }
            host.onTransfer(session.transfer!!)
            val tokens = JSONObject()
            for ((id, file) in incoming) tokens.put(id, file.token)
            return 200 to JSONObject().put("sessionId", session.id).put("files", tokens)
        } catch (e: InterruptedException) {
            if (socket.isClosed) throw e
            throw HttpException(403, "Cancelled by sender")
        } finally {
            if (!isAccepted) {
                synchronized(lock) {
                    session.asking = null
                    if (this.session === session) this.session = null
                }
                host.onBusy(false)
            }
        }
    }

    private fun text(json: JSONObject, key: String): String? = if (json.isNull(key)) null else json.optString(key).ifEmpty { null }

    /** Ends what the other device left halfway. There is a timer only while something is received. */
    private fun watch(session: Session) {
        session.timer = Executors.newSingleThreadScheduledExecutor().apply {
            scheduleWithFixedDelay({
                val idleMs = (System.nanoTime() - session.lastUse) / 1_000_000
                if (session.connections.isEmpty() && idleMs > ABANDONED_MS) end(session, Transfer.State.FAILED, "timeout")
            }, 5, 5, TimeUnit.SECONDS)
        }
    }

    private fun upload(request: HttpReader.Request, body: HttpReader.Body, peer: Peer): Pair<Int, JSONObject?> {
        val query = request.query
        val sessionId = query["sessionId"]
        val fileId = query["fileId"]
        val token = query["token"]
        if (sessionId == null || fileId == null || token == null) throw HttpException(400, "Missing parameters")
        val (session, file) = synchronized(lock) {
            val session = session?.takeIf {
                it.id == sessionId && it.transfer != null && it.address == peer.address && it.fingerprint == peer.fingerprint
            }
            val file = session?.files?.get(fileId)
            if (file == null || file.token != token || file.isBusy || file.isDone || file.attempts == MAX_ATTEMPTS) {
                throw HttpException(403, "Invalid token or IP address")
            }
            file.isBusy = true
            ++file.attempts
            session.connections += peer.socket
            session to file
        }
        val transfer = session.transfer!!
        transfer.currentName = file.parts.last()
        val part = File(partsFolder(session.folder), file.token)
        var moved = 0L
        var isSaved = false
        try {
            peer.socket.soTimeout = STALLED_MS
            val digest = file.sha256?.let { MessageDigest.getInstance("SHA-256") }
            try {
                // Another session could be taking the folder away, now that it was empty.
                synchronized(lock) {
                    if (this.session !== session) throw SocketException("Cancelled")
                    part.parentFile!!.mkdirs()
                    part.outputStream()
                }.use { output ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val count = body.read(buffer)
                        if (count == -1) break
                        moved += count
                        // It would fill the memory with what nobody accepted.
                        if (moved > file.size) throw HttpException(400, "Longer than announced")
                        output.write(buffer, 0, count)
                        digest?.update(buffer, 0, count)
                        transfer.moved.addAndGet(count.toLong())
                        session.lastUse = System.nanoTime()
                    }
                }
                if (digest != null && !digest.digest().joinToString("") { "%02x".format(it) }.equals(file.sha256, true)) {
                    throw HttpException(422, "Checksum mismatch")
                }
                if (file.modified > 0) part.setLastModified(file.modified)
                synchronized(lock) {
                    if (this.session !== session) throw SocketException("Cancelled")
                    val target = Names.free(session.folder, file.parts)
                    if (!part.renameTo(target)) throw IOException("Cannot write $target")
                    session.received += target
                    file.isDone = true
                    ++transfer.filesDone
                    isSaved = true
                }
            } catch (e: HttpException) {
                transfer.error = e.message
                throw e
            } catch (e: IOException) {
                transfer.error = e.message ?: e.toString()
                // Whether it was the network or the memory, the other device has to know.
                throw HttpException(500, "Could not save the file")
            }
        } finally {
            if (!isSaved) transfer.moved.addAndGet(-moved)
            session.connections -= peer.socket
            session.lastUse = System.nanoTime()
            val isOver = synchronized(lock) {
                if (!isSaved) part.delete()
                if (this.session !== session) deletePartsFolder(session)
                file.isBusy = false
                session.files.values.all { it.isDone }
            }
            if (isOver) end(session, Transfer.State.DONE)
        }
        return 200 to null
    }

    private fun cancel(request: HttpReader.Request, body: HttpReader.Body, peer: Peer): Pair<Int, JSONObject?> {
        body.text(MAX_SMALL)
        val id = request.query["sessionId"]
        val session = synchronized(lock) {
            session?.takeIf { it.address == peer.address && (if (it.transfer == null) id == null || id == it.id else id == it.id) }
        }
        if (session != null) end(session, Transfer.State.CANCELLED)
        return 200 to null
    }

    private fun end(session: Session, state: Transfer.State, error: String? = null) {
        synchronized(lock) {
            if (this.session !== session) return
            this.session = null
            // Its thread, in prepare, leaves the rest as it was.
            session.asking?.interrupt()
        }
        val transfer = session.transfer ?: return
        session.timer?.shutdown()
        synchronized(session.connections) { session.connections.toList() }.forEach { runCatching { it.close() } }
        transfer.filesFailed = transfer.fileCount - transfer.filesDone
        if (error != null && transfer.error == null) transfer.error = error
        transfer.state = state
        synchronized(lock) { deletePartsFolder(session) }
        host.onReceived(transfer, session.received)
        host.onBusy(false)
    }

    /** If there is nothing in it: what an upload still has open is for that upload to delete. */
    private fun deletePartsFolder(session: Session) {
        partsFolder(session.folder).delete()
    }

    /** Three wrong PINs or refusals in a row from an address: it has to wait. */
    private class Refusals {
        private val counts = object : LinkedHashMap<InetAddress, Pair<Int, Long>>() {
            override fun removeEldestEntry(eldest: Map.Entry<InetAddress, Pair<Int, Long>>?) = size > 200
        }

        @Synchronized
        fun isBlocked(address: InetAddress): Boolean {
            val (count, time) = counts[address] ?: return false
            if (System.nanoTime() - time > BLOCK_NANOS) counts.remove(address)
            return count >= 3 && address in counts
        }

        @Synchronized
        fun add(address: InetAddress) {
            counts[address] = (counts.remove(address)?.first ?: 0) + 1 to System.nanoTime()
        }

        @Synchronized
        fun forget(address: InetAddress) {
            counts.remove(address)
        }
    }

    companion object {
        private const val MAX_CONNECTIONS = 32
        private const val MAX_SMALL = 64 * 1024
        private const val MAX_OFFER = 16 * 1024 * 1024
        private const val MAX_ATTEMPTS = 3
        private const val BUFFER = 256 * 1024
        private const val HANDSHAKE_MS = 10_000
        private const val IDLE_MS = 15_000
        private const val STALLED_MS = 30_000
        private const val ABANDONED_MS = 45_000L
        private const val SPACE_LEFT = 50L * 1024 * 1024
        private val BLOCK_NANOS = TimeUnit.MINUTES.toNanos(10)
        private val REASONS = mapOf(
            200 to "OK", 204 to "No Content", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found",
            405 to "Method Not Allowed", 409 to "Conflict", 413 to "Payload Too Large", 422 to "Unprocessable Entity",
            429 to "Too Many Requests", 431 to "Request Header Fields Too Large", 500 to "Internal Server Error", 507 to "Insufficient Storage"
        )

        /** What is not whole yet: in the same memory, so that the finished file only changes its name. */
        fun partsFolder(folder: File) = File(folder, ".om_localsend")

        /** What an app that was closed in the middle left. */
        fun clean(folder: File) {
            partsFolder(folder).deleteRecursively()
        }
    }
}
