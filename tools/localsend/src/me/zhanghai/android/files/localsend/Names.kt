/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import java.io.File
import java.io.IOException
import java.text.Normalizer

/** The names of what arrives are chosen by the other device: none leaves the folder. */
internal object Names {
    private const val MAX_BYTES = 240
    private const val MAX_DEPTH = 40

    /** The folders and the name of a file, or null if it points out of the folder. */
    fun split(name: String): List<String>? {
        if (name.startsWith('/') || name.startsWith('\\') || name.length > 4096) return null
        val parts = Normalizer.normalize(name, Normalizer.Form.NFC).split('/', '\\').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.size > MAX_DEPTH || parts.any { it.trim() == ".." }) return null
        return parts.map { clean(it) }
    }

    /** As the memory of a phone takes it, which can be FAT. */
    fun clean(name: String): String {
        val plain = buildString {
            for (c in name) append(if (c.isISOControl() || c in "\"*/:<>?\\|") '_' else c)
        }.trimEnd('.', ' ').trimStart(' ')
        return shorten(plain).ifEmpty { "untitled" }
    }

    /** What is cut is the middle: the extension says what it is. */
    private fun shorten(name: String): String {
        if (name.toByteArray().size <= MAX_BYTES) return name
        val dot = name.lastIndexOf('.')
        val extension = if (dot > 0 && name.length - dot <= 16) name.substring(dot) else ""
        var end = name.length - extension.length
        while (end > 0 && (name.substring(0, end) + extension).toByteArray().size > MAX_BYTES) --end
        if (end > 0 && name[end - 1].isHighSurrogate()) --end
        return name.substring(0, end) + extension
    }

    /** [parts] inside [folder], with a number when there is one already: nothing is replaced. */
    @Throws(IOException::class)
    fun free(folder: File, parts: List<String>): File {
        val parent = parts.dropLast(1).fold(folder) { parent, name -> File(parent, name) }
        val root = folder.canonicalPath
        val real = parent.canonicalPath
        // Through a link that was already there.
        if (real != root && !real.startsWith(root + File.separator)) throw IOException("Out of the folder: $parts")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) throw IOException("Cannot create $parent")
        val name = parts.last()
        val dot = name.lastIndexOf('.').let { if (it > 0) it else name.length }
        var file = File(parent, name)
        var count = 2
        while (file.exists()) file = File(parent, name.substring(0, dot) + " (${count++})" + name.substring(dot))
        return file
    }
}
