package org.fossify.messages.helpers

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
    val icon: Drawable? = null,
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
            val label = resolveAppLabel(context, pkg) ?: info.loadLabel(pm).toString().ifBlank { pkg }
            val icon = resolveAppIcon(context, pkg) ?: runCatching { info.loadIcon(pm) }.getOrNull()
            seen[pkg] = HandoffApp(
                packageName = pkg,
                label = label,
                isAssistant = pkg in assistantPackages,
                icon = icon
            )
        }

        return seen.values.sortedWith(
            compareByDescending<HandoffApp> { it.isAssistant }.thenBy { it.label.lowercase() }
        )
    }

    fun resolveAppLabel(context: Context, packageName: String): String? {
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString().ifBlank { null }
        }.getOrNull()
    }

    fun resolveAppIcon(context: Context, packageName: String): Drawable? {
        return runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull()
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
            val targetLabel = targetFolder?.targetAgentPackages()?.firstOrNull()?.let {
                resolveAppLabel(activity, it)
            }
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
                        targetAppLabel = targetLabel,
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
 * High-opacity frosted capsule floating bar for the 5-second sensitive-SMS undo countdown.
 * Anchored at the bottom above navigation bars, with a warm amber indicator, tabular countdown
 * text, high-contrast Undo pill, and an animated 2.5dp bottom progress bar.
 */
class SensitiveHandoffCountdown {
    private val handler = Handler(Looper.getMainLooper())
    private var barView: View? = null
    private var messageView: TextView? = null
    private var progressAnimator: ObjectAnimator? = null
    private var ticker: Runnable? = null
    private var activeRevert: (() -> Unit)? = null
    private var activeFinish: (() -> Unit)? = null

    fun start(
        activity: Activity,
        folder: Folder,
        targetAppLabel: String?,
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
            animateOutAndClear {
                revertSensitive()
                activity.toast(R.string.sensitive_handoff_cancelled)
                if (cleanMessages.isNotEmpty() && !activity.isFinishing && !activity.isDestroyed) {
                    AgentHandoffHelper.launchHandoff(activity, folder, cleanMessages, onFinished)
                } else {
                    onFinished()
                }
            }
        }

        showFloatingPill(activity, targetAppLabel, onUndo)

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
                    messageView?.text = formatCountdown(activity, secs, targetAppLabel)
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

    private fun formatCountdown(activity: Activity, seconds: Int, targetAppLabel: String?): String {
        return if (!targetAppLabel.isNullOrBlank()) {
            activity.getString(R.string.sensitive_handoff_warning_target, seconds, targetAppLabel)
        } else {
            activity.getString(R.string.sensitive_handoff_warning, seconds)
        }
    }

    private fun showFloatingPill(activity: Activity, targetAppLabel: String?, onUndo: () -> Unit) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val cornerPx = BottomSheetUiHelper.dpF(activity, PILL_CORNER_DP)
        val hMargin = BottomSheetUiHelper.dp(activity, PILL_HORIZONTAL_MARGIN_DP)
        val baseBottom = BottomSheetUiHelper.dp(activity, PILL_BOTTOM_MARGIN_DP)

        val dot = View(activity).apply {
            val dotPx = BottomSheetUiHelper.dp(activity, AMBER_DOT_DP)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(AMBER_COLOR)
            }
            layoutParams = LinearLayout.LayoutParams(dotPx, dotPx).apply {
                marginEnd = BottomSheetUiHelper.dp(activity, DOT_MARGIN_END_DP)
            }
        }

        val textView = TextView(activity).apply {
            text = formatCountdown(activity, AgentHandoffHelper.COUNTDOWN_SECONDS, targetAppLabel)
            setTextColor(PILL_TEXT_COLOR)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, PILL_TEXT_SP)
            fontFeatureSettings = "tnum"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val undoButton = buildUndoPill(activity, onUndo)

        val contentRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = BottomSheetUiHelper.dp(activity, PILL_MIN_HEIGHT_DP)
            setPadding(
                BottomSheetUiHelper.dp(activity, PILL_PAD_START_DP),
                BottomSheetUiHelper.dp(activity, PILL_PAD_V_DP),
                BottomSheetUiHelper.dp(activity, PILL_PAD_END_DP),
                BottomSheetUiHelper.dp(activity, PILL_PAD_V_DP)
            )
            addView(dot)
            addView(textView)
            addView(undoButton)
            post { expandTouchTarget(this, undoButton, BottomSheetUiHelper.dp(activity, MIN_TOUCH_DP)) }
        }

        val progressBar = buildBottomProgressBar(activity)

        val pill = FrameLayout(activity).apply {
            elevation = BottomSheetUiHelper.dpF(activity, PILL_ELEVATION_DP)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                }
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerPx
                setColor(PILL_BG_COLOR)
                setStroke(BottomSheetUiHelper.dp(activity, 1), PILL_STROKE_COLOR)
            }
            addView(contentRow, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(progressBar.first, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                BottomSheetUiHelper.dpF(activity, PROGRESS_HEIGHT_DP).toInt().coerceAtLeast(2),
                Gravity.BOTTOM
            ))
        }

        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            leftMargin = hMargin
            rightMargin = hMargin
            bottomMargin = baseBottom
        }

        ViewCompat.setOnApplyWindowInsetsListener(pill) { view, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val lp = view.layoutParams as? FrameLayout.LayoutParams
            if (lp != null) {
                lp.bottomMargin = baseBottom + navBottom
                view.layoutParams = lp
            }
            insets
        }

        barView = pill
        messageView = textView
        root.addView(pill, params)
        ViewCompat.requestApplyInsets(pill)

        pill.alpha = 0f
        pill.translationY = BottomSheetUiHelper.dpF(activity, ENTER_TRANSLATION_DP)
        pill.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(ENTER_ANIM_MS)
            .setInterpolator(DecelerateInterpolator())
            .start()

        val fillView = progressBar.second
        fillView.pivotX = 0f
        progressAnimator = ObjectAnimator.ofFloat(fillView, View.SCALE_X, 1f, 0f).apply {
            duration = AgentHandoffHelper.COUNTDOWN_MS
            interpolator = LinearInterpolator()
            start()
        }
    }

    private fun buildUndoPill(activity: Activity, onUndo: () -> Unit): TextView {
        val hPad = BottomSheetUiHelper.dp(activity, UNDO_PAD_H_DP)
        val heightPx = BottomSheetUiHelper.dp(activity, UNDO_HEIGHT_DP)
        return TextView(activity).apply {
            text = activity.getString(org.fossify.commons.R.string.undo)
            gravity = Gravity.CENTER
            setTextColor(UNDO_TEXT_COLOR)
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, UNDO_TEXT_SP)
            setPadding(hPad, 0, hPad, 0)
            background = BottomSheetUiHelper.roundedRipple(
                activity,
                UNDO_BG_COLOR,
                UNDO_RIPPLE_COLOR,
                UNDO_RADIUS_DP
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                heightPx
            ).apply {
                marginStart = BottomSheetUiHelper.dp(activity, UNDO_MARGIN_START_DP)
            }
            setOnClickListener { onUndo() }
        }
    }

    private fun buildBottomProgressBar(activity: Activity): Pair<FrameLayout, View> {
        val fill = View(activity).apply {
            setBackgroundColor(AMBER_COLOR)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val track = FrameLayout(activity).apply {
            setBackgroundColor(PROGRESS_TRACK_COLOR)
            addView(fill)
        }
        return track to fill
    }

    private fun expandTouchTarget(parent: View, child: View, minSizePx: Int) {
        val hitRect = Rect()
        child.getHitRect(hitRect)
        val extraX = ((minSizePx - hitRect.width()) / 2).coerceAtLeast(0)
        val extraY = ((minSizePx - hitRect.height()) / 2).coerceAtLeast(0)
        hitRect.inset(-extraX, -extraY)
        parent.touchDelegate = TouchDelegate(hitRect, child)
    }

    private fun animateOutAndClear(onEnd: () -> Unit) {
        val view = barView
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
        progressAnimator?.cancel()
        progressAnimator = null
        activeRevert = null
        activeFinish = null

        if (view == null) {
            onEnd()
            return
        }
        barView = null
        messageView = null
        view.animate()
            .alpha(0f)
            .translationY(BottomSheetUiHelper.dpF(view.context, EXIT_TRANSLATION_DP))
            .setDuration(EXIT_ANIM_MS)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    (view.parent as? ViewGroup)?.removeView(view)
                    onEnd()
                }
            })
            .start()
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
        progressAnimator?.cancel()
        progressAnimator = null
        activeRevert = null
        activeFinish = null
        barView?.let { view ->
            view.animate().cancel()
            (view.parent as? ViewGroup)?.removeView(view)
        }
        barView = null
        messageView = null
    }

    companion object {
        private const val PILL_BG_COLOR = 0xEB1E1F22.toInt()
        private const val PILL_STROKE_COLOR = 0x22FFFFFF
        private const val PILL_TEXT_COLOR = 0xFFF5F5F7.toInt()
        private const val AMBER_COLOR = 0xFFFFB74D.toInt()
        private const val PROGRESS_TRACK_COLOR = 0x1AFFFFFF
        private const val UNDO_BG_COLOR = 0x29FFB74D
        private const val UNDO_RIPPLE_COLOR = 0x44FFB74D
        private const val UNDO_TEXT_COLOR = 0xFFFFD180.toInt()
        private const val PILL_CORNER_DP = 22f
        private const val PILL_ELEVATION_DP = 8f
        private const val PILL_HORIZONTAL_MARGIN_DP = 16
        private const val PILL_BOTTOM_MARGIN_DP = 20
        private const val PILL_MIN_HEIGHT_DP = 52
        private const val PILL_PAD_START_DP = 16
        private const val PILL_PAD_END_DP = 10
        private const val PILL_PAD_V_DP = 8
        private const val PILL_TEXT_SP = 14f
        private const val AMBER_DOT_DP = 8
        private const val DOT_MARGIN_END_DP = 10
        private const val UNDO_HEIGHT_DP = 34
        private const val UNDO_PAD_H_DP = 14
        private const val UNDO_RADIUS_DP = 17f
        private const val UNDO_TEXT_SP = 13f
        private const val UNDO_MARGIN_START_DP = 10
        private const val MIN_TOUCH_DP = 48
        private const val PROGRESS_HEIGHT_DP = 2.5f
        private const val ENTER_TRANSLATION_DP = 16f
        private const val EXIT_TRANSLATION_DP = 12f
        private const val ENTER_ANIM_MS = 180L
        private const val EXIT_ANIM_MS = 140L
    }
}
