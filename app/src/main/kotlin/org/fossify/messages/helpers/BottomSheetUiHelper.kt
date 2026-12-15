package org.fossify.messages.helpers

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor

internal data class SheetPalette(
    val surface: Int,
    val border: Int,
    val textPrimary: Int,
    val textMuted: Int,
    val primary: Int,
    val selectedFill: Int,
    val badgeFill: Int,
    val ripple: Int,
    val divider: Int,
    val isDark: Boolean,
)

internal object BottomSheetUiHelper {
    private const val SHEET_RADIUS_DP = 28f
    private const val HANDLE_WIDTH_DP = 36
    private const val HANDLE_HEIGHT_DP = 4
    private const val HANDLE_TOP_MARGIN_DP = 10
    private const val HANDLE_BOTTOM_MARGIN_DP = 8
    private const val HANDLE_ALPHA = 72
    private const val MUTED_TEXT_ALPHA = 166
    private const val SELECTED_FILL_ALPHA = 36
    private const val DARK_BORDER_COLOR = 0x14FFFFFF
    private const val LIGHT_BORDER_COLOR = 0x14000000
    private const val DARK_BADGE_FILL = 0x14FFFFFF
    private const val LIGHT_BADGE_FILL = 0x0F000000
    private const val DARK_RIPPLE_COLOR = 0x22FFFFFF
    private const val LIGHT_RIPPLE_COLOR = 0x18000000
    private const val DARK_DIVIDER_COLOR = 0x1AFFFFFF
    private const val LIGHT_DIVIDER_COLOR = 0x14000000
    private const val DARK_SHEET_SURFACE = 0xFF1C1D20.toInt()
    private const val LIGHT_SHEET_SURFACE = 0xFFF8F9FA.toInt()
    private const val LUMINANCE_THRESHOLD = 0.5
    private const val SHEET_DIM_AMOUNT = 0.45f
    private const val HAIRLINE_DP = 1
    private const val NAV_BREATHING_DP = 16

    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun dpF(context: Context, value: Float): Float {
        return value * context.resources.displayMetrics.density
    }

    fun palette(activity: Activity): SheetPalette {
        val bg = activity.getProperBackgroundColor()
        val isDark = ColorUtils.calculateLuminance(bg) < LUMINANCE_THRESHOLD
        val surface = when {
            isDark && bg == Color.BLACK -> 0xFF141518.toInt()
            isDark -> DARK_SHEET_SURFACE
            else -> LIGHT_SHEET_SURFACE
        }
        val text = activity.getProperTextColor()
        val primary = activity.getProperPrimaryColor()
        return SheetPalette(
            surface = surface,
            border = if (isDark) DARK_BORDER_COLOR else LIGHT_BORDER_COLOR,
            textPrimary = text,
            textMuted = ColorUtils.setAlphaComponent(text, MUTED_TEXT_ALPHA),
            primary = primary,
            selectedFill = ColorUtils.setAlphaComponent(primary, SELECTED_FILL_ALPHA),
            badgeFill = if (isDark) DARK_BADGE_FILL else LIGHT_BADGE_FILL,
            ripple = if (isDark) DARK_RIPPLE_COLOR else LIGHT_RIPPLE_COLOR,
            divider = if (isDark) DARK_DIVIDER_COLOR else LIGHT_DIVIDER_COLOR,
            isDark = isDark
        )
    }

    fun createDialog(activity: Activity, content: View, onCancel: (() -> Unit)? = null): BottomSheetDialog {
        val dialog = BottomSheetDialog(activity)
        dialog.setContentView(content)
        dialog.setOnCancelListener { onCancel?.invoke() }
        dialog.window?.apply {
            setDimAmount(SHEET_DIM_AMOUNT)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(android.R.color.transparent)
        }
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<FrameLayout>(
                com.google.android.material.R.id.design_bottom_sheet
            )
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            dialog.behavior.apply {
                state = BottomSheetBehavior.STATE_EXPANDED
                skipCollapsed = true
            }
        }
        return dialog
    }

    fun sheetSurfaceBackground(context: Context, palette: SheetPalette): Drawable {
        val radius = dpF(context, SHEET_RADIUS_DP)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            setColor(palette.surface)
            setStroke(dp(context, HAIRLINE_DP), palette.border)
        }
    }

    fun dragHandle(context: Context, palette: SheetPalette): View {
        return View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, HANDLE_HEIGHT_DP / 2f)
                setColor(ColorUtils.setAlphaComponent(palette.textPrimary, HANDLE_ALPHA))
            }
            layoutParams = LinearLayout.LayoutParams(
                dp(context, HANDLE_WIDTH_DP),
                dp(context, HANDLE_HEIGHT_DP)
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(context, HANDLE_TOP_MARGIN_DP)
                bottomMargin = dp(context, HANDLE_BOTTOM_MARGIN_DP)
            }
        }
    }

    fun roundedRipple(context: Context, fillColor: Int, rippleColor: Int, radiusDp: Float): Drawable {
        val radius = dpF(context, radiusDp)
        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(fillColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun roundedAppIconView(context: Context, sizeDp: Int, cornerDp: Float, icon: Drawable?): ImageView {
        val sizePx = dp(context, sizeDp)
        val radiusPx = dpF(context, cornerDp)
        return ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(icon)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
        }
    }

    fun applyNavBarBottomPadding(view: View, extraDp: Int = NAV_BREATHING_DP) {
        val baseBottom = dp(view.context, extraDp)
        ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            target.setPadding(target.paddingLeft, target.paddingTop, target.paddingRight, baseBottom + navBottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }
}
