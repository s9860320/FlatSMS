package org.fossify.messages.helpers

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fossify.commons.extensions.getProperPrimaryColor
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
     * to the folder's bound target app. Used by drag-drop, multi-select menu, and notification picker.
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

                dispatchToTarget(activity, folder, markdown, onFinished)
            }
        }
    }

    private fun dispatchToTarget(
        activity: Activity,
        folder: Folder,
        markdown: String,
        onFinished: () -> Unit,
    ) {
        val targetPackage = folder.targetAgentPackages().firstOrNull()
        if (targetPackage != null) {
            startDirectOrFallback(activity, targetPackage, folder.name, markdown)
        } else {
            startSystemChooser(activity, folder.name, markdown)
        }
        onFinished()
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
 * a folder bound to an external app. Renders as a translucent single-line bottom floating bar
 * with a compact Undo button on the right so it never blocks the foreground UI.
 */
class SensitiveHandoffCountdown {
    private val handler = Handler(Looper.getMainLooper())
    private var barView: View? = null
    private var messageView: TextView? = null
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

        val onUndo = {
            clearState()
            revertSensitive()
            activity.toast(R.string.sensitive_handoff_cancelled)
            if (cleanMessages.isNotEmpty() && !activity.isFinishing && !activity.isDestroyed) {
                AgentHandoffHelper.launchHandoff(activity, folder, cleanMessages, onFinished)
            } else {
                onFinished()
            }
        }

        showFloatingBar(activity, onUndo)

        val runnable = object : Runnable {
            override fun run() {
                if (barView == null || activity.isFinishing || activity.isDestroyed) {
                    return
                }
                val remainingMs = deadline - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    clearState()
                    AgentHandoffHelper.launchHandoff(activity, folder, allMessages, onFinished)
                } else {
                    val secs = ((remainingMs + AgentHandoffHelper.MS_PER_SECOND - 1L) /
                        AgentHandoffHelper.MS_PER_SECOND).toInt().coerceAtLeast(1)
                    messageView?.text = activity.getString(R.string.sensitive_handoff_warning, secs)
                    handler.postDelayed(this, AgentHandoffHelper.TICK_MS)
                }
            }
        }
        ticker = runnable
        handler.postDelayed(runnable, AgentHandoffHelper.TICK_MS)
    }

    /** Called from Activity.onStop: leaving during countdown equals cancel. */
    fun cancelOnLeave() {
        if (barView != null) {
            cancel(revertedByLeave = true)
        }
    }

    private fun showFloatingBar(activity: Activity, onUndo: () -> Unit) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val density = activity.resources.displayMetrics.density
        val hMargin = (BAR_HORIZONTAL_MARGIN_DP * density).toInt()
        val baseBottomMargin = (BAR_BOTTOM_MARGIN_DP * density).toInt()
        val hPad = (BAR_HORIZONTAL_PADDING_DP * density).toInt()
        val vPad = (BAR_VERTICAL_PADDING_DP * density).toInt()
        val btnHPad = (BUTTON_HORIZONTAL_PADDING_DP * density).toInt()
        val btnVPad = (BUTTON_VERTICAL_PADDING_DP * density).toInt()
        val btnMarginStart = (BUTTON_MARGIN_START_DP * density).toInt()

        val textView = TextView(activity).apply {
            text = activity.getString(
                R.string.sensitive_handoff_warning,
                AgentHandoffHelper.COUNTDOWN_SECONDS
            )
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, BAR_TEXT_SP)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val undoButton = TextView(activity).apply {
            text = activity.getString(org.fossify.commons.R.string.undo)
            setTextColor(activity.getProperPrimaryColor())
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, BUTTON_TEXT_SP)
            setPadding(btnHPad, btnVPad, btnHPad, btnVPad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = BUTTON_CORNER_RADIUS_DP * density
                setColor(BUTTON_BG_COLOR)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = btnMarginStart
            }
            setOnClickListener { onUndo() }
        }

        val bar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(hPad, vPad, hPad, vPad)
            elevation = BAR_ELEVATION_DP * density
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = BAR_CORNER_RADIUS_DP * density
                setColor(BAR_BG_COLOR)
            }
            addView(textView)
            addView(undoButton)
        }

        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            leftMargin = hMargin
            rightMargin = hMargin
            bottomMargin = baseBottomMargin
        }

        ViewCompat.setOnApplyWindowInsetsListener(bar) { view, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val lp = view.layoutParams as? FrameLayout.LayoutParams
            if (lp != null) {
                lp.bottomMargin = baseBottomMargin + navBottom
                view.layoutParams = lp
            }
            insets
        }

        barView = bar
        messageView = textView
        root.addView(bar, params)
        ViewCompat.requestApplyInsets(bar)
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
        barView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
        }
        barView = null
        messageView = null
    }

    companion object {
        private const val BAR_BG_COLOR = 0xCC1C1C1E.toInt()
        private const val BUTTON_BG_COLOR = 0x26FFFFFF
        private const val BAR_CORNER_RADIUS_DP = 16f
        private const val BUTTON_CORNER_RADIUS_DP = 10f
        private const val BAR_ELEVATION_DP = 6f
        private const val BAR_HORIZONTAL_MARGIN_DP = 16
        private const val BAR_BOTTOM_MARGIN_DP = 16
        private const val BAR_HORIZONTAL_PADDING_DP = 16
        private const val BAR_VERTICAL_PADDING_DP = 10
        private const val BUTTON_HORIZONTAL_PADDING_DP = 12
        private const val BUTTON_VERTICAL_PADDING_DP = 6
        private const val BUTTON_MARGIN_START_DP = 12
        private const val BAR_TEXT_SP = 14f
        private const val BUTTON_TEXT_SP = 13f
    }
}
