package com.v2exnative.core.data.parse

import kotlin.test.Test
import kotlin.test.assertEquals

/** Releases Atom 解析与多版本日志合并 */
class GithubReleaseParserTest {

    private val atom =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <link rel="alternate" type="text/html" href="https://github.com/lzfgit-byte/v2ex/releases/tag/v0.1.66"/>
            <id>tag:github.com,2008:repos/v2ex:release:66</id>
            <title>v0.1.66</title>
          </entry>
          <entry>
            <link rel="alternate" type="text/html" href="https://github.com/lzfgit-byte/v2ex/releases/tag/v0.1.65"/>
          </entry>
          <entry>
            <link rel="alternate" type="text/html" href="https://github.com/lzfgit-byte/v2ex/releases/tag/v0.1.61"/>
          </entry>
        </feed>
        """

    @Test
    fun parsesTagsInFeedOrder() {
        assertEquals(
            listOf("v0.1.66", "v0.1.65", "v0.1.61"),
            GithubReleaseParser.parseReleaseTags(atom),
        )
    }

    @Test
    fun combineNotesKeepsOrderWithHeadings() {
        val combined =
            GithubReleaseParser.combineNotes(
                listOf("v0.1.64" to "<p>a</p>", "v0.1.65" to "<p>b</p>")
            )
        assertEquals("<h3>v0.1.64</h3><p>a</p><h3>v0.1.65</h3><p>b</p>", combined)
    }
}