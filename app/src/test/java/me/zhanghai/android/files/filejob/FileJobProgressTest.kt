/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filejob

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileJobProgressTest {
    private fun permille(done: Long, size: Long) = FileJobProgress.FileProgress.of("a", done, size).permille

    @Test
    fun `how far a file is`() {
        assertEquals(0, permille(0, 10))
        assertEquals(500, permille(5, 10))
        assertEquals(1000, permille(10, 10))
        // It grew while it was copied, or it is empty.
        assertEquals(1000, permille(30, 10))
        assertEquals(1000, permille(0, 0))
        assertEquals(500, permille(Long.MAX_VALUE / 2, Long.MAX_VALUE))
    }

    @Test
    fun `a job ends with the last thing it said`() {
        FileJobProgress.update(-7, "Moving “a” to “b”", null, 0, 0, true, false)
        assertNull(FileJobProgress.running.value.getValue(-7).file)
        FileJobProgress.finish(-7, false)
        assertEquals("Moving “a” to “b”", FileJobProgress.finished.value!!.title)
        assertNull(FileJobProgress.running.value[-7])
    }
}
