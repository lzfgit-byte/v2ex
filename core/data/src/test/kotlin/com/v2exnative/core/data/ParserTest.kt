package com.v2exnative.core.data

import com.v2exnative.core.data.parse.BalanceParser
import com.v2exnative.core.data.parse.MemberParser
import com.v2exnative.core.data.parse.ReplyParser
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.data.parse.XnaParser
import com.v2exnative.core.data.parse.MyParser
import org.jsoup.Jsoup
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * 解析器测试：合成样本（随仓库提交）验证列表/回复/详情解析；
 * 若 tmp/ 下存在真实页面样本（gitignore，不提交），额外用真实结构验证。
 */
class ParserTest {

    @Test
    fun `parse topic items from home feed`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="cell item">
                  <table>
                    <tr>
                      <td width="48"><a href="/member/alice"><img class="avatar" src="https://cdn.example.com/a.png" alt="alice"/></a></td>
                      <td width="10"></td>
                      <td>
                        <span class="item_title"><a href="/t/1001#reply12" class="topic-link">Hello V2EX</a></span>
                        <span class="topic_info">
                          <div class="votes">3</div>
                          <a class="node" href="/go/tech">Tech</a>
                          <strong><a href="/member/alice">alice</a></strong>
                          <span title="2026-12-17 10:00:00 +08:00">1h ago</span>
                          <strong><a href="/member/bob">bob</a></strong>
                        </span>
                      </td>
                    </tr>
                  </table>
                </div>
              </div>
            </div>
            """.trimIndent()

        val topics = TopicParser.parseTopicItems(Jsoup.parse(html), "#Main .box .cell.item")

        assertEquals(1, topics.size)
        val topic = topics[0]
        assertEquals(1001L, topic.id)
        assertEquals("Hello V2EX", topic.title)
        assertEquals(12, topic.replyCount)
        assertEquals("tech", topic.node?.name)
        assertEquals("Tech", topic.node?.title)
        assertEquals("alice", topic.member?.username)
        assertEquals("https://cdn.example.com/a.png", topic.member?.avatar)
        assertEquals("1h ago", topic.lastTouched)
        assertEquals(3, topic.votes)
        assertEquals("bob", topic.lastReplyBy)
    }

    @Test
    fun `parse flat replies with mention reference and badges`() {
        val html =
            """
            <div id="Main">
              <div class="box reply-threads reply-threads-off">
                <div id="r_501" class="cell" data-reply-id="501">
                  <table><tr>
                    <td><img class="avatar" src="https://cdn.example.com/a.png" alt="alice"/></td>
                    <td>
                      <div class="flex-one-row">
                        <strong><a href="/member/alice" class="dark">alice</a></strong>
                        <div class="badges"></div>
                        <span class="ago" title="2026-12-17 10:00:00 +08:00">1h ago</span>
                      </div>
                      <div class="flex-one-row"><span class="no">1</span></div>
                      <div class="reply_content">@<a href="/member/bob">bob</a> take a look</div>
                    </td>
                  </tr></table>
                </div>
                <div id="r_502" class="cell" data-reply-id="502">
                  <table><tr>
                    <td><img class="avatar" src="https://cdn.example.com/b.png" alt="bob"/></td>
                    <td>
                      <div class="flex-one-row">
                        <strong><a href="/member/bob" class="dark">bob</a></strong>
                        <div class="badges"><div class="badge op">OP</div></div>
                        <span class="ago" title="2026-12-17 10:05:00 +08:00">30m ago</span>
                      </div>
                      <div class="flex-one-row"><span class="no">2</span></div>
                      <div class="reply_content">got it</div>
                    </td>
                  </tr></table>
                </div>
              </div>
            </div>
            """.trimIndent()

        val replies = ReplyParser.parseReplies(Jsoup.parse(html))

        assertEquals(2, replies.size)

        val first = replies[0]
        assertEquals(501L, first.id)
        assertEquals(1, first.no)
        assertEquals("alice", first.member.username)
        assertEquals("1h ago", first.created)
        assertEquals("got it", replies[1].text)
        assertTrue(replies[1].op)
        // @提及兜底：正文中 "@<a>/member/bob</a>" 应被解析为引用
        assertEquals("bob", first.references.firstOrNull()?.username)
    }

    @Test
    fun `parse topic detail page`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="header">
                  <div class="fr"><a href="/member/alice"><img class="avatar" src="https://cdn.example.com/a.png" alt="alice"/></a></div>
                  <div class="flex-one-row gap10">
                    <div><a href="/">V2EX</a> <span class="chevron">›</span> <a href="/go/tech">Tech</a></div>
                  </div>
                  <h1>Test Topic</h1>
                  <div id="topic_1_votes" class="votes">
                    <a class="vote"><li class="fa fa-chevron-up"></li> 8</a>
                    <a class="vote"><li class="fa fa-chevron-down"></li></a>
                  </div>
                  <small class="gray"><a href="/member/alice">alice</a> · <span title="2022-12-23 07:30:50 +08:00">Dec 23, 2022</span> · 23117 views</small>
                </div>
                <div class="topic_content"><p>Hello content</p></div>
                <div class="subtle">
                  <span class="fade">Supplement 1 · <span title="2022-12-24 07:30:50 +08:00">Dec 24, 2022</span></span>
                  <div class="topic_content">Edited</div>
                </div>
                <span class="gray">201 replies • 2023-02-13 10:10:14 +08:00</span>
                <input type="number" class="page_input" value="1" min="1" max="3"/>
              </div>
            </div>
            """.trimIndent()

        val document = Jsoup.parse(html)
        val topic = TopicParser.parseTopic(document)

        assertEquals("Test Topic", topic.title)
        assertEquals("alice", topic.member?.username)
        assertEquals("tech", topic.node?.name)
        assertEquals("Tech", topic.node?.title)
        assertEquals("Dec 23, 2022", topic.created)
        assertEquals(23117, topic.views)
        assertEquals(8, topic.votes)
        assertEquals(201, topic.replyCount)
        assertEquals(1, topic.supplements.size)
        assertEquals("Edited", topic.supplements[0].content)
        assertEquals("Dec 24, 2022", topic.supplements[0].created)
        assertEquals(3, TopicParser.parseLastPage(document))
    }

    @Test
    fun `reply count skips gray with digit-prefixed username`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="header">
                  <small class="gray"><a href="/member/123abc">123abc</a> · <span title="2026-12-24 17:12:24 +08:00">23 分钟前</span> · 31 次点击</small>
                </div>
                <span class="gray">22 回复 • 2026-12-24 17:30:00 +08:00</span>
              </div>
            </div>
            """.trimIndent()
        val topic = TopicParser.parseTopic(Jsoup.parse(html))
        assertEquals(22, topic.replyCount)
    }

    @Test
    fun `reply count zero when topic has no replies`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="header">
                  <small class="gray"><a href="/member/123abc">123abc</a> · <span title="2026-12-24 17:12:24 +08:00">23 分钟前</span> · 31 次点击</small>
                </div>
                <span class="gray">请尽量让自己的回复能够对别人有帮助</span>
              </div>
            </div>
            """.trimIndent()
        val topic = TopicParser.parseTopic(Jsoup.parse(html))
        assertEquals(0, topic.replyCount)
    }

    @Test
    fun `parse base64 text annotation`() {
        // "测试" 的 UTF-8 base64 编码
        val encoded = java.util.Base64.getEncoder().encodeToString("测试".toByteArray())
        val result = com.v2exnative.core.data.parse.ContentParser.parseBase64Text("看这个：$encoded")
        assertTrue(result != null)
        assertTrue(result!!.contains("(测试)"))
    }

    @Test
    fun `parse notifications`() {
        val html =
            """
            <div id="notifications">
              <div class="cell" id="n_9001">
                <table>
                  <tr>
                    <td><a href="/member/alice"><img src="https://cdn.example.com/a.png" alt="alice"/></a></td>
                    <td>
                      <a href="/member/alice">alice</a>在<a href="/t/1001#reply3">Test Topic</a> 里回复了你
                      <span class="node" onclick="ignoreTopic(1001, 555)"><a href="/go/tech">Tech</a></span>
                      <div class="payload"><p>Nice post</p></div>
                      <span class="snow">2 小时前</span>
                    </td>
                  </tr>
                </table>
              </div>
              <div class="cell" id="n_9002">
                <table>
                  <tr>
                    <td><a href="/member/bob"><img src="https://cdn.example.com/b.png" alt="bob"/></a></td>
                    <td>
                      <a href="/member/bob">bob</a>感谢了你在主题<a href="/t/1002#reply9">Thanks Topic</a> 里的回复
                      <span class="snow">3 小时前</span>
                    </td>
                  </tr>
                </table>
              </div>
              <div class="cell" id="n_9003">
                <table>
                  <tr>
                    <td><a href="/member/cara"><img src="https://cdn.example.com/c.png" alt="cara"/></a></td>
                    <td>
                      <span class="gray"><a href="/member/cara">cara</a> 在回复 <a href="/t/1003#reply30">Mention Topic</a> 时提到了你</span>
                      <div class="payload"><p>@you 看这个</p></div>
                      <span class="snow">1 小时前</span>
                    </td>
                  </tr>
                </table>
              </div>
              <div class="cell" id="n_9004">
                <table>
                  <tr>
                    <td><a href="/member/dan"><img src="https://cdn.example.com/d.png" alt="dan"/></a></td>
                    <td>
                      <span class="gray"><a href="/member/dan">dan</a> 收藏了你发布的主题 › <a href="/t/1004#reply0">Fav Topic</a></span>
                      <span class="snow">4 小时前</span>
                    </td>
                  </tr>
                </table>
              </div>
            </div>
            """.trimIndent()

        val notices = com.v2exnative.core.data.parse.NotificationParser.parseNotifications(Jsoup.parse(html))

        assertEquals(4, notices.size)
        val notice = notices[0]
        assertEquals(9001L, notice.id)
        assertEquals("alice", notice.member.username)
        assertEquals(1001L, notice.topicId)
        // 回复类通知带锚点：进帖定位到对应楼层
        assertEquals(3L, notice.replyId)
        assertEquals("Test Topic", notice.topicTitle)
        assertEquals("在", notice.prevActionText)
        assertEquals("里回复了你", notice.nextActionText)
        assertEquals("2 小时前", notice.created)
        assertEquals("555", notice.once)
        assertTrue(notice.contentHtml!!.contains("Nice post"))
        // 载荷纯文本（空白折叠）：进帖按文本匹配目标回复用
        assertEquals("Nice post", notice.payloadText)
        val thankNotice = notices[1]
        // 感谢类通知锚点指向被感谢的回复：同样进帖定位
        assertEquals(1002L, thankNotice.topicId)
        assertEquals(9L, thankNotice.replyId)
        // 提及类通知（现行站点文案「在回复 X 时提到了你」）锚点指向提及所在回复：进帖定位
        val mentionNotice = notices[2]
        assertEquals(1003L, mentionNotice.topicId)
        assertEquals(30L, mentionNotice.replyId)
        assertEquals("时提到了你", mentionNotice.nextActionText)
        // 收藏类通知锚点为 #reply0（主题本身）：不定位，进帖顶
        val favNotice = notices[3]
        assertEquals(1004L, favNotice.topicId)
        assertEquals(null, favNotice.replyId)
        // 收藏类无载荷：无纯文本
        assertEquals(null, favNotice.payloadText)
    }

    @Test
    fun `parse member replies`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="dock_area">
                  <table>
                    <tbody>
                      <tr>
                        <td>
                          <div class="gray">
                            <a href="/member/alice">alice</a> ·
                            <a href="/go/tech">Tech</a> ·
                            <a href="/t/1001#reply3">Test Topic</a>
                          </div>
                          <div class="fr">2 小时前</div>
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
                <div class="reply_area">
                  <div class="reply_content"><p>content here</p></div>
                </div>
              </div>
            </div>
            """.trimIndent()

        val replies = com.v2exnative.core.data.parse.MemberParser.parseMemberReplies(Jsoup.parse(html))

        assertEquals(1, replies.size)
        val reply = replies[0]
        assertEquals(1001L, reply.topicId)
        assertEquals("Test Topic", reply.topicTitle)
        assertEquals(3, reply.replyCount)
        assertEquals("tech", reply.node?.name)
        assertEquals("alice", reply.memberUsername)
        assertEquals("2 小时前", reply.created)
        assertTrue(reply.content.contains("content here"))
    }

    @Test
    fun `parse member replies with preceding sibling`() {
        // 真实页 dock_area 前有分页表格等兄弟节点：回复内容必须从后置兄弟取，不能误取前置
        val html =
            """
            <div id="Main">
              <div class="box">
                <div>
                  <table><tbody><tr><td><a title="下一页">❯</a></td></tr></tbody></table>
                </div>
                <div class="dock_area">
                  <table>
                    <tbody>
                      <tr>
                        <td>
                          <div class="gray">
                            <a href="/member/alice">alice</a> ·
                            <a href="/go/tech">Tech</a> ·
                            <a href="/t/1001#reply3">Test Topic</a>
                          </div>
                          <div class="fr">2 小时前</div>
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
                <div class="inner">
                  <div class="reply_content"><p>content here</p></div>
                </div>
              </div>
            </div>
            """.trimIndent()

        val replies = com.v2exnative.core.data.parse.MemberParser.parseMemberReplies(Jsoup.parse(html))

        assertEquals(1, replies.size)
        assertTrue(replies[0].content.contains("content here"))
    }

    @Test
    fun `parse rank entries`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="inner">
                  <table>
                    <tr>
                      <td><a href="/member/alice"><img src="https://cdn.example.com/a.png" alt="alice"/></a></td>
                      <td>
                        <div class="f12">motto text</div>
                        <div class="gray"><a href="https://example.com">example.com</a></div>
                        <div class="fade">12345</div>
                      </td>
                      <td>
                        <div class="balance_area">5 <img src="/static/img/gold"/> 3 <img src="/static/img/silver"/></div>
                      </td>
                    </tr>
                  </table>
                </div>
              </div>
            </div>
            """.trimIndent()

        val entries = com.v2exnative.core.data.parse.RankParser.parseRank(Jsoup.parse(html))

        assertEquals(1, entries.size)
        val entry = entries[0]
        assertEquals("alice", entry.username)
        assertEquals("https://cdn.example.com/a.png", entry.avatar)
        assertEquals("motto text", entry.motto)
        assertEquals("https://example.com", entry.website)
        assertEquals(12345, entry.id)
        assertEquals(5, entry.gold)
        assertEquals(3, entry.silver)
    }

    @Test
    fun `parse current balance from balance page ignores referral balance_area`() {
        // /balance 页 Referral 盒子内也有 balance_area（只含部分币）；主余额区带 bigger 类
        val html =
            """
            <div class="box">
              <div class="cell">
                <div class="balance_area" style="">2 <img src="/static/img/silver@2x.png" height="16" alt="S"/></div>
                <div class="inner">Referral Link</div>
              </div>
            </div>
            <div class="box">
              <td width="200">
                <span class="gray">当前账户余额</span>
                <div class="balance_area bigger" style="font-size: 24px;">2 <img src="/static/img/gold@2x.png" height="16" alt="G"/> 1 <img src="/static/img/silver@2x.png" height="16" alt="S"/> 28 <img src="/static/img/bronze@2x.png" height="16" alt="B"/></div>
              </td>
            </div>
            """.trimIndent()

        val balance = com.v2exnative.core.data.parse.MemberParser.parseCurrentBalance(Jsoup.parse(html))

        assertEquals(2, balance.gold)
        assertEquals(1, balance.silver)
        assertEquals(28, balance.bronze)
    }

    @Test
    fun `parse balance history table and max page`() {
        val html =
            """
            <table class="data">
              <tr><td class="h">时间</td><td class="h">类型</td><td class="h">数额</td><td class="h">余额</td><td class="h">描述</td></tr>
              <tr>
                <td class="d"><small class="gray">2026-12-19 11:44:23 +08:00</small></td>
                <td class="d">每日登录奖励</td>
                <td class="d" style="text-align: right;"><span class="positive"><strong>1.0</strong></span></td>
                <td class="d" style="text-align: right;">20128.98</td>
                <td class="d"><span class="gray">20261219 的每日登录奖励 1 铜币</span></td>
              </tr>
              <tr>
                <td class="d"><small class="gray">2026-12-17 16:47:54 +08:00</small></td>
                <td class="d">创建回复</td>
                <td class="d" style="text-align: right;"><span class="negative"><strong>-5.0</strong></span></td>
                <td class="d" style="text-align: right;">20121.98</td>
                <td class="d"><span class="gray">创建了长度为 24 个字符的回复</span></td>
              </tr>
            </table>
            <input type="number" class="page_input" value="1" min="1" max="112">
            """.trimIndent()

        val document = Jsoup.parse(html)
        val entries = com.v2exnative.core.data.parse.BalanceParser.parseHistory(document)

        assertEquals(2, entries.size)
        assertEquals("2026-12-19 11:44:23 +08:00", entries[0].time)
        assertEquals("每日登录奖励", entries[0].type)
        assertEquals("1.0", entries[0].amount)
        assertEquals("20128.98", entries[0].balanceAfter)
        assertEquals("-5.0", entries[1].amount)
        assertEquals(112, com.v2exnative.core.data.parse.BalanceParser.parseMaxPage(document))
    }

    @Test
    fun `parse notes list items`() {
        val html =
            """
            <div class="box">
              <div class="note_item">
                <div class="note_item_info">8 字符 &nbsp;·&nbsp; 2025 年 11 月 21 日</div>
                <div class="note_item_icon_note"></div>
                <div class="note_item_title"><a href="/notes/72698" class="black">--用户标签--内容</a></div>
              </div>
              <div class="note_item">
                <div class="note_item_info">10 字符 &nbsp;·&nbsp; 2025 年 11 月 13 日</div>
                <div class="note_item_title"><a href="/notes/68878" class="black">--config--内容</a></div>
              </div>
            </div>
            """.trimIndent()

        val notes = com.v2exnative.core.data.parse.NotesParser.parseNoteList(Jsoup.parse(html))

        assertEquals(2, notes.size)
        assertEquals(72698L, notes[0].id)
        assertEquals("--用户标签--内容", notes[0].title)
        assertTrue(notes[0].info.contains("8 字符"))
        assertEquals(68878L, notes[1].id)
    }

    @Test
    fun `parse notes list with native folder rows and back row`() {
        val html =
            """
            <div class="note_item"><div class="note_item_info"></div><div class="note_item_icon_folder"></div><div class="note_item_title"><a href="/notes/list/draft" class="black">草稿</a></div></div>
            <div class="note_item"><div class="note_item_icon_arrow"></div><div class="note_item_title"><a href="/notes">返回上一层</a></div></div>
            <div class="note_item"><div class="note_item_info">596 字符 &nbsp;·&nbsp; 3 分钟前</div><div class="note_item_icon_note"></div><div class="note_item_title"><a href="/notes/89757" class="black">--草稿--</a></div></div>
            """.trimIndent()

        val notes = com.v2exnative.core.data.parse.NotesParser.parseNoteList(Jsoup.parse(html))

        assertEquals(2, notes.size)
        assertEquals(true, notes[0].isFolder)
        assertEquals("draft", notes[0].folderName)
        assertEquals("草稿", notes[0].title)
        assertEquals(89757L, notes[1].id)
        assertEquals(false, notes[1].isFolder)
    }

    @Test
    fun `parse folder select options skips root`() {
        val html =
            """
            <select name="parent_id" id="select_folder" class="super normal button editor_syntax">
              <option value="0">/</option>
              <option value="3976" selected="selected">/draft</option>
              <option value="4102">/archive</option>
            </select>
            """.trimIndent()

        val options = com.v2exnative.core.data.parse.NotesParser.parseFolderOptions(Jsoup.parse(html))

        assertEquals(2, options.size)
        assertEquals(3976L, options[0].id)
        assertEquals("draft", options[0].name)
        assertEquals(4102L, options[1].id)
        assertEquals("archive", options[1].name)
    }

    @Test
    fun `parse tag note content with prefix and json`() {
        // 站点真实格式：正文 = "--用户标签--" + 单行 JSON（与 V2Next 脚本共用）
        val content = "--用户标签--{\"wweerrgtc\":[\"粉红\"],\"sodulty\":[\"蠢蛋\",\"笨蛋\"]}"
        val tags = com.v2exnative.core.data.parse.TagParser.parseNoteContent(content)

        assertEquals(listOf("粉红"), tags["wweerrgtc"])
        assertEquals(listOf("蠢蛋", "笨蛋"), tags["sodulty"])
    }

    @Test
    fun `tag parse tolerates missing prefix and malformed json`() {
        assertEquals(
            emptyMap<String, List<String>>(),
            com.v2exnative.core.data.parse.TagParser.parseNoteContent("--config--{}"),
        )
        assertEquals(
            emptyMap<String, List<String>>(),
            com.v2exnative.core.data.parse.TagParser.parseNoteContent("--用户标签--not json"),
        )
        // 仅前缀（空标签）：空表
        assertEquals(
            emptyMap<String, List<String>>(),
            com.v2exnative.core.data.parse.TagParser.parseNoteContent("--用户标签--"),
        )
    }

    @Test
    fun `serialize tags drops empty lists and round trips`() {
        val tags = mapOf("alice" to listOf("好人"), "bob" to emptyList<String>())
        val content = com.v2exnative.core.data.parse.TagParser.serializeTags(tags)

        assertTrue(content.startsWith("--用户标签--"))
        assertEquals(
            mapOf("alice" to listOf("好人")),
            com.v2exnative.core.data.parse.TagParser.parseNoteContent(content),
        )
    }

    @Test
    fun `parse home tabs note content with prefix and json`() {
        // 同步格式：正文 = "--首页板块--" + 板块 JSON 数组（含 TAB/NODE 类型）
        val content =
            "--首页板块--[{\"title\":\"技术\",\"key\":\"tech\",\"type\":\"TAB\"},{\"title\":\"创意\",\"key\":\"create\",\"type\":\"NODE\"}]"
        val tabs = com.v2exnative.core.data.parse.HomeTabsNoteFormat.parseNoteContent(content)

        assertEquals(2, tabs?.size)
        assertEquals("技术", tabs?.get(0)?.title)
        assertEquals("tech", tabs?.get(0)?.key)
        assertEquals(com.v2exnative.core.model.HomeTabType.TAB, tabs?.get(0)?.type)
        assertEquals(com.v2exnative.core.model.HomeTabType.NODE, tabs?.get(1)?.type)
    }

    @Test
    fun `home tabs parse tolerates missing prefix and malformed json`() {
        assertNull(com.v2exnative.core.data.parse.HomeTabsNoteFormat.parseNoteContent("--config--[]"))
        assertNull(com.v2exnative.core.data.parse.HomeTabsNoteFormat.parseNoteContent("--首页板块--not json"))
        // 空数组为合法配置（全删空）：空列表而非 null
        assertEquals(emptyList<com.v2exnative.core.model.HomeTabConfig>(), com.v2exnative.core.data.parse.HomeTabsNoteFormat.parseNoteContent("--首页板块--[]"))
        // key 空的对象丢弃
        assertEquals(
            emptyList<com.v2exnative.core.model.HomeTabConfig>(),
            com.v2exnative.core.data.parse.HomeTabsNoteFormat.parseNoteContent("--首页板块--[{\"title\":\"x\",\"key\":\"\",\"type\":\"TAB\"}]"),
        )
    }

    @Test
    fun `serialize home tabs round trips`() {
        val tabs =
            listOf(
                com.v2exnative.core.model.HomeTabConfig(
                    title = "技术",
                    key = "tech",
                    type = com.v2exnative.core.model.HomeTabType.TAB,
                ),
                com.v2exnative.core.model.HomeTabConfig(
                    title = "酷工作",
                    key = "jobs",
                    type = com.v2exnative.core.model.HomeTabType.NODE,
                ),
            )
        val content = com.v2exnative.core.data.parse.HomeTabsNoteFormat.serialize(tabs)

        assertTrue(content.startsWith("--首页板块--"))
        assertEquals(tabs, com.v2exnative.core.data.parse.HomeTabsNoteFormat.parseNoteContent(content))
    }

    @Test
    fun `markdown converter blocks and inline`() {
        val md =
            """
            # 标题
            普通段落第一行
            第二行
            - 列表一
            - 列表二
            > 引用
            **加粗** 与 *斜体* 与 `代码` 与 [链接](https://a.com/x)
            ```
            代码行
            ```
            """.trimIndent()
        val html = com.v2exnative.core.data.parse.MarkdownConverter.toHtml(md)

        assertTrue(html.contains("<h1>标题</h1>"))
        assertTrue(html.contains("<p>普通段落第一行<br/>第二行</p>"))
        assertTrue(html.contains("<ul><li>列表一</li><li>列表二</li></ul>"))
        assertTrue(html.contains("<blockquote>引用<br/>"))
        assertTrue(html.contains("<strong>加粗</strong>"))
        assertTrue(html.contains("<em>斜体</em>"))
        assertTrue(html.contains("<code>代码</code>"))
        assertTrue(html.contains("<a href=\"https://a.com/x\">链接</a>"))
        assertTrue(html.contains("<pre><code>代码行"))
    }

    @Test
    fun `preview pipeline renders native and markdown`() {
        // 原生格式：转义 + 换行；手打标签按文本展示
        val native = com.v2exnative.core.data.parse.ContentPreview.render("第一行\n<img>x>", "default")
        assertTrue(native.contains("第一行<br/>"))
        assertTrue(native.contains("&lt;img&gt;"))
        // markdown：图片语法统一转 img 标签（imgur 七位码补全扩展名）
        val md = com.v2exnative.core.data.parse.ContentPreview.render("看图 ![图](https://imgur.com/FGFnhaO)", "markdown")
        assertTrue(md.contains("<img"))
        assertTrue(md.contains("https://imgur.com/FGFnhaO.png"))
    }

    @Test
    fun `draft note format round trips with node info`() {
        val draft =
            com.v2exnative.core.model.Draft(
                id = 1766340000000L,
                title = "v2ex安卓原生客户端",
                nodeName = "create",
                nodeTitle = "分享创造",
                content = "第一行\n第二行带: 冒号与 / 斜杠\n\n空行后继续\n--正文-- 只是普通文本行",
                syntax = "markdown",
                savedAt = "2026-12-21 22:20",
            )
        val content = com.v2exnative.core.data.parse.DraftNoteFormat.serialize(draft)

        assertTrue(content.startsWith("--草稿--"))
        // 节点信息结构化保留
        assertTrue(content.contains("节点: create"))
        assertTrue(content.contains("节点名: 分享创造"))
        assertEquals(draft, com.v2exnative.core.data.parse.DraftNoteFormat.parse(content))
    }

    @Test
    fun `draft note parse rejects non draft and incomplete content`() {
        assertNull(com.v2exnative.core.data.parse.DraftNoteFormat.parse("--用户标签--{}"))
        assertNull(com.v2exnative.core.data.parse.DraftNoteFormat.parse("普通记事内容"))
        // 有标记缺草稿id：不完整
        assertNull(
            com.v2exnative.core.data.parse.DraftNoteFormat.parse("--草稿--\n标题: x\n--正文--\ny")
        )
    }

    /** 真实样本：tmp/imgtest 下的记事本列表页应能找到标签条目（存在时才运行） */
    @Test
    fun `find tag note in real notes list sample`() {
        val sample = File("../../tmp/imgtest/notes_auth.html")
        Assumptions.assumeTrue(sample.exists(), "没有真实记事本页样本，跳过")

        val notes =
            com.v2exnative.core.data.parse.NotesParser.parseNoteList(Jsoup.parse(sample.readText()))
        val tagNote =
            notes.firstOrNull {
                it.title.contains(com.v2exnative.core.data.parse.TagParser.NOTE_PREFIX)
            }

        assertTrue(tagNote != null)
        assertEquals(72698L, tagNote!!.id)
    }

    /** 真实样本：登录态帖子页（含管理栏 .header 干扰）作者解析（存在时才运行） */
    @Test
    fun `parse topic member on authenticated sample with admin header`() {
        val sample = File("../../tmp/imgtest/topic_auth.html")
        Assumptions.assumeTrue(sample.exists(), "没有真实登录态帖子页样本，跳过")

        val topic = TopicParser.parseTopic(Jsoup.parse(sample.readText()))

        assertEquals("asdhak", topic.member?.username)
        assertEquals("flamewar", topic.node?.name)
    }

    @Test
    fun `parse member page in english`() {
        // 无 Cookie 时站点返回英文版：V2EX member #N / joined on ...
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="cell">
                  <img src="https://cdn.example.com/a.png"/>
                  <span class="bigger">hello motto</span>
                  <span class="gray">V2EX member #553650, joined on 2021-08-17 23:16:52 +08:00<div class="sep5"></div>Today's activity rank <a href="/top/dau">21357</a></span>
                </div>
              </div>
            </div>
            """.trimIndent()

        val member = com.v2exnative.core.data.parse.MemberParser.parseMember(Jsoup.parse(html), "lives")

        assertEquals(553650, member.id)
        assertEquals("2021-08-17 23:16:52 +08:00", member.created)
        assertEquals(21357, member.activity)
        assertEquals("hello motto", member.motto)
    }

    @Test
    fun `topic filter splits by keywords and nodes`() {
        val topics = listOf(
            com.v2exnative.core.model.Topic(
                id = 1, title = "免费推广广告", node = com.v2exnative.core.model.NodeRef("dev", "Developer"),
            ),
            com.v2exnative.core.model.Topic(
                id = 2, title = "正常帖子", node = com.v2exnative.core.model.NodeRef("tech", "Tech"),
            ),
            com.v2exnative.core.model.Topic(
                id = 3, title = "另一个", node = com.v2exnative.core.model.NodeRef("dev", "Developer"),
            ),
        )

        val rules = com.v2exnative.core.data.BlockRules(
            keywords = listOf("广告"), nodeNames = listOf("dev"),
        )
        val (visible, blocked) = com.v2exnative.core.data.TopicFilter.split(topics, rules)

        assertEquals(listOf(2L), visible.map { it.id })
        assertEquals(listOf(1L, 3L), blocked.map { it.topic.id })
        assertTrue(blocked[0].reasons.any { it.contains("广告") })
        assertTrue(blocked[1].reasons.any { it.contains("Developer") })
    }

    /** 真实页面样本验证：tmp/ 下的样本不提交仓库，存在时才运行 */
    @Test
    fun `parse real topic sample when available`() {
        val sample = File("../../tmp/sample_topic.html")
        Assumptions.assumeTrue(sample.exists(), "tmp/ 下没有真实页面样本，跳过")

        val document = Jsoup.parse(sample.readText())
        val topic = TopicParser.parseTopic(document)

        assertTrue(topic.title.contains("AwesomeV2ex"))
        assertEquals("create", topic.node?.name)
        assertEquals("分享创造", topic.node?.title)
        assertEquals(23117, topic.views)
        assertEquals(201, topic.replyCount)
        assertEquals(3, topic.supplements.size)
        assertEquals(3, TopicParser.parseLastPage(document))

        val replies = ReplyParser.parseReplies(document)
        assertTrue(replies.isNotEmpty())
        assertEquals(1, replies.first().no)
        assertEquals("freestylerluffy", replies.first().member.username)
        assertTrue(replies.any { it.op })
        assertTrue(replies.any { it.references.isNotEmpty() })
    }

    /** 诊断：真实大样本中解析器漏掉的回复（报告写入 tmp/diag.txt） */
    @Test
    fun `diagnose reply coverage on big real sample`() {
        val sample = File("../../tmp/sample_topic_big.html")
        Assumptions.assumeTrue(sample.exists(), "tmp/ 下没有大样本，跳过")

        val document = Jsoup.parse(sample.readText())
        val real =
            document.select("#Main [id^=r_]").filter { e ->
                e.parents().none { it.hasClass("reply-quote") || it.tagName() == "template" }
            }
        val parsed = ReplyParser.parseReplies(document)
        val parsedIds = parsed.map { it.id }.toSet()
        val missing =
            real.filter { e ->
                (e.attr("id").removePrefix("r_").toLongOrNull() ?: -1L) !in parsedIds
            }

        val report = StringBuilder()
        report.appendLine("real=${real.size} parsed=${parsed.size} missing=${missing.size}")
        missing.take(8).forEach { e ->
            report.appendLine(
                "MISSING id=${e.attr("id")} classes=${e.className()} " +
                    "no=${e.selectFirst(".no")?.text()?.trim()} " +
                    "content=${e.selectFirst(".reply_content") != null}"
            )
            report.appendLine(e.outerHtml().take(300))
        }
        File("../../tmp/diag.txt").writeText(report.toString())
    }

    /** 诊断：parentId / 引用链分布（报告写入 tmp/diag_tree.txt） */
    @Test
    fun `diagnose reply parent chain`() {
        val sample = File("../../tmp/sample_topic.html")
        Assumptions.assumeTrue(sample.exists(), "tmp/ 下没有样本，跳过")

        val document = Jsoup.parse(sample.readText())
        val replies = ReplyParser.parseReplies(document)
        val report = StringBuilder()
        replies.take(16).forEach { r ->
            report.appendLine(
                "no=${r.no} id=${r.id} parent=${r.parentId} refs=${r.references.size} " +
                    "textLen=${r.text.length} contentLen=${r.content.length} parsedLen=${r.parsedContent?.length ?: -1}"
            )
        }
        File("../../tmp/diag_tree.txt").writeText(report.toString())
    }

    /** 诊断：最热首帖样本的完整 parentId/引用分布（报告写入 tmp/diag_hot.txt） */
    @Test
    fun `diagnose hot first topic sample`() {
        val sample = File("../../tmp/sample_hot1.html")
        Assumptions.assumeTrue(sample.exists(), "tmp/ 下没有热帖样本，跳过")

        val document = Jsoup.parse(sample.readText())
        val replies = ReplyParser.parseReplies(document)
        val sorted = replies.sortedBy { it.no }
        val report = StringBuilder()
        report.appendLine("parsed=${sorted.size}")
        sorted.forEach { r ->
            report.appendLine(
                "no=${r.no} id=${r.id} parent=${r.parentId} " +
                    "refs=${r.references.joinToString { q -> "${q.username}#${q.no ?: q.id}" }} " +
                    "textLen=${r.text.length}"
            )
        }
        File("../../tmp/diag_hot.txt").writeText(report.toString())
    }

    @Test
    fun `parse xna entries`() {
        val html =
            """
            <div class="cell xna-entry">
              <div class="xna-entry-avatar-container">
                <a href="/member/alice"><img data-src="https://cdn.example.com/a.png" alt="alice"/></a>
              </div>
              <div class="xna-entry-title"><a href="/t/123">Hello XNA</a></div>
              <a class="node" href="/go/tech">Tech</a>
              <span class="xna-entry-date">2 小时前</span>
            </div>
            """.trimIndent()

        val xnas = XnaParser.parseItems(Jsoup.parse(html))

        assertEquals(1, xnas.size)
        val xna = xnas[0]
        assertEquals("/t/123", xna.id)
        assertEquals("Hello XNA", xna.title)
        assertEquals("alice", xna.member?.username)
        assertEquals("https://cdn.example.com/a.png", xna.member?.avatar)
        assertEquals("tech", xna.node?.name)
        assertEquals("Tech", xna.node?.title)
        assertEquals("2 小时前", xna.lastTouched)
    }

    @Test
    fun `parse my node names from my nodes page`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div id="my-nodes">
                  <a href="/go/tech">Tech</a>
                  <a href="/go/create">Create</a>
                  <a href="/member/alice">alice</a>
                </div>
              </div>
            </div>
            """.trimIndent()

        val names = MyParser.parseMyNodeNames(Jsoup.parse(html))

        assertEquals(listOf("tech", "create"), names)
    }

    @Test
    fun `parse following members from rightbar box`() {
        val html =
            """
            <div id="Rightbar">
              <div class="box">
                <div class="cell">我关注的人</div>
                <div class="cell">
                  <a href="/member/alice"><img src="https://cdn.example.com/a.png" alt="alice"/></a>
                  <a href="/member/bob"><img src="https://cdn.example.com/b.png" alt="bob"/></a>
                </div>
              </div>
              <div class="box">
                <div class="cell">其他内容</div>
              </div>
            </div>
            """.trimIndent()

        val members = MyParser.parseFollowingMembers(Jsoup.parse(html))

        assertEquals(2, members.size)
        assertEquals("alice", members[0].username)
        assertEquals("https://cdn.example.com/a.png", members[0].avatar)
        assertEquals("bob", members[1].username)
    }

    @Test
    fun `parse recent topics from my recent topics box`() {
        val html =
            """
            <div class="box">
              <div id="my-recent-topics">
                <div class="cell"><span class="fade">最近浏览的主题</span></div>
                <div class="cell">
                  <a href="/member/alice"><img src="https://cdn.example.com/a.png" alt="alice"/></a>
                  <a href="/t/123">第一个主题</a>
                </div>
                <div class="cell">
                  <a href="/member/bob"><img src="https://cdn.example.com/b.png" alt="bob"/></a>
                  <a href="/t/456#reply2">第二个主题</a>
                </div>
              </div>
            </div>
            """.trimIndent()

        val topics = MyParser.parseRecentTopics(Jsoup.parse(html))

        assertEquals(2, topics.size)
        assertEquals(123L, topics[0].id)
        assertEquals("第一个主题", topics[0].title)
        assertEquals("alice", topics[0].username)
        assertEquals(456L, topics[1].id)
        assertEquals("第二个主题", topics[1].title)
    }

    @Test
    fun `parse nav node groups from curated nodes box`() {
        val html =
            """
            <div id="Main">
              <div class="box">
                <div class="cell">
                  <div class="fr"><a href="/planes">浏览全部节点</a></div>
                  <span class="fade"><strong>V2EX</strong> / Curated Nodes</span>
                </div>
                <div class="cell">
                  <table><tr>
                    <td width="80"><span class="fade">分享与探索</span></td>
                    <td><a href="/go/qna">问与答</a> <a href="/go/share">分享发现</a></td>
                  </tr></table>
                </div>
                <div class="cell">
                  <table><tr>
                    <td width="80"><span class="fade">创意</span></td>
                    <td><a href="/go/create">分享创造</a></td>
                  </tr></table>
                </div>
              </div>
              <div class="box"><div class="cell">其他盒子</div></div>
            </div>
            """.trimIndent()

        val groups = MyParser.parseNavNodeGroups(Jsoup.parse(html))

        assertEquals(2, groups.size)
        assertEquals("分享与探索", groups[0].title)
        assertEquals(listOf("qna", "share"), groups[0].nodeNames)
        assertEquals("创意", groups[1].title)
        assertEquals(listOf("create"), groups[1].nodeNames)
    }

    /** 诊断：真实首页样本的节点导航分组解析（tmp/home_check.html 存在时运行） */
    @Test
    fun `diagnose nav node groups on real home sample`() {
        val sample = File("../../tmp/home_check.html")
        Assumptions.assumeTrue(sample.exists(), "tmp/ 下没有首页样本，跳过")

        val document = Jsoup.parse(sample.readText())
        val mainBoxes = document.select("#Main .box")
        val allBoxes = document.select("div.box")
        val report = StringBuilder()
        report.appendLine("mainBoxes=${mainBoxes.size} allBoxes=${allBoxes.size}")
        report.appendLine(
            "planesInMain=${mainBoxes.any { it.selectFirst(".fr a[href=\"/planes\"]") != null }}"
        )
        report.appendLine(
            "planesInAll=${allBoxes.any { it.selectFirst(".fr a[href=\"/planes\"]") != null }}"
        )
        val groups = MyParser.parseNavNodeGroups(document)
        report.appendLine("groups=${groups.size}")
        groups.forEach { report.appendLine("group=${it.title} nodes=${it.nodeNames.size}") }
        File("../../tmp/diag_nav.txt").writeText(report.toString())
    }

    @Test
    fun `parse activity bar progress and tier color`() {
        val html =
            """
            <div id="Wrapper">
              <div id="Rightbar">
                <div class="cell" id="member-activity">
                  <div class="member-activity-bar">
                    <div class="member-activity-almost" style="width: 78%;"></div>
                  </div>
                </div>
              </div>
            </div>
            """.trimIndent()

        val bar = MemberParser.parseActivityBar(Jsoup.parse(html))

        assertEquals(78, bar?.percent)
        assertEquals("#FFA800", bar?.colorHex)
    }

    @Test
    fun `extract activity tier colors from stylesheet text`() {
        val css =
            ".member-activity-bar{width:250px;background-color:#f0f0f0;height:3px}" +
                ".member-activity-half{height:3px;background-color:#7ec222}" +
                ".member-activity-done{height:3px;background-color:#333}"
        val colors = MemberParser.extractActivityTierColors(css)
        assertEquals("#7ec222", colors["half"])
        assertEquals("#333333", colors["done"])
        assertNull(colors["start"])
    }

    @Test
    fun `parse daily reward from balance history amount column`() {
        val html =
            """
            <table class="data">
              <tr>
                <td class="h">时间</td><td class="h">类型</td><td class="h">数额</td>
                <td class="h">余额</td><td class="h">描述</td>
              </tr>
              <tr>
                <td class="d"><small class="gray">2026-12-22 18:19:19 +08:00</small></td>
                <td class="d">创建回复</td>
                <td class="d" style="text-align: right;"><span class="negative"><strong>-8.0</strong></span></td>
                <td class="d" style="text-align: right;">19986.98</td>
                <td class="d"><span class="gray">创建了长度为 46 个字符的回复 › <a href="/t/1266429">nttest1nativeclie</a></span></td>
              </tr>
              <tr>
                <td class="d"><small class="gray">2026-12-22 17:26:15 +08:00</small></td>
                <td class="d">每日活跃度奖励</td>
                <td class="d" style="text-align: right;"><span class="positive"><strong>43.0</strong></span></td>
                <td class="d" style="text-align: right;">19994.98</td>
                <td class="d"><span class="gray">20261222 的每日活跃度奖励 43 铜币</span></td>
              </tr>
            </table>
            """.trimIndent()

        assertEquals(43, BalanceParser.parseDailyReward(Jsoup.parse(html)))
    }
}
