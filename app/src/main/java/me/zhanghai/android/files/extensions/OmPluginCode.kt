/*
 * Copyright (c) 2026 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.extensions

import android.content.Context
import android.os.Build
import android.util.Log
import dalvik.system.DexClassLoader
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.R
import me.zhanghai.android.files.viewer.audio.OnlinePlayback
import me.zhanghai.android.files.viewer.audio.OnlineWork
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * Code a plugin brings for the app itself to run. It can do all the app can, so it is not enough
 * that a repository publishes it: only the code whose SHA-256 is written here is installed, and
 * nobody who gets into a repository can change what the app runs.
 */
object OmPluginCode {
    const val FILE_NAME = "code.jar"
    const val JAVA_TOOLS = "java_tools"
    const val KEY_ATTESTATION = "key_attestation"
    const val MCP = "mcp"
    const val MUSIC = "music"
    const val LOCALSEND = "localsend"

    /** The SHA-256 of the [FILE_NAME] that this version of the app was tested with. */
    internal var trusted: Map<String, String> = mapOf(
        JAVA_TOOLS to "b02933769b0dce8c18e50ae5db94a0555aa02082fed627a69684342e0b6213b7",
        KEY_ATTESTATION to "86517e3a351d604f43a8b311144e68732c2901f4ac7326a8daba6fa8ac01ffdb",
        MCP to "f3ee799fa40183f025e60a57e6dc47600d6c4547a0034147d56c0c19b96ab9d9",
        MUSIC to "a1daf6f50737a3403510f36bbb5d0564242cc06f102c0885fb1d86d0cead4d33",
        LOCALSEND to "d4ba436d67d2555b97ec2f1bab989ba11e65112e93dedc913caa1818d3d32362"
    )

    /** The class in it that the app starts from: a [PluginScreen] for the ones of [SCREENS]. */
    private val IMPLEMENTATIONS = mapOf(
        JAVA_TOOLS to "me.zhanghai.android.files.javatools.JavaToolsImpl",
        KEY_ATTESTATION to "me.zhanghai.android.files.keyattestation.KeyAttestationScreen",
        MCP to "me.zhanghai.android.files.mcp.McpScreen",
        MUSIC to "me.zhanghai.android.files.music.MusicScreen",
        LOCALSEND to "me.zhanghai.android.files.localsend.LocalSendScreen"
    )
    private val SCREENS = setOf(KEY_ATTESTATION, MCP, MUSIC, LOCALSEND)

    /** The [PluginService] of the ones that go on without a screen. */
    private val SERVICES = mapOf(
        MCP to "me.zhanghai.android.files.mcp.McpService",
        LOCALSEND to "me.zhanghai.android.files.localsend.LocalSendService"
    )

    /** The plugin is a screen of its own: see [OmPluginScreenActivity]. */
    fun hasScreen(name: String): Boolean = name in SCREENS

    /** It goes on without a screen until it is stopped: see [OmPluginService]. */
    fun hasService(name: String): Boolean = name in SERVICES

    /** Its service waits most of the time, and says itself when the phone has to be awake. */
    fun rests(name: String): Boolean = name == LOCALSEND

    /** Its screen takes the files that are chosen in the list: see [OmPluginScreenActivity.chosenFiles]. */
    fun sendsFiles(name: String): Boolean = name == LOCALSEND

    /** What each one keeps out of its folder, in noBackupFilesDir: for the MCP server, who can connect. */
    private val DATA = mapOf(MCP to listOf("om_mcp.json", "om_mcp.json.bak", "om_mcp.json.new", "om_mcp_log.jsonl"), MUSIC to listOf("om_music.json", "om_music.json.bak", "om_music.json.new", "om_music_lyrics"), LOCALSEND to listOf("om_localsend.json", "om_localsend.json.bak", "om_localsend.json.new", "om_localsend.key"))

    /** What it does while nobody looks: see [OnlineJob]. */
    private const val MUSIC_WORK = "me.zhanghai.android.files.music.MusicWork"

    private const val DIR = "code"
    private const val DONE = "sha256"
    private val DEX = Regex("classes\\d*\\.dex")

    fun verify(name: String, content: ByteArray?) {
        val sha256 = trusted[name] ?: throw OmSecurityException("Unknown code \"$name\"")
        if (content == null) throw OmFormatException("$FILE_NAME is missing")
        if (!OmPackageSecurity.matchesSha256(content, sha256)) {
            throw OmSecurityException("The code of \"$name\" is not the one this version of OpenManager works with")
        }
    }

    /**
     * Leaves the DEX files of the verified [FILE_NAME] ready in the plugin's [folder]: read from
     * inside a compressed file, Android would hold them whole in memory.
     */
    fun unpack(folder: File, name: String) {
        val jar = File(folder, FILE_NAME)
        val dir = File(folder, DIR)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
        ZipInputStream(jar.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!DEX.matches(entry.name)) continue
                val dex = File(dir, entry.name)
                dex.outputStream().use { zip.copyTo(it) }
                // Android 14 does not load code that can be written.
                dex.setReadOnly()
            }
        }
        if (dexFiles(folder).isEmpty()) throw OmFormatException("$FILE_NAME has no code")
        jar.delete()
        File(dir, DONE).writeText(trusted.getValue(name))
    }

    /** Whether the code in [folder] is the one this version of the app works with. */
    fun isReady(folder: File, name: String): Boolean =
        runCatching { File(File(folder, DIR), DONE).readText() == trusted[name] }.getOrDefault(false)

    /** All of it is built for Android 7 and later. */
    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N

    /** Starts the code in [folder], which must be [isReady]: call it off the main thread. */
    @Throws(IOException::class)
    fun load(context: Context, folder: File, name: String): Any = instantiate(context, folder, name, IMPLEMENTATIONS.getValue(name))

    /** Starts the service of an installed plugin: call it off the main thread. */
    @Throws(IOException::class)
    fun loadService(context: Context, manifest: OmPluginManifest): PluginService {
        if (!isSupported) throw IOException(context.getString(R.string.om_plugin_code_android_7))
        val folder = OmExtensionStorage.pluginDir(context.filesDir, manifest.id)
        val className = SERVICES[manifest.code]
        if (className == null || !isReady(folder, manifest.code)) throw IOException(context.getString(R.string.om_plugin_code_outdated))
        return instantiate(context, folder, manifest.code, className) as PluginService
    }

    /** The work of the music plugin, or null if it is not there or not on: call it off the main thread. */
    @Throws(IOException::class)
    fun loadMusicWork(context: Context): OnlineWork? {
        OmPluginManager.initialize(context)
        val manifest = OmPluginManager.installedPlugins().firstOrNull { it.manifest.code == MUSIC && it.enabled }?.manifest ?: return null
        val folder = OmExtensionStorage.pluginDir(context.filesDir, manifest.id)
        // Not for this version of the app: it waits for the update of the plugin.
        if (!isSupported || !isReady(folder, MUSIC)) return OnlineWork { _, _ -> }
        return instantiate(context, folder, MUSIC, MUSIC_WORK) as OnlineWork
    }

    /** One for each code: its screen and its service see the same. */
    private val loaders = HashMap<String, ClassLoader>()

    /**
     * The plugin is removed: nothing of what it kept is left, neither on the phone nor in memory.
     * Installed again, it starts from zero, and no key given before works.
     */
    fun forget(context: Context, name: String) {
        if (name !in IMPLEMENTATIONS) return
        synchronized(loaders) { loaders.remove(name) }
        for (file in DATA[name].orEmpty()) File(context.noBackupFilesDir, file).deleteRecursively()
        if (name == MUSIC) OnlinePlayback.forget(context)
        File(context.codeCacheDir, name).deleteRecursively()
    }

    private fun instantiate(context: Context, folder: File, name: String, className: String): Any {
        val start = System.nanoTime()
        val path = dexFiles(folder).joinToString(File.pathSeparator) { it.path }
        val optimized = File(context.codeCacheDir, name).apply { mkdirs() }
        val loaded = try {
            synchronized(loaders) {
                loaders.getOrPut(name) { DexClassLoader(path, optimized.path, null, OmPluginCode::class.java.classLoader) }
            }.loadClass(className).getConstructor().newInstance()
        } catch (e: ReflectiveOperationException) {
            throw IOException("$name: $e", e)
        } catch (e: LinkageError) {
            throw IOException("$name: $e", e)
        }
        if (BuildConfig.DEBUG) Log.i("OMClass", "$name loaded in ${(System.nanoTime() - start) / 1_000_000} ms")
        return loaded
    }

    fun dexFiles(folder: File): List<File> = generateSequence(1) { it + 1 }
        .map { File(File(folder, DIR), if (it == 1) "classes.dex" else "classes$it.dex") }
        .takeWhile { it.isFile }
        .toList()
}
