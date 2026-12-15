package com.nosih.engine.about

import java.net.URLEncoder

/** Public NOSIH links (repository, issues, releases, update API). */
object MikaLinks {
    const val REPO = "https://github.com/rmn2178/nosih"
    const val REPO_LABEL = "github.com/rmn2178/nosih"
    const val README = "$REPO#readme"
    const val RELEASES = "$REPO/releases"
    const val NEW_ISSUE = "$REPO/issues/new"
    /** GitHub latest release API used for update checks. */
    const val LATEST_RELEASE_API = "https://api.github.com/repos/rmn2178/nosih/releases/latest"

    /** Device and app version info prefilled in GitHub issue reports. */
    data class Device(
        val manufacturer: String,
        val model: String,
        val androidRelease: String,
        val sdk: Int,
        val versionName: String,
        val build: String,
    )

    const val BUG_TEMPLATE = "bug_report.yml"

    fun issueFields(d: Device): Map<String, String> {
        val model = if (d.model.startsWith(d.manufacturer, ignoreCase = true)) d.model else "${d.manufacturer} ${d.model}"
        return linkedMapOf(
            "nosih-version" to "${d.versionName} (${d.build})",
            "model" to model.trim(),
            "system" to "${d.androidRelease} (SDK ${d.sdk})",
        )
    }

    fun issueUrl(d: Device): String =
        "$NEW_ISSUE?template=$BUG_TEMPLATE&" + issueFields(d).entries.joinToString("&") { (k, v) -> "$k=${encode(v)}" }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
