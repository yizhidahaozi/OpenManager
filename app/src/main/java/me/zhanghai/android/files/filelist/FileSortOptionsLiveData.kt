/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import java8.nio.file.Path
import me.zhanghai.android.files.filelist.FileSortOptions.By
import me.zhanghai.android.files.filelist.FileSortOptions.Order
import me.zhanghai.android.files.settings.PathSettings
import me.zhanghai.android.files.settings.SettingLiveData
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * The order of one panel's list: its folder's own order if it has one, else [globalLiveData],
 * which is per panel (#18).
 */
class FileSortOptionsLiveData(
    pathLiveData: LiveData<Path>,
    private val globalLiveData: SettingLiveData<FileSortOptions> = Settings.FILE_LIST_SORT_OPTIONS
) : MediatorLiveData<FileSortOptions>() {
    private lateinit var pathSortOptionsLiveData: SettingLiveData<FileSortOptions?>
    private lateinit var path: Path

    private fun loadValue() {
        if (!this::pathSortOptionsLiveData.isInitialized) {
            // Not yet initialized.
            return
        }
        val value = pathSortOptionsLiveData.value ?: SubfolderSort.find(path)?.second ?: globalLiveData.valueCompat
        if (this.value != value) {
            this.value = value
        }
    }

    fun putBy(by: By) {
        putValue(valueCompat.copy(by = by))
    }

    fun putOrder(order: Order) {
        putValue(valueCompat.copy(order = order))
    }

    fun putIsDirectoriesFirst(isDirectoriesFirst: Boolean) {
        putValue(valueCompat.copy(isDirectoriesFirst = isDirectoriesFirst))
    }

    private fun putValue(value: FileSortOptions) {
        if (pathSortOptionsLiveData.value != null) {
            pathSortOptionsLiveData.putValue(value)
        } else {
            val rule = SubfolderSort.find(path)
            if (rule != null) SubfolderSort.put(rule.first, value) else globalLiveData.putValue(value)
        }
    }

    /** What the order of this folder is for. */
    val scope: SortScope
        get() = when {
            pathSortOptionsLiveData.value != null -> SortScope.FOLDER
            SubfolderSort.find(path) != null -> SortScope.SUBFOLDERS
            else -> SortScope.ALL
        }

    /** What [path] had of its own is not in the way of the new order any more. */
    fun put(value: FileSortOptions, scope: SortScope) {
        when (scope) {
            SortScope.FOLDER -> {
                pathSortOptionsLiveData.putValue(value)
                SubfolderSort.remove(path)
            }
            SortScope.SUBFOLDERS -> {
                SubfolderSort.put(path, value)
                pathSortOptionsLiveData.putValue(null)
            }
            SortScope.ALL -> {
                globalLiveData.putValue(value)
                SubfolderSort.removeAbove(path)
                pathSortOptionsLiveData.putValue(null)
            }
        }
    }

    init {
        addSource(globalLiveData) { loadValue() }
        addSource(SubfolderSort.rules) { loadValue() }
        addSource(pathLiveData) { path: Path ->
            if (this::pathSortOptionsLiveData.isInitialized) {
                removeSource(pathSortOptionsLiveData)
            }
            this.path = path
            pathSortOptionsLiveData = PathSettings.getFileListSortOptions(path)
            addSource(pathSortOptionsLiveData) { loadValue() }
        }
    }
}
