package com.lig7o.coupangrate

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
    /** 새 디자인: 옅은 회색 바탕 + 흰 카드. */
    const val BG = 0xFFF3F4F7.toInt()
    const val INK = 0xFF16181D.toInt()
    const val SUB = 0xFF6B7280.toInt()
    const val LINE = 0xFFE5E7EB.toInt()
    const val ORANGE = 0xFFEF6C00.toInt()
    const val PURPLE = 0xFF6A1B9A.toInt()

    /** 아래 탭. 탭마다 화면(Activity) 하나. */
    enum class Tab(val icon: String, val label: String, val cls: Class<out Activity>) {
        HOME("🏠", "홈", MainActivity::class.java),
        TRIPS("🛵", "배달 기록", TripsActivity::class.java),
        CALIB("🎯", "수락률 맞추기", CalibrateActivity::class.java),
        SETTINGS("⚙️", "설정", SettingsActivity::class.java),
    }

    /**
     * 탭 화면 틀: 회색 바탕, 위쪽 내용, 맨 아래 탭 줄. 내용은 화면보다 길 때만 스크롤된다
     * (홈은 한 화면에 들어가게 만들었다). 돌려주는 칸에 내용을 넣는다.
     */
    fun tabPage(act: Activity, tab: Tab): LinearLayout {
        val col = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(act, 16f), dp(act, 12f), dp(act, 16f), dp(act, 12f))
        }
        val scroll = ScrollView(act).apply {
            isFillViewport = true
            addView(col)
        }
        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(navBar(act, tab), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                insets
            }
        }
        act.window.statusBarColor = BG
        @Suppress("DEPRECATION")
        act.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        act.setContentView(root)
        return col
    }

    private fun navBar(act: Activity, current: Tab) = LinearLayout(act).apply {
        orientation = LinearLayout.HORIZONTAL
        setBackgroundColor(Color.WHITE)
        elevation = dp(act, 8f).toFloat()
        setPadding(0, dp(act, 6f), 0, dp(act, 6f))
        for (t in Tab.values()) {
            val on = t == current
            val item = LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(act, 4f), 0, dp(act, 4f))
                addView(TextView(act).apply {
                    text = t.icon
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    gravity = Gravity.CENTER
                    alpha = if (on) 1f else 0.45f
                })
                addView(TextView(act).apply {
                    text = t.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    setTextColor(if (on) BLUE else SUB)
                    if (on) setTypeface(typeface, Typeface.BOLD)
                })
                if (!on) setOnClickListener { go(act, t) }
            }
            addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** 다른 탭으로 (이미 열려 있으면 앞으로 가져오고, 화면 넘김 효과는 없앤다). */
    fun go(act: Activity, t: Tab) {
        act.startActivity(Intent(act, t.cls).addFlags(
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        @Suppress("DEPRECATION")
        act.overridePendingTransition(0, 0)
    }

    /** 흰 카드 (둥근 모서리 + 옅은 그림자). */
    fun whiteCard(ctx: Context, color: Int = Color.WHITE) = card(ctx, color).apply {
        elevation = dp(ctx, 2f).toFloat()
        (background as? GradientDrawable)?.cornerRadius = dp(ctx, 20f).toFloat()
    }

    /** 둥근 작은 딱지 글자 (상태 표시 등). */
    fun pill(ctx: Context, s: String, fg: Int, bg: Int, sp: Float = 14f) = TextView(ctx).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(fg)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(ctx, 12f), dp(ctx, 6f), dp(ctx, 12f), dp(ctx, 6f))
        background = GradientDrawable().apply { cornerRadius = dp(ctx, 100f).toFloat(); setColor(bg) }
    }

    /** 위쪽 제목 줄: 왼쪽 큰 제목, 오른쪽에 붙일 것들. */
    fun header(ctx: Context, title: String, vararg right: View) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ctx, 4f), 0, dp(ctx, 4f), dp(ctx, 8f))
        addView(text(ctx, title, 24f, bold = true, color = INK),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        right.forEach { v ->
            addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(ctx, 6f) })
        }
    }

    /** 작은 숫자 칸: 위 작은 이름, 아래 큰 숫자. */
    fun stat(ctx: Context, label: String, value: String, color: Int = INK) = whiteCard(ctx).apply {
        setPadding(dp(ctx, 12f), dp(ctx, 12f), dp(ctx, 12f), dp(ctx, 12f))
        addView(text(ctx, label, 13f, color = SUB).apply { setPadding(0, 0, 0, 0) })
        addView(text(ctx, value, 22f, bold = true, color = color).apply { setPadding(0, dp(ctx, 2f), 0, 0) })
    }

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
