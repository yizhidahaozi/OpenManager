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
     * China-friendly accelerators tried in order when the direct GitHub download fails
     * (attempt 0 = direct URL, attempt N = mirror N-1). Each prefix is prepended to the
     * full browser_download_url, following the gh-proxy URL scheme.
     */
    val DOWNLOAD_MIRROR_PREFIXES = listOf(
        "https://ghfast.top/",
        "https://gh-proxy.com/",
        "https://gh.llkk.cc/"
    )
}
