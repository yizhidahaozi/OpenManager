/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import java8.nio.file.Path
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.filelist.FileSortOptions.By
import me.zhanghai.android.files.filelist.FileSortOptions.Order

/** Where the order that is chosen in a folder is for. */
enum class SortScope { FOLDER, SUBFOLDERS, ALL }

/**
 * The orders that are for a folder and all that is inside of it (#66). The nearest one wins, and
 * the one of a single folder goes before all of them.
 */
object SubfolderSort {
    private const val PREFS = "om_subfolder_sort"

    private val preferences by lazy { application.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val _rules: MutableLiveData<Map<String, FileSortOptions>> by lazy {
        MutableLiveData(read()).also { preferences.registerOnSharedPreferenceChangeListener(listener) }
    }

    // The preferences only keep a weak reference to it.
    private val listener: SharedPreferences.OnSharedPreferenceChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _rules.value = read() }

    /** By the URI of the folder: two servers can have the same path. */
    val rules: LiveData<Map<String, FileSortOptions>>
        get() = _rules

    private fun read(): Map<String, FileSortOptions> =
        preferences.all.mapNotNull { (folder, text) -> decode(text as? String)?.let { folder to it } }.toMap()

    /** The folder whose order [path] has, and that order. */
    fun find(path: Path): Pair<String, FileSortOptions>? {
        val rules = _rules.value.orEmpty()
        return if (rules.isEmpty()) null else find(rules, folders(path))
    }

    fun put(folder: String, options: FileSortOptions) = preferences.edit().putString(folder, encode(options)).apply()

    fun put(path: Path, options: FileSortOptions) = put(key(path), options)

    fun remove(path: Path) {
        if (key(path) in _rules.value.orEmpty()) preferences.edit().remove(key(path)).apply()
    }

    /** [path] has the order of all the folders again. */
    fun removeAbove(path: Path) {
        val found = folders(path).filter { it in _rules.value.orEmpty() }.toList()
        if (found.isNotEmpty()) preferences.edit().apply { found.forEach { remove(it) } }.apply()
    }

    private fun key(path: Path): String = path.toUri().toString()

    private fun folders(path: Path): Sequence<String> = generateSequence(path) { it.parent }.map { key(it) }

    /** @param folders from the one that is open to the top. */
    internal fun find(rules: Map<String, FileSortOptions>, folders: Sequence<String>): Pair<String, FileSortOptions>? =
        folders.firstNotNullOfOrNull { folder -> rules[folder]?.let { folder to it } }

    internal fun encode(options: FileSortOptions): String =
        "${options.by.name},${options.order.name},${options.isDirectoriesFirst}"

    internal fun decode(text: String?): FileSortOptions? {
        val parts = text?.split(',')?.takeIf { it.size == 3 } ?: return null
        val by = By.values().firstOrNull { it.name == parts[0] } ?: return null
        val order = Order.values().firstOrNull { it.name == parts[1] } ?: return null
        return FileSortOptions(by, order, parts[2].toBoolean())
    }
}
