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
        assertEquals("770665", extractVerificationCode("ExamplePay：770665 是你的登入代碼。請勿分享你的代碼。"))
    }

    @Test
    fun `finds Japanese verification codes`() {
        val body = "【サンプル】認証コードは 604921 です。10分以内に入力してください。"
        assertEquals("604921", extractVerificationCode(body))
    }

    // the copy button must never offer card digits in place of the code
    @Test
    fun `prefers the code over card digits whether before or after the keyword`() {
        val afterKeyword = "您末四碼1234之信用卡網路交易驗證碼：567890"
        assertEquals("567890", extractVerificationCode(afterKeyword))

        val beforeKeyword = "781422 是您的範例銀行行動支付綁定驗證碼，卡號末4碼 1234，此驗證碼將於5分鐘後失效。"
        assertEquals("781422", extractVerificationCode(beforeKeyword))
    }

    @Test
    fun `offers nothing when the message carries no code`() {
        assertNull(extractVerificationCode("您的信用卡於12/14消費 NT\$23100 元"))
        assertNull(extractVerificationCode("預約成功，1/4 06:30 專車接送，司機電話 0912-345-678"))
    }

    @Test
    fun `ignores phone numbers, dates, years and urls even next to a keyword`() {
        val phoneAndDate = "您的密碼已變更，如非本人操作請電 02-27001234 或 0800-000-123，2026/12/14"
        assertNull(extractVerificationCode(phoneAndDate))

        val yearNotice = "範例商店偵測到舊版APP(2026年4月中已停用)異常，未涉及帳號密碼及付款資訊。"
        assertNull(extractVerificationCode(yearNotice))

        val englishSupportPhone =
            "ExampleBank: Your Mobile Banking PIN has been updated. For enquiries, please contact us at 22001234."
        assertNull(extractVerificationCode(englishSupportPhone))

        val urlQueryParam =
            "您已成為2025推薦活動推薦人！分享連結 https://example.com/invite?mgmCode=abc12345 享好禮。"
        assertNull(extractVerificationCode(urlQueryParam))

        val urlToken = "請開啟連結領取禮券(密碼：AB12C) https://example.com/Tickets/GQEZ26W1C7F3680D57DF"
        assertNull(extractVerificationCode(urlToken))
    }
}
