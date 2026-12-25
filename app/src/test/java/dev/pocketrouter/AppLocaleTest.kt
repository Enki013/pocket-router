package dev.pocketrouter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLocaleTest {

    @Test
    fun testLocalizedStringsFollowSelectedLanguage() {
        try {
            AppLocale.overrideForTest(AppLanguage.ENGLISH)
            assertEquals("English", loc("English", "Türkçe", "中文"))
            assertFalse(AppLocale.isChinese())
            assertFalse(AppLocale.isTurkish())

            AppLocale.overrideForTest(AppLanguage.TURKISH)
            assertEquals("Türkçe", loc("English", "Türkçe", "中文"))
            assertTrue(AppLocale.isTurkish())
            assertFalse(AppLocale.isChinese())

            AppLocale.overrideForTest(AppLanguage.CHINESE)
            assertEquals("中文", loc("English", "Türkçe", "中文"))
            assertTrue(AppLocale.isChinese())
            assertFalse(AppLocale.isTurkish())
        } finally {
            AppLocale.overrideForTest(null)
        }
    }

    @Test
    fun testDnsBypassLabelUsesPlainWording() {
        try {
            AppLocale.overrideForTest(AppLanguage.CHINESE)
            assertEquals("直连 DNS", NetworkPolicyManager.DnsClientMode.BYPASS.label)
            assertEquals("直连 DNS", NetworkPolicyManager.DnsClientMode.BYPASS.shortLabel)
        } finally {
            AppLocale.overrideForTest(null)
        }
    }

    @Test
    fun testLanguageTagsResolveToChinese() {
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-Hans"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-US"))
        assertEquals(AppLanguage.TURKISH, AppLanguage.fromTag("tr-TR"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
    }
}
