package org.fossify.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerificationCodeTest {
    @Test
    fun `finds the code announced by a keyword`() {
        val body = "【範例銀行】您的網銀登入驗證碼為 829103，請於5分鐘內輸入，切勿告知他人。"
        assertEquals("829103", extractVerificationCode(body))
    }

    @Test
    fun `finds a code that comes before its keyword`() {
        assertEquals("123456", extractVerificationCode("123456 is your verification code."))
        assertEquals("482913", extractVerificationCode("G-482913 is your Google verification code."))
    }

    // the "copy" button must never offer the card digits in place of the code
    @Test
    fun `prefers the number after the keyword over an earlier one`() {
        val body = "您末四碼1234之信用卡網路交易驗證碼：567890"
        assertEquals("567890", extractVerificationCode(body))
    }

    @Test
    fun `offers nothing when the message carries no code`() {
        assertNull(extractVerificationCode("您的信用卡於12/14消費 NT\$23100 元"))
        assertNull(extractVerificationCode("預約成功，1/4 06:30 專車接送，司機電話 0912-345-678"))
    }

    @Test
    fun `ignores phone numbers and dates even next to a keyword`() {
        val body = "您的密碼已變更，如非本人操作請電 02-27001234 或 0800-000-123，2026/12/14"
        assertNull(extractVerificationCode(body))
    }
}
