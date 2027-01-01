/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import org.json.JSONException
import org.json.JSONObject
import java.net.InetAddress

/** A device that speaks the protocol of LocalSend: this one, or one of the network. */
internal data class Device(
    val alias: String,
    val model: String,
    val type: String,
    /** SHA-256 of its certificate; with plain HTTP, any text. */
    val fingerprint: String,
    val port: Int,
    val isHttps: Boolean,
    val address: InetAddress? = null,
    val version: String = VERSION
) {
    fun toJson(): JSONObject = JSONObject()
        .put("alias", alias).put("version", version).put("deviceModel", model).put("deviceType", type)
        .put("fingerprint", fingerprint).put("port", port).put("protocol", if (isHttps) "https" else "http")
        .put("download", false)

    companion object {
        const val VERSION = "2.1"
        const val PORT = 53317
        const val GROUP = "224.0.0.167"

        /** What [json] does not say is taken from [port] and [isHttps]: an answer leaves them out. */
        @Throws(JSONException::class)
        fun fromJson(json: JSONObject, address: InetAddress?, port: Int = PORT, isHttps: Boolean = true): Device {
            val given = json.optInt("port", port)
            return Device(
                clean(json.getString("alias"), 60).ifEmpty { "?" }, clean(json.optString("deviceModel"), 40),
                json.optString("deviceType", "desktop"), json.getString("fingerprint").take(200),
                if (given in 1..65535) given else port,
                json.optString("protocol").let { if (it.isEmpty()) isHttps else it == "https" }, address,
                json.optString("version", "1.0").take(10)
            )
        }

        /** Names come from the network: in one line, without what could hide or turn the text around. */
        fun clean(text: String, max: Int): String {
            val plain = text.take(max * 4).filterNot {
                it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() || it == '\u2028' || it == '\u2029'
            }.trim()
            return if (plain.length > max) plain.take(max) + "…" else plain
        }
    }
}
