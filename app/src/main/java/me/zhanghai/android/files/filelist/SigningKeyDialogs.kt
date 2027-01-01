/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.text.InputType
import android.util.Log
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.R
import java.io.IOException

/** The signature of the APKs: which one is used, and bringing one in once (#67). */
object SigningKeyDialogs {
    private const val TAG = "OMSignKeys"

    /** What the one that is used is called. */
    fun currentName(activity: FragmentActivity): String =
        SigningKeys.selected(activity)?.name ?: activity.getString(R.string.om_sign_key_automatic)

    /** @param onChanged also when nothing did. */
    fun show(activity: FragmentActivity, onChanged: () -> Unit = {}) {
        val names = SigningKeys.names(activity)
        val items = listOf(activity.getString(R.string.om_sign_key_automatic)) + names
        val current = SigningKeys.selected(activity)?.name
        var chosen = names.indexOf(current) + 1
        lateinit var dialog: AlertDialog
        dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.om_sign_key_title)
            .setSingleChoiceItems(items.toTypedArray(), chosen) { _, which ->
                chosen = which
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = which > 0
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                SigningKeys.select(activity, names.getOrNull(chosen - 1))
                onChanged()
            }
            .setNegativeButton(R.string.om_sign_key_remove) { _, _ ->
                names.getOrNull(chosen - 1)?.let { confirmRemoval(activity, it, onChanged) }
            }
            .setNeutralButton(R.string.om_sign_key_import) { _, _ -> pick(activity, onChanged) }
            .show()
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = chosen > 0
    }

    private fun confirmRemoval(activity: FragmentActivity, name: String, onChanged: () -> Unit) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.om_sign_key_remove)
            .setMessage(activity.getString(R.string.om_sign_key_remove_message, name))
            .setPositiveButton(R.string.om_sign_key_remove) { _, _ ->
                SigningKeys.remove(activity, name)
                onChanged()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pick(activity: FragmentActivity, onChanged: () -> Unit) {
        lateinit var launcher: androidx.activity.result.ActivityResultLauncher<Array<String>>
        launcher = activity.activityResultRegistry.register("om_signing_key", ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            launcher.unregister()
            if (uris.isEmpty()) return@register
            activity.lifecycleScope.launch {
                try {
                    val files = withContext(Dispatchers.IO) { uris.map { nameOf(activity, it) to read(activity, it) } }
                    importFiles(activity, files, onChanged)
                } catch (e: Exception) {
                    failed(activity, e)
                }
            }
        }
        launcher.launch(arrayOf("*/*"))
    }

    private fun nameOf(activity: FragmentActivity, uri: Uri): String =
        activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment.orEmpty()

    private fun read(activity: FragmentActivity, uri: Uri): ByteArray =
        activity.contentResolver.openInputStream(uri)?.use { input ->
            // A key takes up a few KB: another thing was chosen by mistake.
            val bytes = ByteArray(MAX_SIZE + 1)
            var size = 0
            while (size < bytes.size) {
                val count = input.read(bytes, size, bytes.size - size)
                if (count < 0) break
                size += count
            }
            if (size > MAX_SIZE) throw IOException(activity.getString(R.string.om_sign_key_not_one))
            bytes.copyOf(size)
        } ?: throw IOException(uri.toString())

    /** A keystore, or a `.pk8` with its certificate. */
    private fun importFiles(activity: FragmentActivity, files: List<Pair<String, ByteArray>>, onChanged: () -> Unit) {
        val key = files.firstOrNull { it.first.endsWith(".pk8", true) }
        if (key != null) {
            val certificate = files.firstOrNull { it !== key }
                ?: throw IOException(activity.getString(R.string.om_sign_key_choose_both))
            imported(
                activity,
                SigningKeys.save(activity, key.first, SigningKeys.readPrivateKey(key.second), SigningKeys.readCertificate(certificate.second)),
                onChanged
            )
        } else {
            askPasswords(activity, files.first().first, files.first().second, onChanged)
        }
    }

    /** A tap on a keystore, in the list. */
    fun importKeystore(activity: FragmentActivity, file: java.io.File) {
        try {
            if (file.length() > MAX_SIZE) throw IOException(activity.getString(R.string.om_sign_key_not_one))
            askPasswords(activity, file.name, file.readBytes()) {}
        } catch (e: IOException) {
            failed(activity, e)
        }
    }

    private fun askPasswords(activity: FragmentActivity, name: String, bytes: ByteArray, onChanged: () -> Unit) {
        val density = activity.resources.displayMetrics.density
        fun field(hint: Int) = TextInputLayout(activity).apply {
            setHint(activity.getString(hint).trimEnd(':', '：', ' '))
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            addView(TextInputEditText(context).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD })
            // Or the hint has the letters of the passwords.
            typeface = Typeface.DEFAULT
        }
        val storePassword = field(R.string.om_sign_keystore_pass)
        val keyPassword = field(R.string.om_sign_key_pass).apply { helperText = activity.getString(R.string.om_sign_key_pass_if_other) }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (22 * density).toInt()
            setPadding(padding, (8 * density).toInt(), padding, 0)
            addView(storePassword)
            addView(keyPassword)
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.om_sign_import_title)
            .setMessage(activity.getString(R.string.om_sign_key_import_message, name))
            .setView(content)
            .setPositiveButton(R.string.om_sign_import_ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            storePassword.error = null
            keyPassword.error = null
            val first = storePassword.editText!!.text.toString()
            val second = keyPassword.editText!!.text.toString().ifEmpty { first }
            activity.lifecycleScope.launch {
                val store = try {
                    withContext(Dispatchers.Default) { KeystoreFile.open(bytes, first) }
                } catch (e: IOException) {
                    Log.i(TAG, "Not opened: ${e.message}")
                    storePassword.error = activity.getString(R.string.om_sign_key_wrong_password)
                    return@launch
                }
                fun finish(alias: String) {
                    try {
                        val (privateKey, certificate) = store.key(alias, second)
                        // The name of the file is often the same: release.jks.
                        imported(activity, SigningKeys.save(activity, "${name.substringBeforeLast('.')} ($alias).jks", privateKey, certificate), onChanged)
                        dialog.dismiss()
                    } catch (e: IOException) {
                        Log.i(TAG, "No key: ${e.message}")
                        keyPassword.error = activity.getString(R.string.om_sign_key_wrong_password)
                    }
                }
                when (store.aliases.size) {
                    0 -> storePassword.error = activity.getString(R.string.om_sign_key_not_one)
                    1 -> finish(store.aliases.first())
                    else -> MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.om_sign_key_alias)
                        .setItems(store.aliases.toTypedArray()) { _, which -> finish(store.aliases[which]) }
                        .show()
                }
            }
        }
    }

    private fun imported(activity: FragmentActivity, key: SigningKeys.Imported, onChanged: () -> Unit) {
        if (BuildConfig.DEBUG) Log.d(TAG, "Imported ${key.name} ${key.privateKey.algorithm}")
        Toast.makeText(activity, activity.getString(R.string.om_sign_imported_toast, key.name), Toast.LENGTH_LONG).show()
        onChanged()
    }

    private fun failed(activity: FragmentActivity, e: Exception) {
        Log.w(TAG, "Import failed", e)
        Toast.makeText(activity, activity.getString(R.string.om_sign_import_failed, e.message ?: e.javaClass.simpleName), Toast.LENGTH_LONG).show()
    }

    private const val MAX_SIZE = 1024 * 1024
}
