/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import java.util.concurrent.atomic.AtomicLong

/** Something being sent or received, for the screen and the notification. */
internal class Transfer(val device: Device, val isSending: Boolean, val fileCount: Int, val totalSize: Long) {
    enum class State { WAITING, RUNNING, DONE, REFUSED, CANCELLED, FAILED }

    val id: Long = ids.incrementAndGet()
    val moved = AtomicLong()
    @Volatile
    var state = State.WAITING
    @Volatile
    var filesDone = 0
    /** The files that could not be sent or received, and why the last one. */
    @Volatile
    var filesFailed = 0
    @Volatile
    var error: String? = null
    @Volatile
    var currentName: String? = null

    val isOver: Boolean get() = state != State.WAITING && state != State.RUNNING

    companion object {
        private val ids = AtomicLong()
    }
}
