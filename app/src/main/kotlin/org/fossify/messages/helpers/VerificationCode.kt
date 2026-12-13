package org.fossify.messages.helpers

private val CODE_KEYWORD = Regex(
    "驗證碼|验证码|認證碼|认证码|確認碼|确认码|校驗碼|校验码|驗證代碼|安全碼|密碼|密码|認証|" +
        "OTP|passcode|password|verification|code|PIN",
    RegexOption.IGNORE_CASE
)

// 4-8 digits that are not a piece of a longer number, date, time, amount or phone number
private val CODE = Regex("(?<!\\d)(?<!\\d[-.,/:])\\d{4,8}(?!\\d)(?![-.,/:]\\d)")

/**
 * Returns the one-time code in a message, or null when the message doesn't look like it has one.
 * The number following the keyword wins, since texts often mention card digits or dates first.
 */
fun extractVerificationCode(body: String): String? {
    val keyword = CODE_KEYWORD.find(body) ?: return null
    return (CODE.find(body, keyword.range.last + 1) ?: CODE.find(body))?.value
}
