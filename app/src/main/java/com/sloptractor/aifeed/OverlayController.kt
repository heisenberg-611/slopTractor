package com.sloptractor.aifeed

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Manages the small floating TYPE_ACCESSIBILITY_OVERLAY banner shown when a keyword matches.
 */
class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null

    fun show(
        matchedKeyword: String,
        onSkip: () -> Unit,
        onKeep: () -> Unit,
    ) {
        dismiss()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 24, 24, 28))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(120, 255, 255, 255))
            }
            elevation = dp(8).toFloat()
        }

        val textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(12), 0)
        }

        val titleView = TextView(context).apply {
            text = "Possibly AI"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }

        val keywordView = TextView(context).apply {
            text = "\"$matchedKeyword\""
            setTextColor(Color.rgb(255, 209, 102))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        textColumn.addView(titleView)
        textColumn.addView(keywordView)

        val skipButton = makeActionButton(
            label = "Skip",
            bgColor = Color.rgb(220, 53, 69),
            onClick = {
                dismiss()
                onSkip()
            },
        )

        val keepButton = makeActionButton(
            label = "Keep",
            bgColor = Color.rgb(72, 76, 86),
            onClick = {
                dismiss()
                onKeep()
            },
        ).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            lp.marginStart = dp(6)
            layoutParams = lp
        }

        root.addView(textColumn)
        root.addView(skipButton)
        root.addView(keepButton)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(72)
        }

        runCatching {
            windowManager.addView(root, params)
            overlayView = root
        }
    }

    fun dismiss() {
        val view = overlayView ?: return
        overlayView = null
        runCatching {
            windowManager.removeViewImmediate(view)
        }
    }

    private fun makeActionButton(
        label: String,
        bgColor: Int,
        onClick: () -> Unit,
    ): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        minHeight = 0
        minWidth = 0
        minimumHeight = 0
        minimumWidth = 0
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = dp(8).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()
}
