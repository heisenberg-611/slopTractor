package com.sloptractor.aifeed

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Fills a container with the pill's look and buttons. Shared by the overlay and the settings preview.
 *
 * A service and an activity have different default themes, and phone makers restyle buttons in them.
 * So that both look the same, views are created without a default style and everything is set here.
 */
class PillContent(baseContext: Context, private val style: PillStyle) {

    private val context = ContextThemeWrapper(baseContext, android.R.style.Theme_DeviceDefault)

    /** [isGuess] offers "Not AI", which corrects us, instead of "Keep". */
    class Match(val title: String, val rule: String, val isGuess: Boolean)

    class Actions(
        val onSkip: () -> Unit = {},
        val onKeep: () -> Unit = {},
        val onReport: () -> Unit = {},
        val onHide: () -> Unit = {},
    )

    private class Palette(
        val background: Int,
        val outline: Int,
        val text: Int,
        val rule: Int,
        val button: Int,
        val ripple: Int,
        val badge: Int,
        val badgeIcon: Int,
    )

    private class Metrics(val textSp: Float, val touchTargetDp: Int, val buttonPaddingDp: Int, val edgeDp: Int, val badgeDp: Int)

    private val palette = when (style.color) {
        PillColor.DARK -> Palette(
            background = Color.rgb(24, 24, 28),
            outline = Color.argb(115, 255, 255, 255),
            text = Color.WHITE,
            rule = Color.rgb(255, 209, 102),
            button = Color.rgb(60, 64, 74),
            ripple = Color.argb(80, 255, 255, 255),
            badge = SKIP_COLOR,
            badgeIcon = Color.WHITE,
        )
        PillColor.LIGHT -> Palette(
            background = Color.rgb(250, 250, 250),
            outline = Color.argb(70, 0, 0, 0),
            text = Color.rgb(28, 28, 32),
            rule = Color.rgb(122, 77, 0),
            button = Color.rgb(224, 226, 232),
            ripple = Color.argb(50, 0, 0, 0),
            badge = SKIP_COLOR,
            badgeIcon = Color.WHITE,
        )
        PillColor.GREEN -> Palette(
            background = Color.rgb(1, 50, 25),
            outline = Color.argb(140, 126, 217, 160),
            text = Color.WHITE,
            rule = Color.rgb(255, 209, 102),
            button = Color.rgb(11, 107, 58),
            ripple = Color.argb(80, 255, 255, 255),
            badge = Color.rgb(126, 217, 160),
            badgeIcon = Color.rgb(1, 50, 25),
        )
    }

    // Touch targets stay at 48dp or more, even for the small size.
    private val metrics = when (style.size) {
        PillSize.SMALL -> Metrics(textSp = 11f, touchTargetDp = 48, buttonPaddingDp = 8, edgeDp = 2, badgeDp = 28)
        PillSize.MEDIUM -> Metrics(textSp = 12f, touchTargetDp = 48, buttonPaddingDp = 12, edgeDp = 4, badgeDp = 32)
        PillSize.LARGE -> Metrics(textSp = 15f, touchTargetDp = 56, buttonPaddingDp = 14, edgeDp = 6, badgeDp = 38)
    }

    val opacity: Float get() = style.opacityPercent / 100f

    /** Shows Skip, Keep and Report when there is a [match], otherwise only Report. */
    fun fill(root: LinearLayout, match: Match?, actions: Actions) {
        fillWithoutBackground(root, match, actions)
        root.alpha = opacity
        root.background = createBackground()
    }

    fun createBackground(): GradientDrawable = GradientDrawable().apply {
        setColor(palette.background)
        cornerRadius = dp(CORNER_RADIUS_DP).toFloat()
        setStroke(dp(1), palette.outline)
    }

    fun fillWithoutBackground(root: LinearLayout, match: Match?, actions: Actions = Actions()) {
        root.removeAllViews()
        root.orientation = LinearLayout.VERTICAL
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) root.isForceDarkAllowed = false
        val report = button(R.string.pill_report, palette.button, palette.text, actions.onReport, actions)
        if (match == null) {
            root.setPadding(0, 0, 0, 0)
            root.addView(report.apply { styleAsWholePill() })
            return
        }

        val edge = dp(metrics.edgeDp + 6)
        // The buttons bring their own space below, see [button].
        root.setPadding(edge, edge + dp(2), edge, edge - dp(BUTTON_INSET_DP))
        root.addView(header(match))
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val keepLabel = if (match.isGuess) R.string.pill_not_ai else R.string.pill_keep
        row.addView(button(R.string.pill_skip, SKIP_COLOR, Color.WHITE, actions.onSkip, actions), sharingWidth(0))
        row.addView(button(keepLabel, palette.button, palette.text, actions.onKeep, actions), sharingWidth(6))
        row.addView(report, sharingWidth(6))
        root.addView(
            row,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) },
        )
    }

    /** What was found, and below it why. */
    private fun header(match: Match): LinearLayout {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(8), 0)
        }
        val size = dp(metrics.badgeDp)
        val icon = View(context).apply {
            background = badge(R.drawable.ic_sparkle, palette.rule, palette.background)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        header.addView(icon, LinearLayout.LayoutParams(size, size))

        val lines = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        lines.addView(line(match.title, palette.text, metrics.textSp + 2, Typeface.BOLD))
        lines.addView(line(match.rule, palette.rule, metrics.textSp, Typeface.NORMAL))
        header.addView(
            lines,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(10) },
        )
        return header
    }

    private fun line(content: String, color: Int, sizeSp: Float, weight: Int) = TextView(context, null, 0).apply {
        text = content
        setTextColor(color)
        typeface = Typeface.create("sans-serif", weight)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        // A long rule must not stretch the pill across the whole screen.
        maxWidth = dp(MAX_TEXT_WIDTH_DP)
    }

    private fun badge(iconId: Int, color: Int, iconColor: Int): LayerDrawable {
        val icon = context.getDrawable(iconId)?.mutate()?.apply { setTint(iconColor) }
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        return LayerDrawable(listOfNotNull(circle, icon).toTypedArray()).apply {
            if (icon != null) {
                val iconSize = (dp(metrics.badgeDp) * BADGE_ICON_SHARE).toInt()
                setLayerSize(1, iconSize, iconSize)
                setLayerGravity(1, Gravity.CENTER)
            }
        }
    }

    /** The touch area is at least 48dp high; the visible button is a little lower. */
    private fun button(
        labelId: Int,
        fillColor: Int,
        textColor: Int,
        onClick: () -> Unit,
        actions: Actions,
    ): Button = Button(context, null, 0).apply {
        setText(labelId)
        gravity = Gravity.CENTER
        isFocusable = true
        maxLines = 1
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, metrics.textSp)
        val target = dp(metrics.touchTargetDp)
        minWidth = target
        minimumWidth = target
        minHeight = target
        minimumHeight = target
        val shape = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(CORNER_RADIUS_DP).toFloat()
        }
        val visible = InsetDrawable(shape, 0, dp(BUTTON_INSET_DP), 0, dp(BUTTON_INSET_DP))
        background = RippleDrawable(ColorStateList.valueOf(palette.ripple), visible, null)
        // After the background, which would otherwise replace it with its own inset.
        setPadding(dp(metrics.buttonPaddingDp), dp(8), dp(metrics.buttonPaddingDp), dp(8))
        setOnClickListener { onClick() }
        accessibilityDelegate = HideActionDelegate(actions.onHide)
    }

    /** The small pill is one button: a flag in a coloured circle, then the label. */
    private fun Button.styleAsWholePill() {
        val size = dp(metrics.badgeDp)
        val badge = badge(R.drawable.ic_flag, palette.badge, palette.badgeIcon)
        badge.setBounds(0, 0, size, size)
        // Not the "relative" methods: those have no effect until the button is on screen, and the
        // pill's size is measured before that to know where an animation ends.
        val isRightToLeft = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        setCompoundDrawables(badge.takeUnless { isRightToLeft }, null, badge.takeIf { isRightToLeft }, null)
        compoundDrawablePadding = dp(8)
        val touchShape = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(CORNER_RADIUS_DP).toFloat()
        }
        background = RippleDrawable(ColorStateList.valueOf(palette.ripple), null, touchShape)
        // The same gap around the circle on three sides, so that it follows the round end.
        val gap = (dp(metrics.touchTargetDp) - size) / 2
        val labelEnd = dp(metrics.buttonPaddingDp + 4)
        setPadding(if (isRightToLeft) labelEnd else gap, 0, if (isRightToLeft) gap else labelEnd, 0)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
    }

    /** Offers hiding to screen reader users, who cannot drag the pill onto the dismiss target. */
    private class HideActionDelegate(private val onHide: () -> Unit) : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            val label = host.context.getString(R.string.pill_hide_action)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_hide_pill, label))
        }

        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
            if (action != R.id.action_hide_pill) return super.performAccessibilityAction(host, action, args)
            onHide()
            return true
        }
    }

    private fun sharingWidth(marginDp: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        1f,
    ).apply { marginStart = dp(marginDp) }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    companion object {
        private val SKIP_COLOR = Color.rgb(200, 40, 56)
        private const val BADGE_ICON_SHARE = 0.56f
        private const val BUTTON_INSET_DP = 4
        private const val MAX_TEXT_WIDTH_DP = 200
        const val CORNER_RADIUS_DP = 28
    }
}
