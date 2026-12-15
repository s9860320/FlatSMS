package org.fossify.messages.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.content.FileProvider
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.copyToClipboard
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.BuildConfig
import org.fossify.messages.R
import org.fossify.messages.extensions.config
import org.fossify.messages.models.Message
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object InboxExportHelper {
    private const val TAG = "InboxExportHelper"
    private const val EXPORTS_DIR = "exports"
    private const val STALE_EXPORT_AGE_MILLIS = 60L * 60L * 1000L
    private val UNSAFE_FILE_CHARS = Regex("[^A-Za-z0-9\\u4e00-\\u9fff\\u3040-\\u30ff._-]")
    private val SHARE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")

    // Survives Activity config-change recreation (rotation, dark-mode toggle) while SAF picker is open
    @Volatile
    var pendingSave: Pair<String, List<Message>>? = null

    fun defaultFileName(folderName: String, nowMillis: Long = System.currentTimeMillis()): String {
        val dateStr = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ISO_LOCAL_DATE)
        val safeFolder = sanitizeFolderName(folderName)
        return "flatsms-$safeFolder-$dateStr.md"
    }

    private fun shareFileName(folderName: String, nowMillis: Long = System.currentTimeMillis()): String {
        val ts = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneId.systemDefault())
            .format(SHARE_TIME_FMT)
        val safeFolder = sanitizeFolderName(folderName)
        return "flatsms-$safeFolder-$ts.md"
    }

    private fun sanitizeFolderName(folderName: String): String {
        return UNSAFE_FILE_CHARS.replace(folderName.trim(), "_")
            .trim('_')
            .take(32)
            .ifEmpty { "inbox" }
    }

    fun copyAsMarkdown(
        activity: BaseSimpleActivity,
        folderName: String,
        messages: List<Message>,
        onDone: () -> Unit = {},
    ) {
        ensureBackgroundThread {
            val exportMessages = toExportMessages(activity, messages)
            val markdown = InboxMarkdownExporter.format(folderName, exportMessages)
            val byteSize = markdown.toByteArray(Charsets.UTF_8).size
            activity.runOnUiThread {
                if (byteSize > InboxMarkdownExporter.MAX_CLIPBOARD_BYTES) {
                    activity.toast(R.string.export_too_large_for_clipboard)
                } else {
                    activity.copyToClipboard(markdown)
                    markExported(activity)
                }
                onDone()
            }
        }
    }

    fun shareAsMarkdown(
        activity: BaseSimpleActivity,
        folderName: String,
        messages: List<Message>,
        onDone: () -> Unit = {},
    ) {
        ensureBackgroundThread {
            try {
                val now = System.currentTimeMillis()
                val exportMessages = toExportMessages(activity, messages)
                val exportsDir = File(activity.cacheDir, EXPORTS_DIR).apply {
                    if (exists()) {
                        // Only prune stale files so an in-flight background share isn't clobbered
                        listFiles()?.forEach { old ->
                            if (now - old.lastModified() > STALE_EXPORT_AGE_MILLIS) {
                                old.delete()
                            }
                        }
                    } else {
                        mkdirs()
                    }
                }
                val file = File(exportsDir, shareFileName(folderName, now))
                file.bufferedWriter(Charsets.UTF_8).use { writer ->
                    InboxMarkdownExporter.write(writer, folderName, exportMessages, now)
                }
                val uri = FileProvider.getUriForFile(
                    activity,
                    "${BuildConfig.APPLICATION_ID}.provider",
                    file
                )
                markExported(activity)
                activity.runOnUiThread {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/markdown"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, file.name)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    activity.startActivity(
                        Intent.createChooser(shareIntent, activity.getString(R.string.export_markdown))
                    )
                    onDone()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to share markdown export", e)
                activity.runOnUiThread {
                    activity.toast(org.fossify.commons.R.string.exporting_failed)
                    onDone()
                }
            }
        }
    }

    fun saveAsMarkdown(
        activity: BaseSimpleActivity,
        uri: Uri,
        folderName: String,
        messages: List<Message>,
        onDone: () -> Unit = {},
    ) {
        ensureBackgroundThread {
            try {
                val exportMessages = toExportMessages(activity, messages)
                activity.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    InboxMarkdownExporter.write(writer, folderName, exportMessages)
                } ?: throw IllegalStateException("Cannot open output stream")
                markExported(activity)
                activity.runOnUiThread {
                    activity.toast(org.fossify.commons.R.string.exporting_successful)
                    onDone()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save markdown export", e)
                activity.runOnUiThread {
                    activity.toast(org.fossify.commons.R.string.exporting_failed)
                    onDone()
                }
            }
        }
    }

    private fun markExported(context: Context) {
        val now = System.currentTimeMillis()
        context.config.lastExportTimestamp = now
        context.config.exportReminderSnoozedUntil = 0L
        ExportReminderScheduler.cancelNotification(context)
    }

    internal fun toExportMessages(context: Context, messages: List<Message>): List<ExportMessage> {
        val simLabels = loadMultiSimLabels(context)
        return messages.map { msg ->
            val attachments = msg.attachment?.attachments
                ?.mapNotNull { it.mimetype.takeIf { m -> m.isNotBlank() } }
                .orEmpty()
            val participants = if (msg.isMMS && msg.participants.size > 1) {
                msg.participants.map { contact ->
                    contact.name.ifBlank { contact.phoneNumbers.firstOrNull()?.value.orEmpty() }
                }.filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            ExportMessage(
                senderName = msg.senderName,
                senderAddress = msg.senderPhoneNumber,
                receivedMillis = msg.millis(),
                body = msg.body,
                simLabel = simLabels[msg.subscriptionId],
                attachments = attachments,
                participants = participants
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun loadMultiSimLabels(context: Context): Map<Int, String> {
        return try {
            val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyMap()
            val active = sm.activeSubscriptionInfoList ?: return emptyMap()
            if (active.size <= 1) return emptyMap()
            active.associate { info ->
                val slot = info.simSlotIndex + 1
                val name = info.displayName?.toString()?.trim().orEmpty()
                val label = if (name.isNotEmpty()) "SIM $slot ($name)" else "SIM $slot"
                info.subscriptionId to label
            }
        } catch (_: SecurityException) {
            emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
