/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.util.Log
import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.archive.FileInputSource
import com.reandroid.arsc.chunk.xml.ResXmlDocument
import com.reandroid.arsc.value.ValueType
import me.zhanghai.android.files.viewer.dex.DexTranslationEngine
import java.io.Closeable
import java.io.File
import java.io.IOException

/**
 * What a clone has under another name: its package, its providers and its permissions. The code
 * and the resources of the app say them too, and with only the manifest changed many apps close
 * as they open, looking for a provider or for a resource of a package that is not there (#63).
 */
internal class ClonedNames(private val oldPackage: String, private val newPackage: String) {
    private val renamed = HashMap<String, String>().apply { put(oldPackage, newPackage) }

    fun add(old: String, new: String) {
        if (old != new) renamed[old] = new
    }

    /** What [text] is called in the clone, or null if it does not change. */
    fun of(text: String): String? {
        renamed[text]?.let { return it }
        if (!text.startsWith(CONTENT)) return null
        val authority = text.substring(CONTENT.length).substringBefore('/')
        // A package is not a provider, although both can have the same name.
        val new = renamed[authority] ?: return null
        return CONTENT + new + text.substring(CONTENT.length + authority.length)
    }

    /**
     * The files of the new code are in [workDir] until the APK is written.
     *
     * @return how many DEX files could not be changed.
     */
    fun apply(module: ApkModule, workDir: File): Int {
        applyToResources(module)
        return applyToCode(module, workDir)
    }

    private fun applyToResources(module: ApkModule) {
        if (!module.hasTableBlock()) return
        val table = module.tableBlock
        // All of them are found before any changes.
        table.stringPool.mapNotNull { item -> item?.get()?.let { of(it) }?.let { item to it } }.forEach { (item, new) -> item.set(new) }
        // As the build tools do: the table has the name of the app, which getIdentifier() is given.
        for (block in table.listPackages()) if (block.name == oldPackage) block.name = newPackage
        // Searches, synchronizations and settings screens name the app and its providers.
        for (file in module.listResFiles()) {
            if (!file.isBinaryXml || file.pickOne()?.typeName != "xml") continue
            try {
                val document = file.readAsXmlDocument()
                if (applyTo(document)) {
                    document.refreshFull()
                    module.add(ByteInputSource(document.bytes, file.filePath))
                }
            } catch (e: Exception) {
                keptAsItWas(file.filePath, e)
            }
        }
    }

    private fun applyTo(document: ResXmlDocument): Boolean {
        var isChanged = false
        val elements = document.documentElement?.recursiveElements() ?: return false
        while (elements.hasNext()) {
            val element = elements.next() ?: continue
            for (attribute in element.attributes) {
                if (attribute.valueType != ValueType.STRING) continue
                val new = of(attribute.valueAsString ?: continue) ?: continue
                attribute.setValueAsString(new)
                isChanged = true
            }
        }
        return isChanged
    }

    private fun applyToCode(module: ApkModule, workDir: File): Int {
        var failed = 0
        for (source in module.listDexFiles()) {
            val old = File(workDir, source.name + ".old")
            val new = File(workDir, source.name)
            try {
                source.openStream().use { input -> old.outputStream().use { input.copyTo(it) } }
                if (DexTranslationEngine.replaceStrings(old, new, ::of) > 0) module.add(FileInputSource(new, source.name))
            } catch (e: Exception) {
                keptAsItWas(source.name, e)
                ++failed
            } catch (e: OutOfMemoryError) {
                keptAsItWas(source.name, e)
                ++failed
            } finally {
                old.delete()
            }
        }
        return failed
    }

    private fun keptAsItWas(path: String, e: Throwable) {
        // There is no log in the unit tests.
        runCatching { Log.w(TAG, "$path stays as it was", e) }
    }

    /** A folder of its own that is not left behind. */
    class WorkDir : Closeable {
        val file: File = File.createTempFile("om_clone_", "").apply {
            if (!delete() || !mkdirs()) throw IOException(path)
        }

        override fun close() {
            file.deleteRecursively()
        }
    }

    companion object {
        private const val TAG = "OMClone"
        private const val CONTENT = "content://"
    }
}
