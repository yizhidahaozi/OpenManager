/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

/** Asks the other devices, and sends to them. All of it waits: not for the main thread. */
internal class Sender(private val identity: Identity, private val device: () -> Device) {
    class Item(val name: String, val size: Long, val type: String, val modified: Long, val preview: String? = null, val open: () -> InputStream)

    /** The other device wants a PIN; [isWrong] if the one given is not it. */
    class PinException(val isWrong: Boolean) : IOException("PIN")

    private val factory: SSLSocketFactory = identity.context().socketFactory

    private fun connect(
        address: InetAddress, port: Int, isHttps: Boolean, path: String, factory: SSLSocketFactory, connectMs: Int, readMs: Int
    ): HttpURLConnection {
        // The zone of an IPv6 address goes as it is in Java, and escaped in others: without a name it works in both.
        val host = address.hostAddress!!.let { if (address is Inet6Address) "[$it]" else it }
        val connection = URL("${if (isHttps) "https" else "http"}://$host:$port/api/localsend/$path")
            .openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
        if (connection is HttpsURLConnection) {
            connection.sslSocketFactory = factory
            // It has no name: it is known by its certificate.
            connection.setHostnameVerifier { _, _ -> true }
        }
        connection.connectTimeout = connectMs
        connection.readTimeout = readMs
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        return connection
    }

    private fun post(connection: HttpURLConnection, body: JSONObject?) {
        val bytes = body?.toString()?.toByteArray() ?: ByteArray(0)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setFixedLengthStreamingMode(bytes.size)
        connection.outputStream.use { it.write(bytes) }
    }

    private fun text(connection: HttpURLConnection, max: Int): String {
        val stream = (if (connection.responseCode < 400) connection.inputStream else connection.errorStream) ?: return ""
        return stream.use {
            val result = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = it.read(buffer)
                if (count == -1) break
                if (result.size() + count > max) throw IOException("Answer too long")
                result.write(buffer, 0, count)
            }
            result.toString("UTF-8")
        }
    }

    /** Tells a device that this one is here, and returns who it is; null if nobody answers. */
    fun register(address: InetAddress, port: Int, isHttps: Boolean, timeoutMs: Int): Device? = try {
        greet(address, port, isHttps, timeoutMs)
    } catch (e: IOException) {
        null
    }

    /** As [register], but says why not. */
    @Throws(IOException::class)
    fun greet(address: InetAddress, port: Int, isHttps: Boolean, timeoutMs: Int): Device {
        val connection = connect(address, port, isHttps, "v2/register", factory, timeoutMs, timeoutMs)
        try {
            post(connection, device().toJson())
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            // What it says it is does not count: what it showed does. Once the answer is read it can't be asked.
            val shown = (connection as? HttpsURLConnection)?.let { Identity.fingerprint(it.serverCertificates.first() as X509Certificate) }
            val answer = Device.fromJson(JSONObject(text(connection, 64 * 1024)), address, port, isHttps)
            return answer.copy(isHttps = shown != null, fingerprint = shown ?: answer.fingerprint)
        } catch (e: JSONException) {
            throw IOException("It is not LocalSend", e)
        } catch (e: RuntimeException) {
            // Some versions of the system fail like this with an answer that is not HTTP.
            throw IOException(e.message ?: e.toString(), e)
        } finally {
            connection.disconnect()
        }
    }

    /** One delivery: [run] on a thread of its own, [cancel] from any. */
    inner class Delivery(val target: Device, private val items: List<Item>) {
        val transfer = Transfer(target, true, items.size, items.sumOf { it.size })
        private val open = Collections.synchronizedSet(HashSet<HttpURLConnection>())
        @Volatile
        private var isCancelled = false
        @Volatile
        private var sessionId: String? = null
        @Volatile
        private var lastMove = System.nanoTime()

        // Only the device that was chosen: another one in its address does not get the files.
        private val pinned = identity.context(target.fingerprint).socketFactory

        private fun connect(path: String, readMs: Int): HttpURLConnection {
            val connection = connect(target.address!!, target.port, target.isHttps, path, pinned, CONNECT_MS, readMs)
            open += connection
            if (isCancelled) throw IOException("Cancelled")
            return connection
        }

        private fun close(connection: HttpURLConnection) {
            open -= connection
            connection.disconnect()
        }

        @Throws(PinException::class)
        fun run(pin: String?) {
            transfer.state = Transfer.State.WAITING
            try {
                val tokens = prepare(pin)
                if (isCancelled) return
                if (tokens == null) {
                    // It took a message, or wants none of the files.
                    transfer.filesDone = if (items.singleOrNull()?.preview != null) 1 else 0
                    transfer.state = Transfer.State.DONE
                    return
                }
                transfer.state = Transfer.State.RUNNING
                sendAll(tokens)
                if (isCancelled) return
                transfer.state = if (transfer.filesFailed == 0) Transfer.State.DONE else Transfer.State.FAILED
            } catch (e: PinException) {
                throw e
            } catch (e: HttpException) {
                fail(e, if (e.status == 403) Transfer.State.REFUSED else Transfer.State.FAILED)
            } catch (e: IOException) {
                fail(e, Transfer.State.FAILED)
            } catch (e: JSONException) {
                fail(e, Transfer.State.FAILED)
            } catch (e: RuntimeException) {
                fail(e, Transfer.State.FAILED)
            } finally {
                if (isCancelled) transfer.state = Transfer.State.CANCELLED
            }
        }

        private fun fail(e: Exception, state: Transfer.State) {
            if (transfer.error == null) transfer.error = e.message ?: e.toString()
            transfer.state = state
        }

        fun cancel() {
            if (isCancelled || transfer.isOver) return
            isCancelled = true
            transfer.state = Transfer.State.CANCELLED
            val id = sessionId
            Thread({
                // First, or the other side would see a connection that breaks.
                var connection: HttpURLConnection? = null
                try {
                    connection = connect(
                        target.address!!, target.port, target.isHttps, "v2/cancel" + if (id == null) "" else "?sessionId=" + encode(id), pinned, 2000, 2000
                    )
                    post(connection, null)
                    connection.responseCode
                } catch (e: IOException) {
                    // It will see that nothing more comes.
                } catch (e: RuntimeException) {
                    // The same.
                } finally {
                    connection?.disconnect()
                    synchronized(open) { open.toList() }.forEach { runCatching { it.disconnect() } }
                }
            }, "om-localsend-cancel").start()
        }

        private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

        private fun prepare(pin: String?): Map<String, String>? {
            val files = JSONObject()
            items.forEachIndexed { index, item ->
                files.put("$index", JSONObject().put("id", "$index").put("fileName", item.name).put("size", item.size)
                    .put("fileType", item.type).apply {
                        if (item.preview != null) put("preview", item.preview)
                        if (item.modified > 0) put("metadata", JSONObject().put("modified", Dates.format(item.modified)))
                    })
            }
            // The person on the other side is asked: it takes as long as they take.
            val connection = connect("v2/prepare-upload" + if (pin == null) "" else "?pin=" + encode(pin), ANSWER_MS)
            try {
                post(connection, JSONObject().put("info", device().toJson()).put("files", files))
                val status = connection.responseCode
                val text = text(connection, 64 * 1024 * 1024)
                when (status) {
                    200 -> Unit
                    204 -> return null
                    401 -> throw PinException(pin != null)
                    else -> throw HttpException(status, runCatching { JSONObject(text).getString("message") }.getOrDefault("HTTP $status"))
                }
                val answer = JSONObject(text)
                sessionId = answer.getString("sessionId")
                val accepted = answer.getJSONObject("files")
                return accepted.keys().asSequence().associateWith { accepted.getString(it) }
            } finally {
                close(connection)
            }
        }

        private fun sendAll(tokens: Map<String, String>) {
            val wanted = items.withIndex().filter { "${it.index}" in tokens }
            val pool = Executors.newFixedThreadPool(minOf(PARALLEL, wanted.size.coerceAtLeast(1)))
            val watch = Executors.newSingleThreadScheduledExecutor()
            lastMove = System.nanoTime()
            // A write has no time limit of its own, and the other device can be gone.
            watch.scheduleWithFixedDelay({
                if (System.nanoTime() - lastMove > STALLED_NANOS) synchronized(open) { open.toList() }.forEach { runCatching { it.disconnect() } }
            }, 5, 5, TimeUnit.SECONDS)
            try {
                val results = wanted.map { (index, item) ->
                    pool.submit {
                        if (isCancelled) return@submit
                        try {
                            transfer.currentName = item.name.substringAfterLast('/')
                            send(item, "v2/upload?sessionId=${encode(sessionId!!)}&fileId=$index&token=${encode(tokens.getValue("$index"))}")
                            synchronized(transfer) { ++transfer.filesDone }
                        } catch (e: IOException) {
                            failed(e)
                        } catch (e: RuntimeException) {
                            failed(e)
                        }
                    }
                }
                for (result in results) try {
                    result.get()
                } catch (e: ExecutionException) {
                    failed(e)
                }
            } finally {
                pool.shutdownNow()
                watch.shutdownNow()
            }
        }

        private fun failed(e: Exception) = synchronized(transfer) {
            ++transfer.filesFailed
            transfer.error = e.message ?: e.toString()
        }

        private fun send(item: Item, path: String) {
            var moved = 0L
            var isSent = false
            val connection = connect(path, 60_000)
            try {
                item.open().use { input ->
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/octet-stream")
                    connection.setFixedLengthStreamingMode(item.size)
                    connection.outputStream.use { output ->
                        val buffer = ByteArray(BUFFER)
                        while (moved < item.size) {
                            if (isCancelled) throw IOException("Cancelled")
                            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), item.size - moved).toInt())
                            if (count == -1) throw IOException("${item.name}: it is shorter than before")
                            output.write(buffer, 0, count)
                            moved += count
                            lastMove = System.nanoTime()
                            transfer.moved.addAndGet(count.toLong())
                        }
                    }
                }
                val status = connection.responseCode
                val text = text(connection, 64 * 1024)
                if (status != 200) throw HttpException(status, runCatching { JSONObject(text).getString("message") }.getOrDefault("HTTP $status"))
                lastMove = System.nanoTime()
                isSent = true
            } finally {
                if (!isSent) transfer.moved.addAndGet(-moved)
                close(connection)
            }
        }
    }

    companion object {
        private const val PARALLEL = 2
        private const val BUFFER = 128 * 1024
        private const val CONNECT_MS = 5000
        private const val ANSWER_MS = 10 * 60_000
        private val STALLED_NANOS = TimeUnit.SECONDS.toNanos(40)
        /** As in LocalSend: longer than this, it is a file. */
        private const val MAX_MESSAGE = 16 * 1024

        fun message(text: String): Item {
            val bytes = text.toByteArray()
            return Item(
                UUID.randomUUID().toString() + ".txt", bytes.size.toLong(), "text/plain", 0, text.takeIf { bytes.size <= MAX_MESSAGE }
            ) { bytes.inputStream() }
        }
    }
}
