package org.fossify.messages.helpers

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.appcompat.app.AlertDialog
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.extensions.foldersDB
import org.fossify.messages.extensions.markMessageRead
import org.fossify.messages.extensions.notificationHelper
import org.fossify.messages.models.Folder
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageFolder

data class HandoffApp(
    val packageName: String,
    val label: String,
    val isAssistant: Boolean,
)

object AgentHandoffHelper {
    internal const val COUNTDOWN_SECONDS = 5
    internal const val MS_PER_SECOND = 1_000L
    internal const val COUNTDOWN_MS = COUNTDOWN_SECONDS * MS_PER_SECOND
    internal const val TICK_MS = 250L

    fun queryAvailableApps(context: Context): List<HandoffApp> {
        val pm = context.packageManager
        val sendIntent = Intent(Intent.ACTION_SEND).apply { type = TXT_MIME_TYPE }
        val assistIntent = Intent(Intent.ACTION_ASSIST)

        val assistantPackages = pm.queryIntentActivities(assistIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        val seen = LinkedHashMap<String, HandoffApp>()
        pm.queryIntentActivities(sendIntent, PackageManager.MATCH_DEFAULT_ONLY).forEach { info ->
            val pkg = info.activityInfo?.packageName ?: return@forEach
            if (pkg == context.packageName || seen.containsKey(pkg)) return@forEach
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrElse {
                info.loadLabel(pm).toString()
            }.ifBlank { pkg }
            seen[pkg] = HandoffApp(
                packageName = pkg,
                label = label,
                isAssistant = pkg in assistantPackages
            )
        }

        return seen.values.sortedWith(
            compareByDescending<HandoffApp> { it.isAssistant }.thenBy { it.label.lowercase() }
        )
    }

    fun persistMoveToFolder(context: Context, messages: List<Message>, folderId: Long): Folder? {
        return if (folderId == Folder.INBOX_ID) {
            messages.forEach { context.foldersDB.removeMessageFolder(it.id, it.isMMS) }
            null
        } else {
            context.foldersDB.insertMessageFolders(messages.map { MessageFolder(it, folderId) })
            messages.forEach {
                context.markMessageRead(it.id, it.isMMS)
                context.notificationHelper.cancelMessageNotification(it.threadId, it.id, it.isMMS)
            }
            context.foldersDB.getFolder(folderId)
        }
    }

    /**
     * Single shared entry point for moving messages into a folder and optionally handing them off
     * to the folder's bound target apps. Used by drag-drop, multi-select menu, and notification picker.
     */
    fun moveAndHandoff(
        activity: Activity,
        messages: List<Message>,
        folderId: Long,
        countdown: SensitiveHandoffCountdown,
        onMoved: () -> Unit = {},
        onFinished: () -> Unit = {},
    ) {
        ensureBackgroundThread {
            val previewFolder = if (folderId != Folder.INBOX_ID) {
                activity.foldersDB.getFolder(folderId)
            } else {
                null
            }
            if (previewFolder != null && previewFolder.hasTargetAgents) {
                val exportMessages = InboxExportHelper.toExportMessages(activity, messages)
                val markdown = InboxMarkdownExporter.formatForAgent(previewFolder.name, exportMessages)
                if (markdown.length > InboxMarkdownExporter.MAX_HANDOFF_CHARS) {
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            activity.toast(R.string.handoff_too_large)
                        }
                        onFinished()
                    }
                    return@ensureBackgroundThread
                }
            }

            val targetFolder = persistMoveToFolder(activity, messages, folderId)
            activity.runOnUiThread {
                onMoved()
                val canHandoff = targetFolder != null && targetFolder.hasTargetAgents
                val isAlive = !activity.isFinishing && !activity.isDestroyed
                if (!canHandoff || !isAlive) {
                    onFinished()
                    return@runOnUiThread
                }

                val sensitive = messages.filter { containsSensitiveNotice(it.body) }
                if (sensitive.isEmpty()) {
                    launchHandoff(activity, targetFolder, messages, onFinished)
                } else {
                    val clean = messages.filterNot { containsSensitiveNotice(it.body) }
                    countdown.start(
                        activity = activity,
                        folder = targetFolder,
                        allMessages = messages,
                        cleanMessages = clean,
                        sensitiveMessages = sensitive,
                        onReverted = onMoved,
                        onFinished = onFinished
                    )
                }
            }
        }
    }

    fun launchHandoff(
        activity: Activity,
        folder: Folder,
        messages: List<Message>,
        onFinished: () -> Unit = {},
    ) {
        if (messages.isEmpty()) {
            onFinished()
            return
        }

        ensureBackgroundThread {
            val exportMessages = InboxExportHelper.toExportMessages(activity, messages)
            val markdown = InboxMarkdownExporter.formatForAgent(folder.name, exportMessages)
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) {
                    onFinished()
                    return@runOnUiThread
                }
                if (markdown.length > InboxMarkdownExporter.MAX_HANDOFF_CHARS) {
                    activity.toast(R.string.handoff_too_large)
                    onFinished()
                    return@runOnUiThread
                }

                dispatchToTargets(activity, folder, markdown, onFinished)
            }
        }
    }

    private fun dispatchToTargets(
        activity: Activity,
        folder: Folder,
        markdown: String,
        onFinished: () -> Unit,
    ) {
        val packages = folder.targetAgentPackages()
        if (packages.size == 1) {
            startDirectOrFallback(activity, packages.first(), folder.name, markdown)
            onFinished()
            return
        }

        val installed = resolveInstalledTargets(activity, packages)
        when {
            installed.isEmpty() -> {
                startSystemChooser(activity, folder.name, markdown)
                onFinished()
            }
            installed.size == 1 -> {
                startDirectOrFallback(activity, installed.first().first, folder.name, markdown)
                onFinished()
            }
            else -> showTargetChooserDialog(activity, folder.name, installed, markdown, onFinished)
        }
    }

    private fun resolveInstalledTargets(
        context: Context,
        packages: List<String>,
    ): List<Pair<String, String>> {
        val pm = context.packageManager
        return packages.mapNotNull { pkg ->
            val probe = Intent(Intent.ACTION_SEND).apply {
                type = TXT_MIME_TYPE
                setPackage(pkg)
            }
            val resolved = pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY) ?: return@mapNotNull null
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrElse {
                resolved.loadLabel(pm).toString()
            }.ifBlank { pkg }
            pkg to label
        }
    }

    private fun showTargetChooserDialog(
        activity: Activity,
        folderName: String,
        targets: List<Pair<String, String>>,
        markdown: String,
        onFinished: () -> Unit,
    ) {
        val labels = targets.map { it.second }.toTypedArray()
        activity.getAlertDialogBuilder()
            .setTitle(R.string.choose_target_app)
            .setItems(labels) { _, which ->
                startDirectOrFallback(activity, targets[which].first, folderName, markdown)
                onFinished()
            }
            .setNegativeButton(org.fossify.commons.R.string.cancel) { _, _ -> onFinished() }
            .setOnCancelListener { onFinished() }
            .show()
    }

    private fun startDirectOrFallback(
        activity: Activity,
        packageName: String,
        folderName: String,
        markdown: String,
    ) {
        val directIntent = Intent(Intent.ACTION_SEND).apply {
            type = TXT_MIME_TYPE
            putExtra(Intent.EXTRA_TEXT, markdown)
            putExtra(Intent.EXTRA_SUBJECT, "[FlatSMS] $folderName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage(packageName)
        }
        try {
            activity.startActivity(directIntent)
        } catch (_: ActivityNotFoundException) {
            startSystemChooser(activity, folderName, markdown)
        } catch (_: RuntimeException) {
            activity.toast(R.string.handoff_too_large)
        }
    }

    private fun startSystemChooser(activity: Activity, folderName: String, markdown: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = TXT_MIME_TYPE
            putExtra(Intent.EXTRA_TEXT, markdown)
            putExtra(Intent.EXTRA_SUBJECT, "[FlatSMS] $folderName")
        }
        val chooser = Intent.createChooser(shareIntent, activity.getString(R.string.choose_target_app)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            activity.startActivity(chooser)
        } catch (_: RuntimeException) {
            activity.toast(R.string.handoff_too_large)
        }
    }
}

/**
 * Manages the 5-second undo countdown when sensitive messages (OTP or login link) are moved into
 * a folder bound to external apps. Leaving the screen during countdown cancels cleanly so Android
 * 10+ background activity launch restrictions never silently drop the handoff.
 */
class SensitiveHandoffCountdown {
    private val handler = Handler(Looper.getMainLooper())
    private var dialog: AlertDialog? = null
    private var ticker: Runnable? = null
    private var activeRevert: (() -> Unit)? = null
    private var activeFinish: (() -> Unit)? = null

    fun start(
        activity: Activity,
        folder: Folder,
        allMessages: List<Message>,
        cleanMessages: List<Message>,
        sensitiveMessages: List<Message>,
        onReverted: () -> Unit,
        onFinished: () -> Unit,
    ) {
        cancel(revertedByLeave = true)
        val deadline = SystemClock.elapsedRealtime() + AgentHandoffHelper.COUNTDOWN_MS

        val revertSensitive = {
            ensureBackgroundThread {
                sensitiveMessages.forEach { activity.foldersDB.removeMessageFolder(it.id, it.isMMS) }
                activity.runOnUiThread {
                    refreshConversations()
                    onReverted()
                }
            }
        }
        activeRevert = {
            revertSensitive()
            if (cleanMessages.isNotEmpty() && !activity.isFinishing && !activity.isDestroyed) {
                activity.toast(R.string.sensitive_handoff_cancelled)
            }
        }
        activeFinish = onFinished

        val alert = activity.getAlertDialogBuilder()
            .setMessage(
                activity.getString(
                    R.string.sensitive_handoff_warning,
                    AgentHandoffHelper.COUNTDOWN_SECONDS
                )
            )
            .setNegativeButton(org.fossify.commons.R.string.undo) { _, _ ->
                clearState()
                revertSensitive()
                activity.toast(R.string.sensitive_handoff_cancelled)
                if (cleanMessages.isNotEmpty() && !activity.isFinishing && !activity.isDestroyed) {
                    AgentHandoffHelper.launchHandoff(activity, folder, cleanMessages, onFinished)
                } else {
                    onFinished()
                }
            }
            .setCancelable(false)
            .create()
        dialog = alert
        alert.show()

        val runnable = object : Runnable {
            override fun run() {
                if (dialog == null || activity.isFinishing || activity.isDestroyed) {
                    return
                }
                val remainingMs = deadline - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    clearState()
                    AgentHandoffHelper.launchHandoff(activity, folder, allMessages, onFinished)
                } else {
                    val secs = ((remainingMs + AgentHandoffHelper.MS_PER_SECOND - 1L) /
                        AgentHandoffHelper.MS_PER_SECOND).toInt().coerceAtLeast(1)
                    dialog?.setMessage(activity.getString(R.string.sensitive_handoff_warning, secs))
                    handler.postDelayed(this, AgentHandoffHelper.TICK_MS)
                }
            }
        }
        ticker = runnable
        handler.postDelayed(runnable, AgentHandoffHelper.TICK_MS)
    }

    /** Called from Activity.onStop / onUserLeaveHint: leaving during countdown equals cancel. */
    fun cancelOnLeave() {
        if (dialog != null) {
            cancel(revertedByLeave = true)
        }
    }

    private fun cancel(revertedByLeave: Boolean) {
        val revert = activeRevert
        val finish = activeFinish
        clearState()
        if (revertedByLeave) {
            revert?.invoke()
            finish?.invoke()
        }
    }

    private fun clearState() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
        activeRevert = null
        activeFinish = null
        runCatching { dialog?.dismiss() }
        dialog = null
    }
}
