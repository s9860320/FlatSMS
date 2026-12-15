package org.fossify.messages.helpers

import org.fossify.messages.models.Folder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class AgentHandoffTest {

    @Test
    fun `containsSensitiveNotice detects OTP and login or reset links`() {
        assertTrue(containsSensitiveNotice("您的登入驗證碼為 829103，五分鐘內有效。"))
        assertTrue(containsSensitiveNotice("Use this link to reset your password: https://example.com/reset?t=abc"))
        assertTrue(containsSensitiveNotice("請點擊以下重設密碼連結：https://example.com/r/12345"))
        assertTrue(containsSensitiveNotice("Sign in now: https://auth.example.com/login/magic"))
        assertTrue(containsSensitiveNotice("【X銀行】您正在登入網路銀行，若非本人請點 https://reurl.cc/AbCd"))
        assertTrue(containsSensitiveNotice("密碼重設請點此 https://bit.ly/xyz987"))
    }

    @Test
    fun `containsSensitiveNotice ignores normal delivery and booking SMS`() {
        assertFalse(containsSensitiveNotice("酷澎通知：您的退貨物流今天會來回收，請先備妥原包裝。"))
        assertFalse(containsSensitiveNotice("您的包裹已送達門市，查詢進度 https://track.example.com/pkg/9988"))
        assertFalse(containsSensitiveNotice("您的機場接送已確認，1/4 上午 06:30 專車接送。"))
        assertFalse(containsSensitiveNotice("您預約的火鍋餐廳訂位已確認 https://hotpot.tw/b/1234"))
        assertFalse(containsSensitiveNotice("New article published at https://author.com/posts/42"))
    }

    @Test
    fun `formatForAgent prepends prompt injection notice before markdown`() {
        val msg = ExportMessage(
            senderName = "Coupang",
            senderAddress = "0912345678",
            receivedMillis = 1_700_000_000_000L,
            body = "退貨物流今天會來回收"
        )
        val out = InboxMarkdownExporter.formatForAgent(
            folderName = "物流",
            messages = listOf(msg),
            exportedAtMillis = 1_700_000_000_000L,
            zoneId = ZoneOffset.UTC
        )
        assertTrue(out.startsWith(InboxMarkdownExporter.AGENT_NOTICE_HEADER))
        assertTrue(out.contains("source: \"FlatSMS\""))
        assertTrue(out.contains("退貨物流今天會來回收"))
    }

    @Test
    fun `folder encodes and parses target agent packages cleanly`() {
        val encoded = Folder.encodeTargetAgents(
            listOf(" com.facebook.aura ", "", "com.anthropic.claude", "com.facebook.aura")
        )
        assertEquals("com.facebook.aura,com.anthropic.claude", encoded)

        val shared = Folder(id = 1, name = "AI", targetAgents = encoded)
        assertTrue(shared.hasTargetAgents)
        assertEquals(listOf("com.facebook.aura", "com.anthropic.claude"), shared.targetAgentPackages())

        val plain = Folder(id = 2, name = "General")
        assertFalse(plain.hasTargetAgents)
        assertEquals(emptyList<String>(), plain.targetAgentPackages())
    }
}
