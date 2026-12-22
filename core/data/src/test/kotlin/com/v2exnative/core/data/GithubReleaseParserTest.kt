package com.v2exnative.core.data

import com.v2exnative.core.data.parse.GithubReleaseParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** GitHub Releases 页解析测试：更新日志正文与 APK 直链（含无资产兜底直链） */
class GithubReleaseParserTest {

    @Test
    fun `parse release page notes and asset link`() {
        val html =
            """
            <div class="markdown-body"><ul><li>要点一</li><li>versionCode 41 / versionName 0.1.40</li></ul></div>
            <a href="/lzfgit-byte/v2ex/releases/download/v0.1.40/v2ex-native-v0.1.40-release.apk">v2ex-native-v0.1.40-release.apk</a>
            """.trimIndent()

        val info =
            GithubReleaseParser.parseReleasePage(html, "https://github.com/lzfgit-byte/v2ex/releases/tag/v0.1.40")

        assertNotNull(info)
        assertEquals("v0.1.40", info!!.version)
        assertTrue(info.notesHtml.contains("要点一"))
        assertEquals(
            "https://github.com/lzfgit-byte/v2ex/releases/download/v0.1.40/v2ex-native-v0.1.40-release.apk",
            info.apkUrl,
        )
        assertEquals("https://github.com/lzfgit-byte/v2ex/releases/tag/v0.1.40", info.pageUrl)
    }

    @Test
    fun `fallback apk link when release has no asset`() {
        val html = """<div class="markdown-body"><p>更新日志</p></div>"""

        val info =
            GithubReleaseParser.parseReleasePage(html, "https://github.com/lzfgit-byte/v2ex/releases/tag/v0.1.33")

        assertNotNull(info)
        assertEquals(
            "https://github.com/lzfgit-byte/v2ex/releases/download/v0.1.33/v2ex-native-v0.1.33-release.apk",
            info!!.apkUrl,
        )
    }
}