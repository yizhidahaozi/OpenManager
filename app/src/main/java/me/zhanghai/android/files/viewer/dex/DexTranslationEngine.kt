/*
 * Copyright (c) 2026 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.viewer.dex

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.dexbacked.reference.DexBackedStringReference
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.value.EncodedValue
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction31c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue
import com.android.tools.smali.dexlib2.rewriter.DexRewriter
import com.android.tools.smali.dexlib2.rewriter.Rewriter
import com.android.tools.smali.dexlib2.rewriter.RewriterModule
import com.android.tools.smali.dexlib2.rewriter.Rewriters
import java.io.File
import java.io.IOException
import me.zhanghai.android.files.filelist.ApktoolEngine
import me.zhanghai.android.files.viewer.arsc.ArscTranslationGuard

/**
 * Translation mode of a DEX: lists the strings its code loads and changes them.
 *
 * Only `const-string` and `const-string/jumbo` are read and written. The names of classes, methods
 * and fields, the annotations, the initial values and the debug data share the same string pool,
 * so a string is never changed there: each instruction gets a reference to the new text, and
 * whatever else used the old one keeps it.
 */
object DexTranslationEngine {

    class Entry(
        val original: String,
        /** Instructions that load it, in all the DEX files read. */
        val usageCount: Int,
        val sampleClass: String,
        val sampleMethod: String,
        val sampleDexName: String,
        val isTranslatable: Boolean
    ) {
        /** Empty while it has none. */
        var translation: String = ""
        var savedTranslation: String = ""

        val isEdited: Boolean
            get() = translation != savedTranslation
        val isTranslated: Boolean
            get() = translation.isNotEmpty() && translation != original
        val hasFormatWarning: Boolean
            get() = changesFormat(original, translation)
    }

    /** The strings loaded by the code of one DEX. */
    class ScannedDex(val file: File, val name: String, val strings: Set<String>)

    class Scan(val dexes: List<ScannedDex>, val entries: List<Entry>)

    data class ReplaceResult(val instructions: Int, val classes: Int)

    private class Usage(val sampleClass: String, val sampleMethod: String, val dexName: String) {
        var count = 0
    }

    private fun isConstString(insn: Instruction): Boolean =
        insn.opcode == Opcode.CONST_STRING || insn.opcode == Opcode.CONST_STRING_JUMBO

    /**
     * The strings that the code of [dex] loads, each decoded once: dexlib2 does it again at every
     * reference, slow for one of megabytes.
     */
    private class CodeStrings(private val dex: DexBackedDexFile) {
        private val known = arrayOfNulls<String>(dex.stringSection.size)

        fun of(insn: Instruction): String {
            val ref = (insn as ReferenceInstruction).reference as StringReference
            val index = (ref as? DexBackedStringReference)?.stringIndex ?: -1
            if (index !in known.indices) return ref.string
            return known[index] ?: ref.string.also { known[index] = it }
        }

        /** Calls [action] with the class, the method and the text of every const-string. */
        inline fun forEach(action: (ClassDef, String, String) -> Unit) {
            for (cls in dex.classes) {
                for (method in cls.methods) {
                    val instructions = method.implementation?.instructions ?: continue
                    for (insn in instructions) {
                        if (isConstString(insn)) action(cls, method.name, of(insn))
                    }
                }
            }
        }
    }

    /**
     * Reads the strings of [sources] (a file and the name to show for it), in the order the code
     * loads them. The same text used in several places is one entry.
     */
    fun scan(sources: List<Pair<File, String>>, checkCancelled: () -> Unit = {}): Scan {
        val usages = LinkedHashMap<String, Usage>()
        val dexes = sources.map { (file, name) ->
            checkCancelled()
            val strings = HashSet<String>()
            CodeStrings(ApktoolEngine.loadDexSafely(file)).forEach { cls, method, text ->
                strings += text
                usages.getOrPut(text) { Usage(cls.type, method, name) }.count++
            }
            ScannedDex(file, name, strings)
        }
        checkCancelled()
        val entries = usages.entries.filter { it.key.isNotBlank() }.map { (text, usage) ->
            Entry(
                original = text,
                usageCount = usage.count,
                sampleClass = className(usage.sampleClass),
                sampleMethod = usage.sampleMethod,
                sampleDexName = usage.dexName,
                isTranslatable = DexTranslationFilter.isTranslatable(text)
            )
        }
        return Scan(dexes, entries)
    }

    /**
     * Writes to [output] the DEX [source] with every string of the code that is a key of
     * [translations] replaced, in the DEX format of [source], which is not touched. What was
     * written is read again: if its code does not load exactly the strings expected, this fails
     * and [output] is deleted.
     */
    fun translate(source: File, translations: Map<String, String>, output: File): ReplaceResult {
        require(source.absolutePath != output.absolutePath) { "The original DEX is not written over" }
        val dex = ApktoolEngine.loadDexSafely(source)
        val strings = CodeStrings(dex)
        val expected = HashMap<String, Int>()
        val affected = LinkedHashMap<String, ClassDef>()
        var replaced = 0
        strings.forEach { cls, _, text ->
            val written = translations[text] ?: text
            if (written != text) {
                replaced++
                affected[cls.type] = cls
            }
            expected[written] = (expected[written] ?: 0) + 1
        }
        val rewriter = rewriterOf(strings, translations)
        try {
            // Its header says which DEX format to write.
            source.copyTo(output, overwrite = true)
            if (affected.isNotEmpty()) {
                val replacements = affected.mapValues { rewriter.classDefRewriter.rewrite(it.value) }
                DexEngine.writeWithReplacedClasses(dex, replacements, output)
                verify(dex.classes.size, output, expected)
            }
        } catch (t: Throwable) {
            output.delete()
            throw t
        }
        return ReplaceResult(replaced, affected.size)
    }

    /**
     * Writes [source] in [output] with the strings that [change] gives another text for: those the
     * code loads and the first values of the fields. Nothing is written when there are none.
     */
    @Throws(IOException::class)
    fun replaceStrings(source: File, output: File, change: (String) -> String?): Int {
        val dex = ApktoolEngine.loadDexSafely(source)
        // Asked once for each string, and not for each time it is used.
        val changed = HashMap<String, String>()
        for (index in 0 until dex.stringSection.size) {
            val text = dex.stringSection[index]
            change(text)?.let { changed[text] = it }
        }
        if (changed.isEmpty()) return 0
        val strings = CodeStrings(dex)
        fun isAffected(cls: ClassDef): Boolean =
            cls.staticFields.any { (it.initialValue as? StringEncodedValue)?.value in changed } ||
                cls.methods.any { method ->
                    method.implementation?.instructions?.any { isConstString(it) && strings.of(it) in changed } == true
                }
        val affected = dex.classes.filter { isAffected(it) }
        if (affected.isEmpty()) return 0
        val rewriter = DexRewriter(object : RewriterModule() {
            override fun getInstructionRewriter(rewriters: Rewriters): Rewriter<Instruction> =
                Rewriter<Instruction> { insn ->
                    val text = if (isConstString(insn)) changed[strings.of(insn)] else null
                    if (text != null) loadString(insn, text) else insn
                }

            override fun getEncodedValueRewriter(rewriters: Rewriters): Rewriter<EncodedValue> {
                val others = super.getEncodedValueRewriter(rewriters)
                return Rewriter<EncodedValue> { value ->
                    val text = (value as? StringEncodedValue)?.let { changed[it.value] }
                    if (text != null) ImmutableStringEncodedValue(text) else others.rewrite(value)
                }
            }
        })
        try {
            // Its header says which DEX format to write.
            source.copyTo(output, overwrite = true)
            DexEngine.writeWithReplacedClasses(dex, affected.associate { it.type to rewriter.classDefRewriter.rewrite(it) }, output)
            if (ApktoolEngine.loadDexSafely(output).classes.size != dex.classes.size) {
                throw IOException("The new DEX does not match the original")
            }
        } catch (t: Throwable) {
            output.delete()
            throw t
        }
        return affected.size
    }

    /** Changes the operand of the instructions and leaves everything else of a class as it is. */
    private fun rewriterOf(strings: CodeStrings, translations: Map<String, String>) =
        DexRewriter(object : RewriterModule() {
            override fun getInstructionRewriter(rewriters: Rewriters): Rewriter<Instruction> =
                Rewriter<Instruction> { insn ->
                    val translated = if (isConstString(insn)) translations[strings.of(insn)] else null
                    if (translated != null) loadString(insn, translated) else insn
                }
        })

    private fun loadString(insn: Instruction, text: String): Instruction {
        val register = (insn as OneRegisterInstruction).registerA
        val reference = ImmutableStringReference(text)
        // The writer makes a const-string jumbo by itself when its index does not fit in 16 bits.
        return if (insn.opcode == Opcode.CONST_STRING) {
            ImmutableInstruction21c(Opcode.CONST_STRING, register, reference)
        } else {
            ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, register, reference)
        }
    }

    private fun verify(classCount: Int, output: File, expected: Map<String, Int>) {
        val written = ApktoolEngine.loadDexSafely(output)
        val found = HashMap<String, Int>()
        CodeStrings(written).forEach { _, _, text -> found[text] = (found[text] ?: 0) + 1 }
        if (written.classes.size != classCount || found != expected) {
            throw IOException("The translated DEX does not match the original")
        }
    }

    // %s, %1$s, %.2f... in the order they are written, without the flag " " ("100% free").
    private val PRINTF = Regex("""%%|%(\d+\$)?[-#+0,(]*\d*(?:\.\d+)?(?:[tT][a-zA-Z]|[bBhHsScCdoxXeEfgGaAn])""")

    /**
     * Whether [translation] has other format marks than [original], which makes String.format()
     * fail when the app runs. "%s of %d" as "%d de %s" is one more case: marks without a number
     * take the arguments in order.
     */
    fun changesFormat(original: String, translation: String): Boolean {
        if (translation.isEmpty() || translation == original) return false
        if (ArscTranslationGuard.hasPlaceholderMismatch(original, translation)) return true
        val before = PRINTF.findAll(original).toList()
        val after = PRINTF.findAll(translation).toList()
        fun inOrder(marks: List<MatchResult>): List<String> =
            marks.filter { it.value != "%%" && it.groupValues[1].isEmpty() }.map { it.value }
        return inOrder(before) != inOrder(after) ||
            before.count { it.value == "%%" } != after.count { it.value == "%%" }
    }

    /**
     * [translated] with the spaces and line breaks around [original]: the code joins pieces such as
     * "Hello, " to a name, and a translator trims them.
     */
    fun keepEdges(original: String, translated: String): String {
        val body = translated.trim()
        if (body.isEmpty() || original.isBlank()) return translated
        return original.takeWhile { it.isWhitespace() } + body + original.takeLastWhile { it.isWhitespace() }
    }

    /** `Lcom/example/Main$1;` → `com.example.Main$1`. */
    private fun className(descriptor: String): String =
        descriptor.removePrefix("L").removeSuffix(";").replace('/', '.')
}
