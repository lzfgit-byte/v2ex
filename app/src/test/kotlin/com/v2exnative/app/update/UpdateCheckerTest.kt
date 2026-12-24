package com.v2exnative.app.update

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 版本比较：beta 后缀低于同序号正式版，beta 测试包可检出正式发版更新 */
class UpdateCheckerTest {

    @Test
    fun betaSameNumberLowerThanFormal() {
        assertTrue(UpdateChecker.isNewer("0.1.66", "0.1.66-beta1"))
        assertTrue(UpdateChecker.isNewer("v0.1.66", "0.1.66-beta12"))
        // 手机装 beta、正式发版同号：能检出更新（用户场景）
        assertTrue(UpdateChecker.isNewer("0.1.65", "0.1.65-beta1"))
        assertFalse(UpdateChecker.isNewer("0.1.66-beta1", "0.1.66"))
    }

    @Test
    fun betaIncrementsDetectable() {
        assertTrue(UpdateChecker.isNewer("0.1.66-beta2", "0.1.66-beta1"))
        assertFalse(UpdateChecker.isNewer("0.1.66-beta1", "0.1.66-beta2"))
    }

    @Test
    fun sameVersionNoUpdate() {
        assertFalse(UpdateChecker.isNewer("0.1.66", "0.1.66"))
        assertFalse(UpdateChecker.isNewer("0.1.65", "0.1.65"))
        assertFalse(UpdateChecker.isNewer("v0.1.65", "0.1.66-beta1"))
    }

    @Test
    fun normalIncrementDetectable() {
        assertTrue(UpdateChecker.isNewer("0.1.66", "0.1.65"))
        assertFalse(UpdateChecker.isNewer("0.1.65", "0.1.66"))
    }
}