package org.fossify.messages.helpers

import kotlin.math.abs

private val URL_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

private val CODE_KEYWORD = Regex(
    "驗證碼|验证码|認證碼|认证码|確認碼|确认码|校驗碼|校验码|驗證代碼|登入代碼|登录代码|" +
        "確認代碼|确认代码|安全碼|密碼|密码|認証コード|確認コード|認証番号|暗証番号|認証|" +
        "ワンタイムパスワード|인증번호|" +
        "(?<![A-Za-z])(?:OTP|passcodes?|passwords?|verification|codes?|PIN)(?![A-Za-z])",
    RegexOption.IGNORE_CASE
)

// 4-8 digits (or 3-3 hyphenated OTP like 123-456) not part of a longer number, date, time, amount or phone
private val CODE = Regex(
    "(?<!\\d)(?<!\\d[-.,/:])(?:\\d{3}-\\d{3}|\\d{4,8})(?!\\d)(?![-.,/:]\\d)"
)

// Numbers preceded by card/account/order/phone/currency labels are not verification codes
private val EXCLUDED_BEFORE = Regex(
    "(?:末[四4]碼|卡號|卡号|尾數|尾数|尾號|尾号|帳號|账号|訂單編號|订单编号|聯單編號|交易序號|交易序号|" +
        "客服(?:專線|電話)?|專線|专线|電話|电话|致電|致电|請撥|请拨|聯繫|联系|分機|分机|" +
        "contact\\s+us\\s+at|call(?:\\s+us)?\\s+(?:at|on)?|reply\\s+\\w+\\s+to|text\\s+\\w+\\s+to|tel|" +
        "NT\\$|TWD|USD|JPY|HKD|EUR|RMB|CNY|\\$|新台幣|新臺幣|台幣|金額)\\s*[:：為是为]?\\s*$",
    RegexOption.IGNORE_CASE
)

// Numbers followed by year, currency, or time/count units are not verification codes
private val EXCLUDED_AFTER = Regex("^\\s*(?:年|元|塊|點|筆|分鐘|分钟|小時|小时|秒|天|日|月|%)")

private const val PREFIX_LOOKBACK = 28
private const val SUFFIX_LOOKAHEAD = 8

/**
 * Returns the one-time code in a message, or null when the message doesn't look like it has one.
 * URLs, card digits, phone numbers, dates, and currency amounts are ignored so they never shadow
 * the actual code. When multiple candidates remain, the one closest to a keyword wins.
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

    val best = candidates.minByOrNull { candidate ->
        keywords.minOf { kw ->
            when {
                candidate.range.first > kw.range.last -> candidate.range.first - kw.range.last
                kw.range.first > candidate.range.last -> kw.range.first - candidate.range.last
                else -> abs(candidate.range.first - kw.range.first)
            }
        }
    } ?: return null

    return best.value.replace("-", "")
}

private val SENSITIVE_URL_PATH = Regex(
    "(?:login|signin|sign-in|log-in|auth|verify|reset|password|passwd|recover|magic|oauth|otp|token)",
    RegexOption.IGNORE_CASE
)

private val SENSITIVE_LINK_CONTEXT = Regex(
    "登入|登录|密碼|密码|重設|重置|驗證|验证|" +
        "password|sign[-\\s]?in|log[-\\s]?in|magic\\s+link|verify\\s+your",
    RegexOption.IGNORE_CASE
)

private fun urlPathAndQuery(url: String): String {
    val withoutScheme = url.substringAfter("://", url)
    val slashIdx = withoutScheme.indexOf('/')
    val queryIdx = withoutScheme.indexOf('?')
    val startIdx = when {
        slashIdx >= 0 && queryIdx >= 0 -> minOf(slashIdx, queryIdx)
        slashIdx >= 0 -> slashIdx
        queryIdx >= 0 -> queryIdx
        else -> return ""
    }
    return withoutScheme.substring(startIdx)
}

/**
 * Returns true when a message contains a verification code or a login/password-reset URL.
 * Used to show a 5-second undo prompt before handing off to an external app — never hard-blocks.
 */
fun containsSensitiveNotice(body: String): Boolean {
    if (extractVerificationCode(body) != null) return true
    val urls = URL_PATTERN.findAll(body).map { it.value }.toList()
    if (urls.isEmpty()) return false
    return urls.any { SENSITIVE_URL_PATH.containsMatchIn(urlPathAndQuery(it)) } ||
        SENSITIVE_LINK_CONTEXT.containsMatchIn(body)
}
