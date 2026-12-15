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
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.helpers.AgentHandoffHelper
import org.fossify.messages.helpers.BottomSheetUiHelper
import org.fossify.messages.helpers.HandoffApp
import org.fossify.messages.helpers.SheetPalette
import org.fossify.messages.models.Folder

private data class AgentRowHolder(
    val packageName: String?,
    val container: LinearLayout,
    val radio: RadioButton,
)

/**
 * Material 3 / One UI single-select Bottom Sheet for binding at most one target app to a folder.
 * Displays real app icons loaded on a background thread, tonal selection highlight, an animated
 * collapsible "Other apps (N)" section, and a sticky Cancel / Save footer.
 */
class FolderAgentsDialog(
    private val activity: Activity,
    folder: Folder,
    private val callback: (selectedPackages: List<String>) -> Unit,
) {
    private var selectedPackage: String? = folder.targetAgentPackages().firstOrNull()
    private val rows = mutableListOf<AgentRowHolder>()
    private var dialog: BottomSheetDialog? = null

    init {
        ensureBackgroundThread {
            val allApps = AgentHandoffHelper.queryAvailableApps(activity)
            val installedPackages = allApps.map { it.packageName }.toSet()
            if (selectedPackage !in installedPackages) {
                selectedPackage = null
            }
            val assistants = allApps.filter { it.isAssistant }
            val others = allApps.filterNot { it.isAssistant }
            val hasSelectedOther = others.any { it.packageName == selectedPackage }

            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val palette = BottomSheetUiHelper.palette(activity)
                val root = buildSheetContent(
                    assistants = assistants,
                    others = others,
                    installedPackages = installedPackages,
                    expandOthersInitially = hasSelectedOther,
                    palette = palette
                )
                val sheet = BottomSheetUiHelper.createDialog(activity, root)
                dialog = sheet
                sheet.show()
            }
        }
    }

    private fun buildSheetContent(
        assistants: List<HandoffApp>,
        others: List<HandoffApp>,
        installedPackages: Set<String>,
        expandOthersInitially: Boolean,
        palette: SheetPalette,
    ): LinearLayout {
        val hPad = BottomSheetUiHelper.dp(activity, LIST_HORIZONTAL_PAD_DP)
        val maxListHeight = (activity.resources.displayMetrics.heightPixels * MAX_LIST_RATIO).toInt()

        val listBody = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                hPad,
                BottomSheetUiHelper.dp(activity, LIST_TOP_PAD_DP),
                hPad,
                BottomSheetUiHelper.dp(activity, LIST_BOTTOM_PAD_DP)
            )
            addView(buildOptionRow(null, activity.getString(R.string.no_target_agent), null, palette))
            addView(buildSectionHeader(activity.getString(R.string.digital_assistants), palette))

            if (assistants.isEmpty()) {
                addView(
                    TextView(activity).apply {
                        text = activity.getString(R.string.no_digital_assistants_found)
                        setTextColor(palette.textMuted)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, EMPTY_HINT_SP)
                        setPadding(
                            BottomSheetUiHelper.dp(activity, ROW_PAD_H_DP),
                            BottomSheetUiHelper.dp(activity, SECTION_TOP_PAD_DP),
                            BottomSheetUiHelper.dp(activity, ROW_PAD_H_DP),
                            BottomSheetUiHelper.dp(activity, SECTION_BOTTOM_PAD_DP)
                        )
                    }
                )
            } else {
                assistants.forEach { app ->
                    addView(buildOptionRow(app.packageName, app.label, app.icon, palette))
                }
            }

            if (others.isNotEmpty()) {
                addOthersSection(this, others, expandOthersInitially, palette)
            }
        }

        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            addView(listBody)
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
            addView(scroll)
            addView(buildFooter(installedPackages, palette))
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
                    text = activity.getString(R.string.folder_target_agents)
                    setTextColor(palette.textPrimary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
                    setTypeface(typeface, Typeface.BOLD)
                }
            )
            addView(
                TextView(activity).apply {
                    text = activity.getString(R.string.folder_target_agents_subtitle)
                    setTextColor(palette.textMuted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, SUBTITLE_SP)
                    maxLines = 2
                    setPadding(0, BottomSheetUiHelper.dp(activity, SUBTITLE_TOP_PAD_DP), 0, 0)
                }
            )
        }
    }

    private fun buildSectionHeader(title: String, palette: SheetPalette): TextView {
        val hPad = BottomSheetUiHelper.dp(activity, ROW_PAD_H_DP)
        return TextView(activity).apply {
            text = title
            setTextColor(palette.textMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, SECTION_TEXT_SP)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(
                hPad,
                BottomSheetUiHelper.dp(activity, SECTION_TOP_PAD_DP),
                hPad,
                BottomSheetUiHelper.dp(activity, SECTION_BOTTOM_PAD_DP)
            )
        }
    }

    private fun buildOptionRow(
        packageName: String?,
        label: String,
        icon: Drawable?,
        palette: SheetPalette,
    ): LinearLayout {
        val isSelected = selectedPackage == packageName
        val rowPadH = BottomSheetUiHelper.dp(activity, ROW_PAD_H_DP)
        val rowPadV = BottomSheetUiHelper.dp(activity, ROW_PAD_V_DP)

        val leadingView: View = if (icon != null) {
            BottomSheetUiHelper.roundedAppIconView(activity, APP_ICON_DP, APP_ICON_CORNER_DP, icon)
        } else {
            val badgePx = BottomSheetUiHelper.dp(activity, APP_ICON_DP)
            val glyphPx = BottomSheetUiHelper.dp(activity, OFFLINE_GLYPH_DP)
            FrameLayout(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(palette.badgeFill)
                }
                layoutParams = LinearLayout.LayoutParams(badgePx, badgePx)
                addView(
                    ImageView(activity).apply {
                        setImageDrawable(ContextCompat.getDrawable(activity, R.drawable.ic_inbox_vector))
                        setColorFilter(palette.textMuted)
                        layoutParams = FrameLayout.LayoutParams(glyphPx, glyphPx, Gravity.CENTER)
                    }
                )
            }
        }

        val labelView = TextView(activity).apply {
            text = label
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, ROW_LABEL_SP)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = BottomSheetUiHelper.dp(activity, LABEL_MARGIN_START_DP)
                marginEnd = BottomSheetUiHelper.dp(activity, LABEL_MARGIN_END_DP)
            }
        }

        val radio = RadioButton(activity).apply {
            isChecked = isSelected
            isClickable = false
            isFocusable = false
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = BottomSheetUiHelper.dp(activity, ROW_MIN_HEIGHT_DP)
            setPadding(rowPadH, rowPadV, rowPadH, rowPadV)
            background = rowBackground(isSelected, palette)
            addView(leadingView)
            addView(labelView)
            addView(radio)
            setOnClickListener { selectPackage(packageName, palette) }
        }

        rows.add(AgentRowHolder(packageName, row, radio))
        return row
    }

    private fun addOthersSection(
        parent: LinearLayout,
        others: List<HandoffApp>,
        expandInitially: Boolean,
        palette: SheetPalette,
    ) {
        val divider = View(activity).apply {
            setBackgroundColor(palette.divider)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                BottomSheetUiHelper.dp(activity, 1)
            ).apply {
                topMargin = BottomSheetUiHelper.dp(activity, DIVIDER_TOP_MARGIN_DP)
            }
        }

        val othersContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (expandInitially) View.VISIBLE else View.GONE
            others.forEach { app ->
                addView(buildOptionRow(app.packageName, app.label, app.icon, palette))
            }
        }

        val chevron = ImageView(activity).apply {
            setImageDrawable(ContextCompat.getDrawable(activity, R.drawable.ic_expand_down))
            setColorFilter(palette.textMuted)
            rotation = if (expandInitially) CHEVRON_EXPANDED_DEG else 0f
            val size = BottomSheetUiHelper.dp(activity, CHEVRON_SIZE_DP)
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

        val toggleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = BottomSheetUiHelper.dp(activity, TOGGLE_ROW_HEIGHT_DP)
            val hPad = BottomSheetUiHelper.dp(activity, ROW_PAD_H_DP)
            setPadding(hPad, 0, hPad, 0)
            background = BottomSheetUiHelper.roundedRipple(activity, Color.TRANSPARENT, palette.ripple, ROW_RADIUS_DP)
            addView(
                TextView(activity).apply {
                    text = activity.getString(R.string.other_apps_count, others.size)
                    setTextColor(palette.textMuted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, OTHER_HEADER_SP)
                    setTypeface(typeface, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
            addView(chevron)
            setOnClickListener {
                val expand = othersContainer.visibility != View.VISIBLE
                othersContainer.visibility = if (expand) View.VISIBLE else View.GONE
                chevron.animate()
                    .rotation(if (expand) CHEVRON_EXPANDED_DEG else 0f)
                    .setDuration(CHEVRON_ANIM_MS)
                    .start()
            }
        }

        parent.addView(divider)
        parent.addView(toggleRow)
        parent.addView(othersContainer)
    }

    private fun buildFooter(installedPackages: Set<String>, palette: SheetPalette): LinearLayout {
        val hPad = BottomSheetUiHelper.dp(activity, FOOTER_HORIZONTAL_PAD_DP)
        val btnHeight = BottomSheetUiHelper.dp(activity, FOOTER_BUTTON_HEIGHT_DP)
        val gap = BottomSheetUiHelper.dp(activity, FOOTER_GAP_DP)

        val cancelBtn = TextView(activity).apply {
            text = activity.getString(org.fossify.commons.R.string.cancel)
            gravity = Gravity.CENTER
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, FOOTER_TEXT_SP)
            setTypeface(typeface, Typeface.BOLD)
            background = BottomSheetUiHelper.roundedRipple(
                activity,
                palette.badgeFill,
                palette.ripple,
                FOOTER_RADIUS_DP
            )
            layoutParams = LinearLayout.LayoutParams(0, btnHeight, 1f).apply {
                marginEnd = gap / 2
            }
            setOnClickListener { dialog?.dismiss() }
        }

        val saveBtn = TextView(activity).apply {
            text = activity.getString(org.fossify.commons.R.string.save)
            gravity = Gravity.CENTER
            setTextColor(palette.primary.getContrastColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, FOOTER_TEXT_SP)
            setTypeface(typeface, Typeface.BOLD)
            background = BottomSheetUiHelper.roundedRipple(
                activity,
                palette.primary,
                palette.ripple,
                FOOTER_RADIUS_DP
            )
            layoutParams = LinearLayout.LayoutParams(0, btnHeight, 1f).apply {
                marginStart = gap / 2
            }
            setOnClickListener {
                val chosen = selectedPackage?.takeIf { it in installedPackages }
                dialog?.dismiss()
                callback(listOfNotNull(chosen))
            }
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(hPad, BottomSheetUiHelper.dp(activity, FOOTER_TOP_PAD_DP), hPad, 0)
            addView(cancelBtn)
            addView(saveBtn)
        }
    }

    private fun selectPackage(packageName: String?, palette: SheetPalette) {
        selectedPackage = packageName
        rows.forEach { holder ->
            val selected = holder.packageName == packageName
            holder.radio.isChecked = selected
            holder.container.background = rowBackground(selected, palette)
        }
    }

    private fun rowBackground(selected: Boolean, palette: SheetPalette): Drawable {
        val fill = if (selected) palette.selectedFill else Color.TRANSPARENT
        return BottomSheetUiHelper.roundedRipple(activity, fill, palette.ripple, ROW_RADIUS_DP)
    }

    companion object {
        private const val MAX_LIST_RATIO = 0.56f
        private const val LIST_HORIZONTAL_PAD_DP = 12
        private const val LIST_TOP_PAD_DP = 4
        private const val LIST_BOTTOM_PAD_DP = 8
        private const val HEADER_HORIZONTAL_PAD_DP = 20
        private const val HEADER_TOP_PAD_DP = 4
        private const val HEADER_BOTTOM_PAD_DP = 12
        private const val SUBTITLE_TOP_PAD_DP = 4
        private const val TITLE_SP = 18f
        private const val SUBTITLE_SP = 13f
        private const val SECTION_TEXT_SP = 12f
        private const val SECTION_TOP_PAD_DP = 12
        private const val SECTION_BOTTOM_PAD_DP = 6
        private const val EMPTY_HINT_SP = 13f
        private const val ROW_MIN_HEIGHT_DP = 56
        private const val ROW_PAD_H_DP = 12
        private const val ROW_PAD_V_DP = 8
        private const val ROW_RADIUS_DP = 16f
        private const val APP_ICON_DP = 32
        private const val APP_ICON_CORNER_DP = 8f
        private const val OFFLINE_GLYPH_DP = 18
        private const val ROW_LABEL_SP = 15f
        private const val LABEL_MARGIN_START_DP = 14
        private const val LABEL_MARGIN_END_DP = 8
        private const val DIVIDER_TOP_MARGIN_DP = 8
        private const val TOGGLE_ROW_HEIGHT_DP = 48
        private const val OTHER_HEADER_SP = 13f
        private const val CHEVRON_SIZE_DP = 20
        private const val CHEVRON_EXPANDED_DEG = 180f
        private const val CHEVRON_ANIM_MS = 180L
        private const val FOOTER_HORIZONTAL_PAD_DP = 16
        private const val FOOTER_TOP_PAD_DP = 12
        private const val FOOTER_BUTTON_HEIGHT_DP = 48
        private const val FOOTER_GAP_DP = 12
        private const val FOOTER_RADIUS_DP = 24f
        private const val FOOTER_TEXT_SP = 15f
    }
}
