package com.sloptractor.aifeed

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
    )

    private class Metrics(val textSp: Float, val touchTargetDp: Int, val buttonPaddingDp: Int, val edgeDp: Int)

    private val palette = when (style.color) {
        PillColor.DARK -> Palette(
            background = Color.rgb(24, 24, 28),
            outline = Color.argb(115, 255, 255, 255),
            text = Color.WHITE,
            rule = Color.rgb(255, 209, 102),
            button = Color.rgb(60, 64, 74),
            ripple = Color.argb(80, 255, 255, 255),
        )
        PillColor.LIGHT -> Palette(
            background = Color.rgb(250, 250, 250),
            outline = Color.argb(70, 0, 0, 0),
            text = Color.rgb(28, 28, 32),
            rule = Color.rgb(122, 77, 0),
            button = Color.rgb(224, 226, 232),
            ripple = Color.argb(50, 0, 0, 0),
        )
        PillColor.GREEN -> Palette(
            background = Color.rgb(1, 50, 25),
            outline = Color.argb(140, 126, 217, 160),
            text = Color.WHITE,
            rule = Color.rgb(255, 209, 102),
            button = Color.rgb(11, 107, 58),
            ripple = Color.argb(80, 255, 255, 255),
        )
    }

    // Touch targets stay at 48dp or more, even for the small size.
    private val metrics = when (style.size) {
        PillSize.SMALL -> Metrics(textSp = 11f, touchTargetDp = 48, buttonPaddingDp = 8, edgeDp = 2)
        PillSize.MEDIUM -> Metrics(textSp = 12f, touchTargetDp = 48, buttonPaddingDp = 12, edgeDp = 4)
        PillSize.LARGE -> Metrics(textSp = 15f, touchTargetDp = 56, buttonPaddingDp = 14, edgeDp = 6)
    }

    /** Shows Skip, Keep and Report when there is a [match], otherwise only Report. */
    fun fill(root: LinearLayout, match: Match?, actions: Actions) {
        root.removeAllViews()
        root.orientation = LinearLayout.VERTICAL
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) root.isForceDarkAllowed = false
        root.alpha = style.opacityPercent / 100f
        root.background = GradientDrawable().apply {
            setColor(palette.background)
            cornerRadius = dp(28).toFloat()
            setStroke(dp(1), palette.outline)
        }
        val report = button(R.string.pill_report, palette.button, palette.text, actions.onReport, actions)
        if (match == null) {
            val edge = dp(metrics.edgeDp)
            root.setPadding(edge, edge, edge, edge)
            root.addView(report)
            return
        }

        val edge = dp(metrics.edgeDp + 4)
        root.setPadding(edge, edge, edge, edge)
        root.addView(header(match))
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button(R.string.pill_skip, SKIP_COLOR, Color.WHITE, actions.onSkip, actions))
        val keepLabel = if (match.isGuess) R.string.pill_not_ai else R.string.pill_keep
        row.addView(button(keepLabel, palette.button, palette.text, actions.onKeep, actions), spaced())
        row.addView(report, spaced())
        root.addView(row)
    }

    private fun header(match: Match): LinearLayout {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(8))
        }
        header.addView(
            TextView(context, null, 0).apply {
                text = match.title
                setTextColor(palette.text)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, metrics.textSp + 2)
                maxLines = 1
            },
        )
        header.addView(
            TextView(context, null, 0).apply {
                text = context.getString(R.string.pill_rule, match.rule)
                setTextColor(palette.rule)
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, metrics.textSp)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
        )
        return header
    }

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
        setPadding(dp(metrics.buttonPaddingDp), dp(8), dp(metrics.buttonPaddingDp), dp(8))
        val shape = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(28).toFloat()
        }
        background = RippleDrawable(ColorStateList.valueOf(palette.ripple), shape, null)
        setOnClickListener { onClick() }
        accessibilityDelegate = HideActionDelegate(actions.onHide)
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

    private fun spaced() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { marginStart = dp(8) }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    companion object {
        private val SKIP_COLOR = Color.rgb(200, 40, 56)
    }
}
