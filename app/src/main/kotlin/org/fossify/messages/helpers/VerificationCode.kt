package org.fossify.messages.helpers

private val URL_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

private val CODE_KEYWORD = Regex(
    "驗證碼|验证码|認證碼|认证码|確認碼|确认码|校驗碼|校验码|驗證代碼|登入代碼|登录代码|" +
        "確認代碼|确认代码|安全碼|密碼|密码|認証|認証コード|確認コード|ワンタイムパスワード|" +
        "\\b(?:OTP|passcodes?|passwords?|verification|codes?|PIN)\\b",
    RegexOption.IGNORE_CASE
)

// 4-8 digits that are not a piece of a longer number, date, time, amount or phone number
private val CODE = Regex("(?<!\\d)(?<!\\d[-.,/:])\\d{4,8}(?!\\d)(?![-.,/:]\\d)")

// Numbers preceded by card/account/order/phone/currency labels are not verification codes
private val EXCLUDED_BEFORE = Regex(
    "(?:末[四4]碼|卡號|卡号|尾數|尾数|尾號|尾号|帳號|账号|訂單編號|订单编号|聯單編號|" +
        "客服(?:專線|電話)?|專線|专线|電話|电话|致電|致电|請撥|请拨|聯繫|联系|分機|分机|" +
        "contact\\s+us\\s+at|call(?:\\s+us)?\\s+(?:at|on)?|tel|" +
        "NT\\$|TWD|USD|JPY|HKD|EUR|RMB|CNY|\\$|新台幣|新臺幣|台幣|金額)\\s*[:：為是为]?\\s*$",
    RegexOption.IGNORE_CASE
)

// Numbers followed by year, currency, or time/count units are not verification codes
private val EXCLUDED_AFTER = Regex("^\\s*(?:年|元|塊|點|筆|分鐘|分钟|小時|小时|秒|天|日|月|%)")

private const val PREFIX_LOOKBACK = 24
private const val SUFFIX_LOOKAHEAD = 8

/**
 * Returns the one-time code in a message, or null when the message doesn't look like it has one.
 * URLs, card digits, phone numbers, dates, and currency amounts are ignored so they never shadow
 * the actual code.
 */
fun extractVerificationCode(body: String): String? {
    val cleaned = URL_PATTERN.replace(body, " ")
    val keywords = CODE_KEYWORD.findAll(cleaned).toList()
    if (keywords.isEmpty()) return null

    val candidates = CODE.findAll(cleaned).filter { match ->
        val before = cleaned.substring(
            (match.range.first - PREFIX_LOOKBACK).coerceAtLeast(0),
            match.range.first
        )
        val after = cleaned.substring(
            match.range.last + 1,
            (match.range.last + 1 + SUFFIX_LOOKAHEAD).coerceAtMost(cleaned.length)
        )
        !EXCLUDED_BEFORE.containsMatchIn(before) && !EXCLUDED_AFTER.containsMatchIn(after)
    }.toList()

    if (candidates.isEmpty()) return null

    for (keyword in keywords) {
        val afterKeyword = candidates.firstOrNull { it.range.first > keyword.range.last }
        if (afterKeyword != null) return afterKeyword.value
    }

    return candidates.first().value
}
