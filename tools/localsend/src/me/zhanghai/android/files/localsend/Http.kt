/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder

/** The HTTP/1.1 that the devices use among them: nothing is kept in memory but the small bodies. */
internal class HttpReader(private val input: InputStream) {
    private val buffer = ByteArray(64 * 1024)
    private var position = 0
    private var limit = 0

    private fun fill(): Boolean {
        position = 0
        limit = maxOf(input.read(buffer), 0)
        return limit > 0
    }

    private fun read(): Int = if (position < limit || fill()) buffer[position++].toInt() and 0xFF else -1

    private fun read(array: ByteArray, offset: Int, length: Int): Int {
        if (position == limit) {
            // What is big goes straight to where it is wanted.
            if (length >= buffer.size) return input.read(array, offset, length)
            if (!fill()) return -1
        }
        val count = minOf(length, limit - position)
        System.arraycopy(buffer, position, array, offset, count)
        position += count
        return count
    }

    private var left = 0

    private fun line(): String? {
        val line = StringBuilder()
        while (true) {
            val byte = read()
            if (byte == -1) return if (line.isEmpty()) null else throw EOFException()
            if (--left < 0) throw HttpException(431, "Headers too long")
            if (byte == '\n'.code) return line.toString().removeSuffix("\r")
            line.append(byte.toChar())
        }
    }

    class Request(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>) {
        val keepsOpen: Boolean get() = !headers["connection"].equals("close", true)
    }

    /** The next one, or null when the other side has left. */
    fun next(): Request? {
        left = MAX_HEADERS
        val first = (line() ?: return null).split(' ')
        if (first.size != 3 || !first[2].startsWith("HTTP/1.")) throw HttpException(400, "Not HTTP/1.1")
        val headers = HashMap<String, String>()
        while (true) {
            val line = line() ?: throw EOFException()
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) headers[line.substring(0, colon).lowercase()] = line.substring(colon + 1).trim()
        }
        val target = first[1]
        return Request(first[0], target.substringBefore('?'), query(target.substringAfter('?', "")), headers)
    }

    private fun query(text: String): Map<String, String> = try {
        text.split('&').filter { it.isNotEmpty() }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
        }
    } catch (e: IllegalArgumentException) {
        throw HttpException(400, "Bad address")
    }

    /** What comes with [request]: it has to be read to its end before the next one. */
    fun body(request: Request, output: OutputStream): Body {
        val isChunked = request.headers["transfer-encoding"].orEmpty().contains("chunked", true)
        val length = request.headers["content-length"]?.let {
            it.toLongOrNull()?.takeIf { length -> length >= 0 } ?: throw HttpException(400, "Bad length")
        }
        if (request.headers["expect"].equals("100-continue", true)) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
            output.flush()
        }
        return Body(isChunked, if (isChunked) 0 else length ?: 0)
    }

    inner class Body(private val isChunked: Boolean, private var remaining: Long) {
        private var isFirst = true
        var isDone = !isChunked && remaining == 0L
            private set

        /** -1 at its end; if the other side leaves before, it fails. */
        fun read(array: ByteArray): Int {
            if (isChunked && remaining == 0L && !isDone) nextChunk()
            if (isDone) return -1
            val count = read(array, 0, minOf(array.size.toLong(), remaining).toInt())
            if (count <= 0) throw EOFException("The other device left")
            remaining -= count
            if (remaining == 0L && !isChunked) isDone = true
            return count
        }

        private fun nextChunk() {
            left = MAX_HEADERS
            if (!isFirst) line()
            isFirst = false
            remaining = line()?.substringBefore(';')?.trim()?.toLongOrNull(16)?.takeIf { it >= 0 } ?: throw IOException("Bad chunk")
            if (remaining > 0) return
            while (!line().isNullOrEmpty()) Unit
            isDone = true
        }

        fun text(max: Int): String {
            if (remaining > max) throw HttpException(413, "Too long")
            val result = java.io.ByteArrayOutputStream(minOf(remaining.toInt(), 64 * 1024).coerceAtLeast(64))
            val part = ByteArray(16 * 1024)
            while (true) {
                val count = read(part)
                if (count == -1) return result.toString("UTF-8")
                if (result.size() + count > max) throw HttpException(413, "Too long")
                result.write(part, 0, count)
            }
        }
    }

    companion object {
        private const val MAX_HEADERS = 16 * 1024
    }
}

/** What is answered instead of doing what was asked. */
internal class HttpException(val status: Int, message: String) : IOException(message)
