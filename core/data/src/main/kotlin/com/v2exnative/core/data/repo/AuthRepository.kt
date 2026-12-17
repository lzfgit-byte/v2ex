package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exBizError
import com.v2exnative.core.data.net.V2exClient
import org.jsoup.nodes.Document

/**
 * 登录/账号：对应 V2Fun 的 authRouter + memberRouter.checkin。
 *
 * V2EX 登录是表单 + Cookie 会话，字段名从登录页动态解析
 * （用户名/密码/验证码输入框的 name 可能变化）。
 */
class AuthRepository(private val client: V2exClient) {

    data class SigninInfo(
        val isLimit: Boolean,
        val captchaUrl: String?,
        val once: String?,
        val usernameHash: String?,
        val passwordHash: String?,
        val codeHash: String?,
    )

    data class SigninOutcome(val need2fa: Boolean, val once: String?)

    suspend fun signinInfo(): SigninInfo {
        val document = client.getDocument("/signin")
        val captcha = document.selectFirst("#captcha-image")?.attr("src")

        val onceInput =
            document.selectFirst(
                "#Main > div.box > div.cell > form > table > tbody > tr:nth-child(4) > td:nth-child(2) > input[type=\"hidden\"]:nth-child(1)"
            )
                ?: document.selectFirst("form input[name=\"once\"]")
                ?: document.selectFirst("form input[type=\"hidden\"]")

        return SigninInfo(
            isLimit = captcha.isNullOrEmpty(),
            captchaUrl =
                captcha?.ifEmpty { null }?.let { "${client.baseUrl}$it?now=${System.currentTimeMillis()}" },
            once = onceInput?.attr("value")?.ifEmpty { null },
            usernameHash =
                document
                    .selectFirst(
                        "#Main > div.box > div.cell > form > table > tbody > tr:nth-child(1) > td:nth-child(2) > input"
                    )
                    ?.attr("name")
                    ?.ifEmpty { null },
            passwordHash =
                document
                    .selectFirst(
                        "#Main > div.box > div.cell > form > table > tbody > tr:nth-child(2) > td:nth-child(2) > input"
                    )
                    ?.attr("name")
                    ?.ifEmpty { null },
            codeHash =
                document
                    .selectFirst(
                        "#Main > div.box > div.cell > form > table > tbody > tr:nth-child(3) > td:nth-child(2) > input"
                    )
                    ?.attr("name")
                    ?.ifEmpty { null },
        )
    }

    suspend fun signin(username: String, password: String, code: String, info: SigninInfo): SigninOutcome {
        val params = linkedMapOf<String, String>()
        info.usernameHash?.let { params[it] = username.trim() }
        info.passwordHash?.let { params[it] = password.trim() }
        info.codeHash?.let { params[it] = code.trim() }
        info.once?.let { params["once"] = it }
        params["username"] = username.trim()

        val document = client.postForm("/signin", params, referer = "/signin")

        if (document.selectFirst("#otp_code") != null) {
            return SigninOutcome(
                need2fa = true,
                once = document.selectFirst("input[name=\"once\"]")?.attr("value")?.ifEmpty { null },
            )
        }

        if (isLogined(document)) {
            return SigninOutcome(need2fa = false, once = null)
        }

        val hasCaptcha = document.selectFirst("#captcha-image") != null
        throw V2exBizError(
            if (hasCaptcha) "登录失败"
            else "由于当前 IP 在短时间内的登录尝试次数太多，目前暂时不能继续尝试。"
        )
    }

    suspend fun twoStepSignin(code: String, once: String) {
        val document = client.postForm("/2fa", mapOf("code" to code, "once" to once), referer = "/2fa")
        if (!isLogined(document)) {
            throw V2exBizError("登录失败")
        }
    }

    suspend fun signout(once: String?) {
        if (!once.isNullOrEmpty()) {
            val document = client.getDocument("/signout", mapOf("once" to once))
            if (isLogined(document)) {
                throw V2exBizError("退出登录失败")
            }
        }
        client.cookieJar.clear()
        client.profileStore.reset()
    }

    /** 每日签到：返回领取的铜币数；0 表示今天已签到 */
    suspend fun dailyCheckin(): Int {
        val document = client.getDocument("/mission/daily")
        val redeemPath =
            document.selectFirst("input[value^=\"领取\"]")
                ?.attr("onclick")
                ?.let { Regex("/mission/daily/redeem\\?once=\\d+").find(it)?.value }
        if (redeemPath == null) return 0

        val checkResult = client.getDocument(redeemPath)
        if (checkResult.selectFirst("li.fa.fa-ok-sign") == null) {
            throw V2exBizError("签到失败")
        }

        val balance = client.getDocument("/balance")
        val row = balance.select("tr").firstOrNull { it.text().contains("每日登录") }
        return row?.select("td")?.firstNotNullOfOrNull { td ->
            Regex("(\\d+)").find(td.text())?.value?.toIntOrNull()
        } ?: 0
    }

    fun isLogined(document: Document): Boolean {
        val toolsLink = document.select("#Top > div > div > div.tools > a").lastOrNull()
        val onclick = toolsLink?.attr("onclick").orEmpty()
        val href = toolsLink?.attr("href").orEmpty()
        return onclick.contains("signout") || href.contains("signout")
    }
}