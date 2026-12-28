package com.v2exnative.core.data.repo

import com.v2exnative.core.data.CheckinStore
import com.v2exnative.core.data.net.V2exBizError
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.net.AccountStore
import com.v2exnative.core.data.net.originOf
import com.v2exnative.core.data.parse.BalanceParser
import com.v2exnative.core.data.parse.MemberParser
import kotlinx.coroutines.flow.StateFlow
import org.jsoup.nodes.Document

/**
 * 登录/账号（含多账号管理）：对应 V2Fun 的 authRouter + memberRouter.checkin。
 *
 * V2EX 登录是表单 + Cookie 会话。注意：GET /signin 会 302 到边缘节点
 * （如 edge.v2ex.com），表单字段名 hash、once 与验证码都绑定在该边缘会话上；
 * 因此提交必须发往文档所在主机（baseUri 的 origin），验证码也必须从同一会话拉取，
 * 否则服务器一律判为验证码错误（或 CSRF 过期）。
 *
 * 多账号：登录态完全依赖 cookie，每个账号的 cookie 快照与会话主机存 [AccountStore]；
 * 登录成功/会话恢复时记入并标为当前账号，切换账号即整体换回目标快照并重新探测。
 */
class AuthRepository(
    private val client: V2exClient,
    private val checkinStore: CheckinStore,
    private val accountStore: AccountStore,
) {

    /** 已保存账号列表（按最近活跃降序）与当前账号用户名 */
    val accounts: StateFlow<List<AccountStore.Account>> = accountStore.accounts
    val activeUsername: StateFlow<String?> = accountStore.activeUsername

    data class SigninInfo(
        val isLimit: Boolean,
        val captchaUrl: String?,
        val once: String?,
        val usernameHash: String?,
        val passwordHash: String?,
        val codeHash: String?,
        /** 登录页文档所在主机 origin（302 后的边缘节点） */
        val formOrigin: String,
    )

    data class SigninOutcome(val need2fa: Boolean, val once: String?, val formOrigin: String)

    suspend fun signinInfo(): SigninInfo {
        val document = client.getDocument("/signin")
        val formInputs = document.select("form input")
        val textInputs = formInputs.filter { it.attr("type") == "text" }
        val passwordInput = formInputs.firstOrNull { it.attr("type") == "password" }
        val onceInput =
            formInputs.firstOrNull { it.attr("type") == "hidden" && it.attr("name") == "once" }

        // abs:src 以文档 baseUri（边缘主机）解析，保证验证码与表单同会话
        val captcha = document.selectFirst("#captcha-image")?.attr("abs:src")

        return SigninInfo(
            isLimit = captcha.isNullOrEmpty(),
            captchaUrl =
                captcha?.ifEmpty { null }?.let { "$it?now=${System.currentTimeMillis()}" },
            once = onceInput?.attr("value")?.ifEmpty { null },
            usernameHash = textInputs.getOrNull(0)?.attr("name")?.ifEmpty { null },
            passwordHash = passwordInput?.attr("name")?.ifEmpty { null },
            codeHash = textInputs.getOrNull(1)?.attr("name")?.ifEmpty { null },
            formOrigin = originOf(document.baseUri()),
        )
    }

    suspend fun signin(username: String, password: String, code: String, info: SigninInfo): SigninOutcome {
        val params = linkedMapOf<String, String>()
        info.usernameHash?.let { params[it] = username.trim() }
        info.passwordHash?.let { params[it] = password.trim() }
        info.codeHash?.let { params[it] = code.trim() }
        info.once?.let { params["once"] = it }
        params["username"] = username.trim()

        val signinUrl = "${info.formOrigin}/signin"
        val raw = client.postFormRaw(signinUrl, params, referer = signinUrl)
        // 2FA 页会带 problem 提示（"请输入验证码"），不能在此抛错，需先看 otp_code
        val document = client.parseDocument(raw, signinUrl)

        if (document.selectFirst("#otp_code") != null) {
            val once =
                document.select("form input")
                    .firstOrNull { it.attr("type") == "hidden" && it.attr("name") == "once" }
                    ?.attr("value")?.ifEmpty { null }
            return SigninOutcome(need2fa = true, once = once, formOrigin = info.formOrigin)
        }

        if (isLogined(document)) {
            // 确认会话主机：实测登录重定向链会在 www 下发会话 cookie，优先默认主机
            client.adoptSessionHost(info.formOrigin)
            client.refreshBalance()
            return SigninOutcome(need2fa = false, once = null, formOrigin = info.formOrigin)
        }

        val problem =
            document.selectFirst("#Main > div.box > div.problem > ul > li")?.text()?.trim()
        val hasCaptcha = document.selectFirst("#captcha-image") != null
        throw V2exBizError(
            problem
                ?: if (hasCaptcha) "登录失败"
                else "由于当前 IP 在短时间内的登录尝试次数太多，目前暂时不能继续尝试。"
        )
    }

    suspend fun twoStepSignin(code: String, once: String, origin: String) {
        val url = "$origin/2fa"
        val document = client.postForm(url, mapOf("code" to code, "once" to once), referer = url)
        if (!isLogined(document)) {
            throw V2exBizError("登录失败")
        }
        client.adoptSessionHost(origin)
        client.refreshBalance()
    }

    /**
     * 退出登录：服务端注销尽力而为——once 逐页刷新、存量令牌会失效，故先拉新页取当前
     * 会话最新令牌再发 /signout；无论服务端结果（会话已过期等）都清本地 Cookie/会话主机/
     * 资料/签到缓存，保证本地退出一定生效。
     */
    suspend fun signout(once: String?) {
        runCatching {
            val link = client.getDocument("/").select(".site-nav .tools a").lastOrNull()
            val freshOnce =
                link?.attr("onclick")?.let { Regex("once=(\\d+)").find(it)?.groupValues?.get(1) }
                    ?: link?.attr("href")?.let { Regex("once=(\\d+)").find(it)?.groupValues?.get(1) }
                    ?: once
            if (!freshOnce.isNullOrEmpty()) {
                val document = client.getDocument("/signout", mapOf("once" to freshOnce))
                if (isLogined(document)) {
                    throw V2exBizError("退出登录失败")
                }
            }
        }
        client.cookieJar.clear()
        client.setSessionOrigin(null)
        client.profileStore.reset()
        // 签到缓存随会话失效：同日换账号重新登录时重新探测
        checkinStore.clear()
        // 退出登录：清除当前账号标记（账号条目保留，可切回或重新登录刷新快照）
        accountStore.setActive(null)
    }

    /** 登录成功/会话恢复：把当前会话记入账号列表并标为当前账号（用户名以解析到的登录态为准，缺省用登录页输入值） */
    fun captureAccount(fallbackUsername: String = "") {
        val profile = client.profileStore.profile.value
        val username =
            profile?.username?.takeIf { it.isNotEmpty() }
                ?: fallbackUsername.trim().takeIf { it.isNotEmpty() }
                ?: return
        accountStore.upsert(
            username,
            profile?.avatar,
            client.cookieJar.snapshot(),
            client.sessionOrigin.value,
        )
        accountStore.setActive(username)
    }

    /** 切换到已存账号：整体换回其 cookie 快照与会话主机、清会话绑定缓存（资料/签到）、
     *  强制重新探测登录态；返回探测后是否处于登录态（false = 会话已失效需重新登录） */
    suspend fun switchAccount(username: String): Boolean {
        val account = accountStore.get(username) ?: return false
        client.cookieJar.restore(account.cookieBlob)
        client.setSessionOrigin(account.sessionOrigin)
        client.profileStore.reset()
        checkinStore.clear()
        client.resumeSession(force = true)
        accountStore.setActive(username)
        return client.profileStore.profile.value != null
    }

    /** 已存账号签到结果（checkinSavedAccount 返回 null = 账号未保存） */
    sealed interface AccountCheckin {
        /** 登录态已失效（探测未登录） */
        data object Expired : AccountCheckin

        /** 今日已签到 */
        data object Already : AccountCheckin

        /** 签到成功；amount = 本次领取的铜币数 */
        data class Redeemed(val amount: Int) : AccountCheckin
    }

    /**
     * 探测指定已存账号今日签到状态：当前账号直接在现有会话上探测（缓存命中不请求站点）；
     * 其他账号临时换回其 cookie 快照并探测登录态。返回 true 已签到 / false 未签到 /
     * null 未保存或登录态已失效。不恢复会话（由调用方决定何时统一恢复）。
     */
    suspend fun probeAccountCheckin(username: String): Boolean? {
        if (accountStore.activeUsername.value == username) {
            if (client.profileStore.profile.value == null) return null
            return isCheckedInToday()
        }
        val account = accountStore.get(username) ?: return null
        client.cookieJar.restore(account.cookieBlob)
        client.setSessionOrigin(account.sessionOrigin)
        client.profileStore.reset()
        checkinStore.clear()
        client.resumeSession(force = true)
        if (client.profileStore.profile.value == null) return null
        return isCheckedInToday()
    }

    /**
     * 对指定已存账号执行今日签到（非当前账号也可）：临时换回其会话探测登录态后签到，
     * 完成后恢复原会话（有当前账号换回其快照并重新探测；匿名则清会话）。返回 null = 账号未保存。
     */
    suspend fun checkinSavedAccount(username: String): AccountCheckin? {
        val account = accountStore.get(username) ?: return null
        val prevUsername = accountStore.activeUsername.value
        client.cookieJar.restore(account.cookieBlob)
        client.setSessionOrigin(account.sessionOrigin)
        client.profileStore.reset()
        checkinStore.clear()
        client.resumeSession(force = true)
        try {
            return if (client.profileStore.profile.value == null) AccountCheckin.Expired
            else {
                val amount = dailyCheckin()
                if (amount > 0) AccountCheckin.Redeemed(amount) else AccountCheckin.Already
            }
        } finally {
            // 签到结束（含异常）恢复原会话，避免会话停留在非当前账号
            restoreSession(prevUsername)
        }
    }

    /** 恢复指定账号的会话并重新探测登录态（null = 恢复匿名：清 cookie/资料/当前标记） */
    suspend fun restoreSession(username: String?) {
        val account = username?.let { accountStore.get(it) }
        if (account == null) {
            client.cookieJar.clear()
            client.setSessionOrigin(null)
        } else {
            client.cookieJar.restore(account.cookieBlob)
            client.setSessionOrigin(account.sessionOrigin)
        }
        client.profileStore.reset()
        checkinStore.clear()
        accountStore.setActive(username)
        if (account != null) client.resumeSession(force = true)
    }

    /** 添加账号：当前会话先记入账号列表，再清本地会话（保持匿名转登录页）；
     *  服务端会话不注销，随时可切回 */
    fun beginAddAccount() {
        captureAccount()
        client.cookieJar.clear()
        client.setSessionOrigin(null)
        client.profileStore.reset()
        checkinStore.clear()
        accountStore.setActive(null)
    }

    /** 移除账号条目（仅本机记录，不注销服务端会话）；移除的是当前账号时同时清本地会话 */
    fun forgetAccount(username: String) {
        val wasActive = accountStore.activeUsername.value == username
        accountStore.remove(username)
        if (wasActive) {
            client.cookieJar.clear()
            client.setSessionOrigin(null)
            client.profileStore.reset()
            checkinStore.clear()
            accountStore.setActive(null)
        }
    }

    /** 今天是否已签到：同日缓存命中直接返回（不探测站点）；探测到已签到即写入缓存 */
    suspend fun isCheckedInToday(): Boolean {
        if (checkinStore.isCheckedInToday()) return true
        val checked =
            client.getDocument("/mission/daily").selectFirst("input[value^=\"领取\"]") == null
        if (checked) checkinStore.markCheckedInToday()
        return checked
    }

    /** 每日签到：返回领取的铜币数；0 表示今天已签到 */
    suspend fun dailyCheckin(): Int {
        val document = client.getDocument("/mission/daily")
        val redeemPath =
            document.selectFirst("input[value^=\"领取\"]")
                ?.attr("onclick")
                ?.let { Regex("/mission/daily/redeem\\?once=\\d+").find(it)?.value }
        if (redeemPath == null) {
            // 无「领取」按钮：今日已签到，写入当日缓存
            checkinStore.markCheckedInToday()
            return 0
        }

        val checkResult = client.getDocument(redeemPath)
        if (checkResult.selectFirst("li.fa.fa-ok-sign") == null) {
            throw V2exBizError("签到失败")
        }
        checkinStore.markCheckedInToday()

        val balance = client.getDocument("/balance")
        // 签到后余额变化，顺带刷新金/银/铜币
        MemberParser.parseCurrentBalance(balance).let {
            client.profileStore.updateBalance(it.gold, it.silver, it.bronze)
        }
        // 提示文案用签到获取的铜币（获取历史数额列），而非账户余额总数
        return BalanceParser.parseDailyReward(balance) ?: 0
    }

    fun isLogined(document: Document): Boolean {
        val toolsLink = document.select("#Top > div > div > div.tools > a").lastOrNull()
        val onclick = toolsLink?.attr("onclick").orEmpty()
        val href = toolsLink?.attr("href").orEmpty()
        return onclick.contains("signout") || href.contains("signout")
    }
}
