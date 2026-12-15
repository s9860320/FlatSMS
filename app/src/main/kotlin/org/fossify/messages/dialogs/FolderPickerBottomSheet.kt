package org.fossify.messages.dialogs

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.extensions.foldersDB
import org.fossify.messages.helpers.AgentHandoffHelper
import org.fossify.messages.helpers.BottomSheetUiHelper
import org.fossify.messages.helpers.SheetPalette
import org.fossify.messages.models.Folder

private data class FolderDisplayItem(
    val folder: Folder,
    val boundAppLabel: String?,
    val boundAppIcon: Drawable?,
)

/**
 * Material 3 / One UI rounded Bottom Sheet for moving SMS into a folder.
 * Shared by both QuickFolderPickerActivity (notification Classify) and InboxAdapter (in-app move).
 */
class FolderPickerBottomSheet(
    private val activity: Activity,
    private val subtitle: String?,
    private val includeInbox: Boolean,
    private val onSelectFolder: (folderId: Long) -> Unit,
    private val onCreateNewFolder: () -> Unit,
    private val onCancel: () -> Unit = {},
) {
    private var dialog: BottomSheetDialog? = null
    private var dismissed = false

    fun show() {
        ensureBackgroundThread {
            val folders = activity.foldersDB.getFolders()
            val items = folders.map { folder ->
                val pkg = folder.targetAgentPackages().firstOrNull()
                val label = pkg?.let { AgentHandoffHelper.resolveAppLabel(activity, it) }
                val icon = pkg?.let { AgentHandoffHelper.resolveAppIcon(activity, it) }
                FolderDisplayItem(folder, label, icon)
            }
            activity.runOnUiThread {
                if (dismissed || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val palette = BottomSheetUiHelper.palette(activity)
                val root = buildSheetContent(items, palette)
                val sheet = BottomSheetUiHelper.createDialog(activity, root, onCancel)
                dialog = sheet
                sheet.show()
            }
        }
    }

    fun dismiss() {
        dismissed = true
        runCatching { dialog?.dismiss() }
        dialog = null
    }

    private fun buildSheetContent(items: List<FolderDisplayItem>, palette: SheetPalette): LinearLayout {
        val hPad = BottomSheetUiHelper.dp(activity, HORIZONTAL_PADDING_DP)
        val maxListHeight = (activity.resources.displayMetrics.heightPixels * MAX_LIST_RATIO).toInt()

        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(hPad, BottomSheetUiHelper.dp(activity, LIST_TOP_PAD_DP), hPad, 0)
            if (includeInbox) {
                addView(buildInboxRow(palette))
            }
            items.forEach { item ->
                addView(buildFolderRow(item, palette))
            }
        }

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            addView(listContainer)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
                if (bottom - top > maxListHeight) {
                    v.layoutParams = v.layoutParams.apply { height = maxListHeight }
                }
            }
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = BottomSheetUiHelper.sheetSurfaceBackground(activity, palette)
            addView(BottomSheetUiHelper.dragHandle(activity, palette))
            addView(buildHeader(palette))
            addView(buildHairline(palette))
            addView(scroll)
            addView(buildCreateFolderCta(palette))
            BottomSheetUiHelper.applyNavBarBottomPadding(this)
        }
    }

    private fun buildHeader(palette: SheetPalette): LinearLayout {
        val hPad = BottomSheetUiHelper.dp(activity, HEADER_HORIZONTAL_PAD_DP)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                hPad,
                BottomSheetUiHelper.dp(activity, HEADER_TOP_PAD_DP),
                hPad,
                BottomSheetUiHelper.dp(activity, HEADER_BOTTOM_PAD_DP)
            )
            addView(
                TextView(activity).apply {
                    text = activity.getString(R.string.move_to_folder)
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            if (!subtitle.isNullOrBlank()) {
                addView(
                    TextView(activity).apply {
                        text = subtitle
                        setTextColor(palette.textMuted)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, SUBTITLE_SP)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, BottomSheetUiHelper.dp(activity, SUBTITLE_TOP_PAD_DP), 0, 0)
                    }
                )
            }
        }
    }

    private fun buildHairline(palette: SheetPalette): View {
        return View(activity).apply {
            setBackgroundColor(palette.divider)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                BottomSheetUiHelper.dp(activity, 1)
            )
        }
    }

    private fun buildInboxRow(palette: SheetPalette): LinearLayout {
        return buildRowShell(
            palette = palette,
            leadingIconRes = R.drawable.ic_inbox_vector,
            title = activity.getString(R.string.inbox),
            caption = activity.getString(R.string.folder_local_only_caption),
            trailingIcon = null
        ) {
            dismiss()
            onSelectFolder(Folder.INBOX_ID)
        }
    }

    private fun buildFolderRow(item: FolderDisplayItem, palette: SheetPalette): LinearLayout {
        val caption = if (item.boundAppLabel != null) {
            activity.getString(R.string.folder_auto_handoff_caption, item.boundAppLabel)
        } else {
            activity.getString(R.string.folder_local_only_caption)
        }
        return buildRowShell(
            palette = palette,
            leadingIconRes = org.fossify.commons.R.drawable.ic_folder_vector,
            title = item.folder.name,
            caption = caption,
            trailingIcon = item.boundAppIcon
        ) {
            dismiss()
            onSelectFolder(item.folder.id)
        }
    }

    private fun buildRowShell(
        palette: SheetPalette,
        leadingIconRes: Int,
        title: String,
        caption: String,
        trailingIcon: Drawable?,
        onClick: () -> Unit,
    ): LinearLayout {
        val rowPadH = BottomSheetUiHelper.dp(activity, ROW_PAD_H_DP)
        val rowPadV = BottomSheetUiHelper.dp(activity, ROW_PAD_V_DP)
        val badgeSize = BottomSheetUiHelper.dp(activity, BADGE_SIZE_DP)
        val iconSize = BottomSheetUiHelper.dp(activity, BADGE_ICON_DP)

        val badge = FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = BottomSheetUiHelper.dpF(activity, BADGE_CORNER_DP)
                setColor(palette.badgeFill)
            }
            layoutParams = LinearLayout.LayoutParams(badgeSize, badgeSize)
            addView(
                ImageView(activity).apply {
                    setImageDrawable(ContextCompat.getDrawable(activity, leadingIconRes))
                    setColorFilter(palette.primary)
                    layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
                }
            )
        }

        val textCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = BottomSheetUiHelper.dp(activity, TEXT_MARGIN_START_DP)
                marginEnd = BottomSheetUiHelper.dp(activity, TEXT_MARGIN_END_DP)
            }
            addView(
                TextView(activity).apply {
                    text = title
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_TITLE_SP)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
            )
            addView(
                TextView(activity).apply {
                    text = caption
                    setTextColor(palette.textMuted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_CAPTION_SP)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
            )
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = BottomSheetUiHelper.dp(activity, ROW_MIN_HEIGHT_DP)
            setPadding(rowPadH, rowPadV, rowPadH, rowPadV)
            background = BottomSheetUiHelper.roundedRipple(activity, Color.TRANSPARENT, palette.ripple, ROW_RADIUS_DP)
            addView(badge)
            addView(textCol)
            if (trailingIcon != null) {
                addView(buildTrailingAppPill(trailingIcon, palette))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buildTrailingAppPill(icon: Drawable, palette: SheetPalette): FrameLayout {
        val pillSize = BottomSheetUiHelper.dp(activity, TRAILING_PILL_DP)
        return FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(palette.badgeFill)
            }
            layoutParams = LinearLayout.LayoutParams(pillSize, pillSize)
            addView(
                BottomSheetUiHelper.roundedAppIconView(
                    context = activity,
                    sizeDp = TRAILING_ICON_DP,
                    cornerDp = TRAILING_ICON_CORNER_DP,
                    icon = icon
                ).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        BottomSheetUiHelper.dp(activity, TRAILING_ICON_DP),
                        BottomSheetUiHelper.dp(activity, TRAILING_ICON_DP),
                        Gravity.CENTER
                    )
                }
            )
        }
    }

    private fun buildCreateFolderCta(palette: SheetPalette): TextView {
        val hMargin = BottomSheetUiHelper.dp(activity, CTA_MARGIN_H_DP)
        return TextView(activity).apply {
            text = "+ ${activity.getString(org.fossify.commons.R.string.create_new_folder)}"
            gravity = Gravity.CENTER
            setTextColor(palette.primary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, CTA_TEXT_SP)
            setTypeface(typeface, Typeface.BOLD)
            background = BottomSheetUiHelper.roundedRipple(
                activity,
                palette.selectedFill,
                palette.ripple,
                CTA_RADIUS_DP
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                BottomSheetUiHelper.dp(activity, CTA_HEIGHT_DP)
            ).apply {
                leftMargin = hMargin
                rightMargin = hMargin
                topMargin = BottomSheetUiHelper.dp(activity, CTA_TOP_MARGIN_DP)
            }
            setOnClickListener {
                dismiss()
                onCreateNewFolder()
            }
        }
    }

    companion object {
        private const val MAX_LIST_RATIO = 0.55f
        private const val HORIZONTAL_PADDING_DP = 12
        private const val LIST_TOP_PAD_DP = 6
        private const val HEADER_HORIZONTAL_PAD_DP = 20
        private const val HEADER_TOP_PAD_DP = 4
        private const val HEADER_BOTTOM_PAD_DP = 14
        private const val SUBTITLE_TOP_PAD_DP = 4
        private const val TITLE_SP = 18f
        private const val SUBTITLE_SP = 13f
        private const val ROW_MIN_HEIGHT_DP = 56
        private const val ROW_PAD_H_DP = 12
        private const val ROW_PAD_V_DP = 8
        private const val ROW_RADIUS_DP = 16f
        private const val BADGE_SIZE_DP = 38
        private const val BADGE_ICON_DP = 20
        private const val BADGE_CORNER_DP = 12f
        private const val TEXT_MARGIN_START_DP = 14
        private const val TEXT_MARGIN_END_DP = 10
        private const val ROW_TITLE_SP = 16f
        private const val ROW_CAPTION_SP = 12f
        private const val TRAILING_PILL_DP = 32
        private const val TRAILING_ICON_DP = 22
        private const val TRAILING_ICON_CORNER_DP = 6f
        private const val CTA_HEIGHT_DP = 48
        private const val CTA_RADIUS_DP = 24f
        private const val CTA_MARGIN_H_DP = 16
        private const val CTA_TOP_MARGIN_DP = 12
        private const val CTA_TEXT_SP = 15f
    }
}
