/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import me.zhanghai.android.files.filelist.FileSortOptions.By
import me.zhanghai.android.files.filelist.FileSortOptions.Order
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubfolderSortTest {
    private val bySize = FileSortOptions(By.SIZE, Order.DESCENDING, false)
    private val byDate = FileSortOptions(By.LAST_MODIFIED, Order.ASCENDING, true)

    @Test
    fun `an order is read as it was written`() {
        for (by in By.values()) for (order in Order.values()) for (isFirst in listOf(true, false)) {
            val options = FileSortOptions(by, order, isFirst)
            assertEquals(options, SubfolderSort.decode(SubfolderSort.encode(options)))
        }
        for (text in listOf(null, "", "SIZE", "SIZE,UP,true", "COLOR,ASCENDING,true", "SIZE,ASCENDING,true,1")) {
            assertNull(SubfolderSort.decode(text))
        }
    }

    @Test
    fun `the nearest folder wins and the others are not touched`() {
        val rules = mapOf("file:///a" to bySize, "file:///a/b" to byDate)
        fun find(vararg folders: String) = SubfolderSort.find(rules, folders.asSequence())
        assertEquals("file:///a" to bySize, find("file:///a", "file:///"))
        assertEquals("file:///a/b" to byDate, find("file:///a/b/c", "file:///a/b", "file:///a", "file:///"))
        assertEquals("file:///a" to bySize, find("file:///a/bc", "file:///a", "file:///"))
        assertNull(find("file:///ab", "file:///"))
        assertNull(find("smb://server/a", "smb://server/"))
    }
}
