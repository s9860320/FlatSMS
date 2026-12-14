package org.fossify.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class InboxMarkdownExporterTest {
    private val taipei = ZoneOffset.ofHours(8)

    @Test
    fun `formats frontmatter and messages with timezone-aware ISO timestamps`() {
        val msg = ExportMessage(
            senderName = "ExampleBank",
            senderAddress = "0900-000-000",
            receivedMillis = 1797221405000L, // 2026-12-14T12:10:05+08:00
            body = "【範例銀行】卡號末4碼 1234 消費 NT\$1,280 元。"
        )
        val out = InboxMarkdownExporter.format(
            folderName = "Expenses",
            messages = listOf(msg),
            exportedAtMillis = 1797231900000L, // 2026-12-14T15:05:00+08:00
            zoneId = taipei
        )

        assertTrue(out.contains("source: \"FlatSMS\""))
        assertTrue(out.contains("folder: \"Expenses\""))
        assertTrue(out.contains("scope: \"received_only\""))
        assertTrue(out.contains("timestamp_type: \"received_at\""))
        assertTrue(out.contains("exported_at: \"2026-12-14T15:05:00+08:00\""))
        assertTrue(out.contains("count: 1"))
        assertTrue(out.contains("## 1. ExampleBank (`0900-000-000`)"))
        assertTrue(out.contains("- **Received:** 2026-12-14T12:10:05+08:00"))
        assertTrue(out.contains("```text\n【範例銀行】卡號末4碼 1234 消費 NT\$1,280 元。\n```"))
        assertFalse(out.contains("- **SIM:**"))
    }

    @Test
    fun `escapes special YAML characters in folder names`() {
        val out = InboxMarkdownExporter.format(
            folderName = "Bank: \"VIP\"\nLine2",
            messages = emptyList(),
            exportedAtMillis = 1797231900000L,
            zoneId = taipei
        )
        assertTrue(out.contains("folder: \"Bank: \\\"VIP\\\"\\nLine2\""))
    }

    @Test
    fun `expands fence length when body contains backticks`() {
        val body = "Code block:\n```kotlin\nval x = 1\n```\nDone"
        val out = InboxMarkdownExporter.format(
            folderName = "Inbox",
            messages = listOf(
                ExportMessage(
                    senderName = "0900-000-000",
                    senderAddress = "0900-000-000",
                    receivedMillis = 1797221405000L,
                    body = body
                )
            ),
            exportedAtMillis = 1797231900000L,
            zoneId = taipei
        )
        assertTrue(out.contains("## 1. 0900-000-000\n"))
        assertTrue(out.contains("````text\n$body\n````"))
    }

    @Test
    fun `includes SIM, participants, and MMS attachment placeholders when present`() {
        val msg = ExportMessage(
            senderName = "Alice",
            senderAddress = "0911-000-000",
            receivedMillis = 1797221405000L,
            body = "",
            simLabel = "SIM 2 (Carrier)",
            attachments = listOf("image/jpeg", "application/pdf"),
            participants = listOf("Alice", "Bob")
        )
        val out = InboxMarkdownExporter.format(
            folderName = "Travel",
            messages = listOf(msg),
            exportedAtMillis = 1797231900000L,
            zoneId = taipei
        )
        assertTrue(out.contains("- **SIM:** SIM 2 (Carrier)"))
        assertTrue(out.contains("- **Participants:** Alice, Bob"))
        assertTrue(out.contains("- **Attachments:** [image/jpeg], [application/pdf]"))
        assertFalse(out.contains("```text"))
    }

    @Test
    fun `preserves multiline body verbatim`() {
        val body = "Line 1\n- bullet\n# heading\nLine 4"
        val out = InboxMarkdownExporter.format(
            folderName = "Inbox",
            messages = listOf(
                ExportMessage("Sender", "1234", 1797221405000L, body)
            ),
            exportedAtMillis = 1797231900000L,
            zoneId = taipei
        )
        val start = out.indexOf("```text\n") + "```text\n".length
        val end = out.indexOf("\n```", start)
        assertEquals(body, out.substring(start, end))
    }
}
