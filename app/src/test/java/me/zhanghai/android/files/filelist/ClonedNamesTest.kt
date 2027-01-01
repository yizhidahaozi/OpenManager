/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue
import com.android.tools.smali.smali.Smali
import com.android.tools.smali.smali.SmaliOptions
import com.reandroid.apk.ApkModule
import com.reandroid.archive.FileInputSource
import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ClonedNamesTest {
    private val names = ClonedNames("com.old", "com.old.clone").apply {
        add("com.old.files", "com.old.clone.files")
        add("fixed.authority", "com.old.clone.provider.fixed.authority")
    }

    @Test
    fun `only the names of the app change`() {
        assertEquals("com.old.clone", names.of("com.old"))
        assertEquals("com.old.clone.files", names.of("com.old.files"))
        assertEquals("content://com.old.clone.files/a/com.old", names.of("content://com.old.files/a/com.old"))
        assertEquals("content://com.old.clone.provider.fixed.authority", names.of("content://fixed.authority"))
        // Classes keep their names, and so do the apps that begin like this one.
        for (text in listOf("com.old.MainActivity", "com.older", "", "content://", "content://media/external", "See com.old", "COM.OLD")) {
            assertNull(text, names.of(text))
        }
    }

    @Test
    fun `a clone has its name in the code and in the resources`() {
        val dir = Files.createTempDirectory("om_cloned_names").toFile()
        try {
            val smali = File(dir, "Main.smali").apply {
                writeText(
                    """
                    .class public Lcom/old/Main;
                    .super Ljava/lang/Object;
                    .field public static final ID:Ljava/lang/String; = "com.old"
                    .method public static f()V
                        .registers 1
                        const-string v0, "com.old.files"
                        const-string v0, "com.old.Main"
                        return-void
                    .end method
                    """.trimIndent()
                )
            }
            val dex = File(dir, "classes.dex")
            assertTrue(Smali.assemble(SmaliOptions().apply { apiLevel = 28; outputDexFile = dex.path }, listOf(smali.path)))
            val apk = File(dir, "app.apk")
            ApkModule().use { module ->
                val manifest = AndroidManifestBlock.empty()
                manifest.packageName = "com.old"
                manifest.minSdkVersion = 23
                manifest.targetSdkVersion = 34
                val app = manifest.getOrCreateApplicationElement()
                app.getOrCreateAndroidAttribute("process", ApkQuickEditEngine.ATTR_PROCESS).setValueAsString("com.old")
                app.newElement("provider").apply {
                    getOrCreateAndroidAttribute("name", ApkQuickEditEngine.ATTR_NAME).setValueAsString(".Files")
                    getOrCreateAndroidAttribute("authorities", ApkQuickEditEngine.ATTR_AUTHORITIES).setValueAsString("com.old.files")
                }
                module.setManifest(manifest)
                val table = TableBlock()
                val resources = table.newPackage(0x7f, "com.old")
                resources.getOrCreate("", "string", "authority").setValueAsString("com.old.files")
                resources.getOrCreate("", "string", "about").setValueAsString("This is com.old")
                module.setTableBlock(table)
                module.add(FileInputSource(dex, "classes.dex"))
                module.writeApk(apk)
            }
            val clone = ApkQuickEditEngine.applyQuickEdit(
                apk, File(dir, "clone.apk"),
                ApkQuickEditEngine.QuickEditOptions(packageName = "com.old.clone", onCodeFailed = { throw AssertionError("$it DEX files failed") })
            )
            ApkModule.loadApkFile(clone).use { module ->
                val app = module.androidManifest.applicationElement
                assertEquals("com.old.clone", app.searchAttributeByResourceId(ApkQuickEditEngine.ATTR_PROCESS).valueAsString)
                val resources = module.tableBlock.pickOne()
                assertEquals("com.old.clone", resources.name)
                fun text(name: String) = module.tableBlock.getResource(resources, "string", name).get().valueAsString
                assertEquals("com.old.clone.files", text("authority"))
                assertEquals("This is com.old", text("about"))
                val new = File(dir, "new.dex")
                module.listDexFiles().single().openStream().use { input -> new.outputStream().use { input.copyTo(it) } }
                val main = ApktoolEngine.loadDexSafely(new).classes.single()
                assertEquals("Lcom/old/Main;", main.type)
                assertEquals("com.old.clone", (main.staticFields.single().initialValue as StringEncodedValue).value)
                assertEquals(
                    listOf("com.old.clone.files", "com.old.Main"),
                    main.methods.single().implementation!!.instructions.mapNotNull {
                        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string
                    }
                )
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
