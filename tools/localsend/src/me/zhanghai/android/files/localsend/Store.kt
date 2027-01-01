/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** What the person has chosen. */
internal class Store(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "om_localsend.json"))
    val keyFile = File(context.noBackupFilesDir, "om_localsend.key")
    private val json = runCatching { JSONObject(String(file.readFully())) }.getOrDefault(JSONObject())

    @Synchronized
    private fun put(key: String, value: String) {
        json.put(key, value)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().toByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
        }
    }

    @get:Synchronized
    val alias: String get() = json.optString("alias").ifEmpty { Device.clean(Build.MODEL ?: "", 40).ifEmpty { "OpenManager" } }

    fun setAlias(value: String) = put("alias", Device.clean(value, 40))

    /** Empty for none. */
    @get:Synchronized
    val pin: String get() = json.optString("pin")

    fun setPin(value: String) = put("pin", value.filter { it.isLetterOrDigit() }.take(12))

    @get:Synchronized
    val folder: File get() = json.optString("folder").ifEmpty { null }?.let { File(it) }
        ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "LocalSend")

    fun setFolder(value: String) = put("folder", value)
}
