package com.lig7o.coupangrate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * 쿠팡 화면 위에 떠 있는 작은 알약 모양 표시.
 * 접근성 서비스 안에서 TYPE_ACCESSIBILITY_OVERLAY 로 띄우므로
 * "다른 앱 위에 표시" 권한이 따로 필요 없다.
 */
class Overlay(private val ctx: Context, private val store: Store) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private lateinit var label: TextView
    private lateinit var undoBtn: TextView
    private lateinit var closeBtn: TextView
    private lateinit var params: WindowManager.LayoutParams
    private var flashing = false
    private val bg = GradientDrawable().apply { cornerRadius = dp(24f) }

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (root != null) { refresh(); return }
        label = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        undoBtn = TextView(ctx).apply {
            text = "↶"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding(dp(14f).toInt(), 0, dp(4f).toInt(), 0)
            contentDescription = "되돌리기"
            setOnClickListener { undo() }
        }
        // 실수 방지: 짧게 누르면 안내만, 길게 누르면 종료(세기 멈춤 + 표시 숨김).
        closeBtn = TextView(ctx).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(14f).toInt(), 0, dp(4f).toInt(), 0)
            contentDescription = "종료 (길게 누르기)"
            setOnClickListener { message("✕ 길게 누르면 종료", Color.argb(235, 90, 90, 90)) }
            setOnLongClickListener { store.paused = true; true }
        }
        val pad = dp(10f).toInt()
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(pad + pad / 2, pad, pad + pad / 2, pad)
            addView(label)
            addView(undoBtn)
            addView(closeBtn)
        }
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = store.overlayX
            y = store.overlayY
        }
        layout.setOnTouchListener(DragListener())
        root = layout
        refresh()
        try {
            wm.addView(layout, params)
        } catch (e: Exception) {
            root = null
        }
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        handler.removeCallbacksAndMessages(null)
        flashing = false
    }

    fun refresh() {
        if (root == null || flashing) return
        val r = store.result()
        val compact = store.overlayCompact
        label.text = if (compact) "${Store.pct(r.rate)}%" else Store.summary(r)
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 15f)
        undoBtn.visibility = if (compact) View.GONE else View.VISIBLE
        closeBtn.visibility = if (compact) View.GONE else View.VISIBLE
        bg.setColor(Color.argb(215, 30, 30, 30))
        root?.alpha = 1f
    }

    fun flash(accept: Boolean) {
        if (root == null) return
        flashing = true
        label.text = if (accept) "+수락" else "-거절"
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        undoBtn.visibility = View.VISIBLE
        bg.setColor(if (accept) Color.argb(235, 30, 142, 62) else Color.argb(235, 200, 50, 40))
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ flashing = false; refresh() }, 1800)
    }

    private fun undo() {
        val e = store.undo()
        message(
            if (e == null) "지울 것 없음" else "되돌림 (${if (e.accept) "수락" else "거절"} 1건 지움)",
            Color.argb(235, 60, 90, 180),
        )
    }

    private fun message(text: String, color: Int) {
        handler.removeCallbacksAndMessages(null)
        flashing = true
        label.text = text
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        bg.setColor(color)
        handler.postDelayed({ flashing = false; refresh() }, 1500)
    }

    private inner class DragListener : View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    startX = params.x; startY = params.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (!moved && (abs(dx) > dp(8f) || abs(dy) > dp(8f))) moved = true
                    if (moved) {
                        params.x = (startX + dx).toInt().coerceAtLeast(0)
                        params.y = (startY + dy).toInt().coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(v, params) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        store.overlayX = params.x
                        store.overlayY = params.y
                    } else {
                        store.overlayCompact = !store.overlayCompact
                        flashing = false
                        refresh()
                    }
                }
            }
            return true
        }
    }
}
