package com.v2exnative.core.data.parse

import com.v2exnative.core.model.ReleaseInfo
import org.jsoup.Jsoup

/**
 * GitHub Releases 页解析：更新日志正文（markdown-body 块）与 APK 直链。
 * release 页无资产链接时按版本约定直链兜底（v2ex-native-v{tag}-release.apk）。
 */
object GithubReleaseParser {

    fun parseReleasePage(html: String, pageUrl: String): ReleaseInfo? {
        val document = Jsoup.parse(html)
        val notes = document.selectFirst(".markdown-body")?.html().orEmpty()
        val tag = Regex("/releases/tag/([^/?#]+)").find(pageUrl)?.groupValues?.get(1).orEmpty()
        if (tag.isEmpty()) return null
        val apkHref =
            document.select("a[href*=\"/releases/download/\"]")
                .map { it.attr("href") }
                .firstOrNull { it.endsWith(".apk") }
        val apkUrl =
            apkHref?.let { "https://github.com$it" }
                // 包文件名约定 v2ex-native-v{版本}-release.apk（版本号不带 v 前缀）
                ?: "https://github.com/lzfgit-byte/v2ex/releases/download/$tag/v2ex-native-v${tag.removePrefix("v")}-release.apk"
        return ReleaseInfo(version = tag, notesHtml = notes, apkUrl = apkUrl, pageUrl = pageUrl)
    }
}