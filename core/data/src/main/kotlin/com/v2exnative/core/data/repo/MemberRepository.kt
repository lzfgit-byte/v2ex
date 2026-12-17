package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.MemberParser
import com.v2exnative.core.model.Member

/** 用户：对应 V2Fun 的 memberRouter.byUsername */
class MemberRepository(private val client: V2exClient) {

    suspend fun byUsername(username: String): Member {
        val document = client.getDocument("/member/$username")
        return MemberParser.parseMember(document, username)
    }
}