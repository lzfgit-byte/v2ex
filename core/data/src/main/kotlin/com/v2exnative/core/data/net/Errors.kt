package com.v2exnative.core.data.net

/** 站点返回的明确业务错误（页面 problem 区块、登录失败等） */
class V2exBizError(message: String) : Exception(message)

/** HTTP 层错误 */
class V2exHttpException(val code: Int, message: String) : Exception("HTTP $code：$message")