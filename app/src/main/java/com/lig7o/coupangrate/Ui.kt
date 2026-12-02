package com.lig7o.coupangrate

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** 큰 글씨 화면을 코드로 만드는 작은 도우미들. */
object Ui {
    const val GREEN = 0xFF1E8E3E.toInt()
    const val RED = 0xFFC62828.toInt()
    const val BLUE = 0xFF1565C0.toInt()
    const val GRAY = 0xFF616161.toInt()

    fun dp(ctx: Context, v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    /** 화면 전체를 세로로 스크롤되게 감싸고, 상태 표시줄·내비게이션 바 안쪽으로 맞춘다. */
    fun page(act: Activity): LinearLayout {
        val col = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(act, 18f)
            setPadding(p, p, p, p)
        }
        val scroll = ScrollView(act).apply {
            setBackgroundColor(Color.WHITE)
            addView(col)
            setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom,
                )
                insets
            }
        }
        act.setContentView(scroll)
        return col
    }

    fun text(ctx: Context, s: String, sp: Float = 20f, bold: Boolean = false, color: Int = Color.BLACK) =
        TextView(ctx).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(ctx, 6f), 0, dp(ctx, 6f))
        }

    fun button(ctx: Context, s: String, color: Int, sp: Float = 22f, onClick: () -> Unit) =
        Button(ctx).apply {
            text = s
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 14f).toFloat()
                setColor(color)
            }
            minHeight = dp(ctx, 64f)
            setOnClickListener { onClick() }
        }

    fun row(ctx: Context, vararg views: View) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i > 0) marginStart = dp(ctx, 10f)
            })
        }
    }

    fun card(ctx: Context, color: Int = 0xFFF1F3F4.toInt()) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(ctx, 16f)
        setPadding(p, p, p, p)
        background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 16f).toFloat()
            setColor(color)
        }
    }

    fun gap(ctx: Context, h: Float = 14f) = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(ctx, h))
    }

    fun number(ctx: Context, value: String, decimal: Boolean) = EditText(ctx).apply {
        setText(value)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        gravity = Gravity.CENTER
        inputType = InputType.TYPE_CLASS_NUMBER or
            (if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
        setSelectAllOnFocus(true)
    }

    fun field(ctx: Context, value: String) = EditText(ctx).apply {
        setText(value)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        inputType = InputType.TYPE_CLASS_TEXT
    }

    fun accessibilityEnabled(ctx: Context): Boolean {
        val me = ComponentName(ctx, RateAccessibilityService::class.java)
        val list = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return list.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
