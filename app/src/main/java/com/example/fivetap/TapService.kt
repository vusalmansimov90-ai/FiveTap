package com.example.fivetap

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.SharedPreferences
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
import android.widget.Toast

// 1) First time: open the game, drag 5 circles, press START -> points + game are saved.
// 2) Later: when that game opens, tapping starts by itself; leaving the game stops it.
// STOP = pause (circles can be moved again). Long press on the button = reset.
class TapService : AccessibilityService() {

    companion object {
        const val INTERVAL_MS = 1L
        const val TAP_MS = 1L
        const val N = 5
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private val h = Handler(Looper.getMainLooper())
    private val views = mutableListOf<View>()
    private val lps = mutableListOf<WindowManager.LayoutParams>()
    private var panel: Button? = null
    private var running = false
    private var paused = false
    private var size = 120
    private var game: String? = null
    private var lastPkg: String? = null

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("fivetap", MODE_PRIVATE)
        size = (48 * resources.displayMetrics.density).toInt()
        game = prefs.getString("pkg", null)
        if (game == null) showOverlay()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui" ||
            pkg.contains("inputmethod") || pkg.contains("keyboard")) return
        lastPkg = pkg
        val g = game ?: return
        if (pkg == g) {
            showOverlay()
            if (!running && !paused) start()
        } else {
            paused = false
            hideOverlay()
        }
    }

    private fun lp(x: Int, y: Int, w: Int, hh: Int) = WindowManager.LayoutParams(
        w, hh,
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

    private fun showOverlay() {
        if (panel != null) return
        val dm = resources.displayMetrics
        val gap = dm.widthPixels / (N + 1)
        for (i in 0 until N) {
            val x = prefs.getInt("x$i", gap * (i + 1) - size / 2)
            val y = prefs.getInt("y$i", dm.heightPixels / 2)
            addMarker(i, x, y)
        }
        addPanel()
    }

    private fun hideOverlay() {
        stop()
        views.forEach { runCatching { wm.removeView(it) } }
        panel?.let { runCatching { wm.removeView(it) } }
        views.clear(); lps.clear(); panel = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addMarker(i: Int, x: Int, y: Int) {
        val v = TextView(this).apply {
            text = "${i + 1}"
            gravity = Gravity.CENTER
            textSize = 18f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCCE53935.toInt())
                setStroke(4, Color.WHITE)
            }
        }
        val p = lp(x, y, size, size)
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        v.setOnTouchListener { view, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = p.x; sy = p.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    p.x = sx + (e.rawX - tx).toInt()
                    p.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(view, p)
                }
            }
            true
        }
        wm.addView(v, p)
        views.add(v); lps.add(p)
    }

    private fun addPanel() {
        val b = Button(this).apply {
            setTextColor(Color.WHITE)
            setOnClickListener { if (running) { paused = true; stop() } else start() }
            setOnLongClickListener { reset(); true }
        }
        wm.addView(b, lp(30, 150, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT))
        panel = b
        paint()
    }

    private fun paint() {
        panel?.text = if (running) "DAYAN" else "BASLA"
        panel?.setBackgroundColor(if (running) 0xEEC62828.toInt() else 0xEE2E7D32.toInt())
    }

    private fun passThrough(pass: Boolean) {
        views.forEachIndexed { i, v ->
            val p = lps[i]
            p.flags = if (pass) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                      else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            v.alpha = if (pass) 0.35f else 1f
            runCatching { wm.updateViewLayout(v, p) }
        }
    }

    private fun start() {
        if (game == null) {
            val p = lastPkg
            if (p == null) {
                Toast.makeText(this, "Evvel oyunu acin", Toast.LENGTH_SHORT).show()
                return
            }
            game = p
        }
        val ed = prefs.edit().putString("pkg", game)
        lps.forEachIndexed { i, p -> ed.putInt("x$i", p.x).putInt("y$i", p.y) }
        ed.apply()
        paused = false
        running = true
        passThrough(true)
        paint()
        loop()
    }

    private fun stop() {
        running = false
        h.removeCallbacksAndMessages(null)
        passThrough(false)
        paint()
    }

    private fun reset() {
        prefs.edit().clear().apply()
        game = null
        paused = false
        stop()
        Toast.makeText(this, "Sifirlandi: noqteleri yeniden secin", Toast.LENGTH_LONG).show()
    }

    private fun loop() {
        if (!running) return
        val b = GestureDescription.Builder()
        for (p in lps) {
            val path = Path().apply { moveTo((p.x + size / 2).toFloat(), (p.y + size / 2).toFloat()) }
            b.addStroke(GestureDescription.StrokeDescription(path, 0, TAP_MS))
        }
        val ok = dispatchGesture(b.build(), object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) = next()
            override fun onCancelled(g: GestureDescription?) = next()
        }, null)
        if (!ok) next()
    }

    private fun next() {
        if (running) h.postDelayed({ loop() }, INTERVAL_MS)
    }

    override fun onInterrupt() = stop()

    override fun onDestroy() {
        hideOverlay()
        super.onDestroy()
    }
}
