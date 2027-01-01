/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import android.webkit.MimeTypeMap
import java8.nio.file.DirectoryIteratorException
import java8.nio.file.Files
import java8.nio.file.LinkOption
import java8.nio.file.Path
import java8.nio.file.attribute.BasicFileAttributes
import java.io.IOException

/** What is going to be sent: files of any place the app can read, also of a server or inside a ZIP. */
internal class Chosen(val title: String, val items: List<Sender.Item>, val failed: Int, val text: String? = null) {
    class Counter(private val paths: List<Path>) {
        private val items = ArrayList<Sender.Item>()
        private var failed = 0

        fun count(): Chosen {
            for (path in paths) add(path, name(path), 0)
            val title = name(paths.first()) + if (paths.size > 1) " (+${paths.size - 1})" else ""
            return Chosen(title, items, failed)
        }

        private fun name(path: Path): String = path.fileName?.toString()?.trimEnd('/')?.ifEmpty { null } ?: "files"

        private fun add(path: Path, name: String, depth: Int) {
            if (items.size >= MAX_FILES) {
                ++failed
                return
            }
            try {
                // A link chosen by the person is what it points to; one inside a folder could go round for ever.
                val attributes = if (depth == 0) Files.readAttributes(path, BasicFileAttributes::class.java)
                else Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                when {
                    attributes.isDirectory -> if (depth < 60) {
                        Files.newDirectoryStream(path).use { stream -> for (child in stream) add(child, name + "/" + name(child), depth + 1) }
                    }
                    attributes.isRegularFile -> {
                        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                        items += Sender.Item(name, attributes.size(), type ?: "application/octet-stream", attributes.lastModifiedTime().toMillis()) { Files.newInputStream(path) }
                    }
                }
            } catch (e: IOException) {
                ++failed
            } catch (e: DirectoryIteratorException) {
                ++failed
            }
        }
    }

    private companion object {
        /** The list goes to the other device in one piece. */
        const val MAX_FILES = 50_000
    }
}
