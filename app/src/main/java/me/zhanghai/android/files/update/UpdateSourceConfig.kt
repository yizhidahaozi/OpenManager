/*
 * Copyright (c) 2026 OpenManager (fork: yizhidahaozi)
 * All Rights Reserved.
 */

package me.zhanghai.android.files.update

/**
 * Fork-specific update source configuration.
 *
 * This file belongs to the yizhidahaozi/OpenManager fork and does not exist upstream.
 * Upstream's UpdateChecker.kt hardcodes uamo11/OpenManager; if a fork sync ever replaces
 * UpdateChecker.kt, the guard workflow (.github/workflows/protect-update-source.yml)
 * fails the build until the references below are restored.
 */
object UpdateSourceConfig {

    /** All update checks and APK downloads point at this fork's releases. */
    const val GITHUB_REPO = "yizhidahaozi/OpenManager"

    /**
     * Update channel override:
     *   null  = automatic (debug APK -> debug channel, release APK -> release channel)
     *   true  = always show/download the debug APK
     *   false = always show/download the release APK
     *
     * Default null: ordinary users on the release APK stay on the stable channel.
     */
    val FORCE_UPDATE_CHANNEL: Boolean? = null

    /**
     * China-friendly accelerators for APK downloads. Each prefix is prepended to the full
     * browser_download_url (gh-proxy URL scheme). Ordered by observed availability/speed in
     * mainland China; the last two are kept as fallback in case they recover.
     *
     * With [PREFER_MIRROR_FIRST] = true, mirrors are tried before direct GitHub; direct GitHub
     * is always kept as the final fallback.
     */
    val DOWNLOAD_MIRROR_PREFIXES = listOf(
        "https://gh-proxy.com/",
        "https://ghproxy.net/",
        "https://gh-proxy.org/",
        "https://ghfast.top/",
        "https://gh.llkk.cc/"
    )

    /** Try China mirrors first instead of direct GitHub (recommended for mainland China). */
    const val PREFER_MIRROR_FIRST = true

    /**
     * While downloading, if the smoothed speed stays below this threshold for
     * [DOWNLOAD_SLOW_WINDOW_MS] after a [DOWNLOAD_SLOW_GRACE_MS] warm-up, abort the current
     * candidate and switch to the next one (resuming from the already downloaded bytes).
     * Set to 0L to disable slow-link switching.
     */
    const val DOWNLOAD_MIN_SPEED_BYTES_PER_SEC = 80L * 1024L
    const val DOWNLOAD_SLOW_GRACE_MS = 8_000L
    const val DOWNLOAD_SLOW_WINDOW_MS = 8_000L
}
