package com.example.fivetap

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.TextView

class TapService : AccessibilityService() {

    companion object {
        /** Toxunuşlar arası fasilə (ms). 0 və ya 1 = mümkün olan ən sürətli. */
        const val INTERVAL_MS = 1L
        /** Hər toxunuşun uzunluğu (ms). Android-də minimum 1 ms-dir. */
        const val TAP_DURATION_MS = 1L
        const val FINGERS = 5
    }

    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val markers = mutableListOf<View>()
    private val markerParams = mutableListOf<WindowManager.LayoutParams>()
    private var panel: Button? = null
    private var running = false
    private var markerSize = 120

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        markerSize = (48 * resources.displayMetrics.density).toInt()
        val screenW = resources.displayMetrics.widthPixels
        val gap = screenW / (FINGERS + 1)
        for (i in 0 until FINGERS) {
            addMarker(i, gap * (i + 1) - markerSize / 2, resources.displayMetrics.heightPixels / 2)
        }
        addPanel()
    }

    private fun params(x: Int, y: Int, w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addMarker(index: Int, x: Int, y: Int) {
        val view = TextView(this).apply {
            text = "${index + 1}"
            gravity = Gravity.CENTER
            textSize = 18f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCCE53935.toInt())
                setStroke(4, Color.WHITE)
            }
        }
        val p = params(x, y, markerSize, markerSize)

        var startX = 0; var startY = 0
        var touchX = 0f; var touchY = 0f
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x; startY = p.y
                    touchX = e.rawX; touchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = startX + (e.rawX - touchX).toInt()
                    p.y = startY + (e.rawY - touchY).toInt()
                    wm.updateViewLayout(v, p)
                }
            }
            true
        }

        wm.addView(view, p)
        markers.add(view)
        markerParams.add(p)
    }

    private fun addPanel() {
        val btn = Button(this).apply {
            text = "BAŞLA"
            setBackgroundColor(0xEE2E7D32.toInt())
            setTextColor(Color.WHITE)
            setOnClickListener { if (running) stop() else start() }
        }
        val p = params(30, 150, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        wm.addView(btn, p)
        panel = btn
    }

    /** İşləyərkən dairələr toxunuşu udmasın deyə onları "keçirici" edirik. */
    private fun setMarkersPassThrough(pass: Boolean) {
        markers.forEachIndexed { i, v ->
            val p = markerParams[i]
            p.flags = if (pass) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                      else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            v.alpha = if (pass) 0.35f else 1f
            wm.updateViewLayout(v, p)
        }
    }

    private fun start() {
        running = true
        setMarkersPassThrough(true)
        panel?.text = "DAYAN"
        panel?.setBackgroundColor(0xEEC62828.toInt())
        tapLoop()
    }

    private fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        setMarkersPassThrough(false)
        panel?.text = "BAŞLA"
        panel?.setBackgroundColor(0xEE2E7D32.toInt())
    }

    private fun tapLoop() {
        if (!running) return

        val builder = GestureDescription.Builder()
        for (p in markerParams) {
            val cx = (p.x + markerSize / 2).toFloat()
            val cy = (p.y + markerSize / 2).toFloat()
            val path = Path().apply { moveTo(cx, cy) }
            // 5 barmağın hamısı eyni anda (startTime = 0) basır
            builder.addStroke(GestureDescription.StrokeDescription(path, 0, TAP_DURATION_MS))
        }

        val ok = dispatchGesture(builder.build(), object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) = next()
            override fun onCancelled(g: GestureDescription?) = next()
        }, null)

        if (!ok) next()
    }

    private fun next() {
        if (running) handler.postDelayed({ tapLoop() }, INTERVAL_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() = stop()

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        markers.forEach { runCatching { wm.removeView(it) } }
        panel?.let { runCatching { wm.removeView(it) } }
        super.onDestroy()
    }
}
