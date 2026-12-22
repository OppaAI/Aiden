package dev.oppaai.aiden

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView

class OverlayService : Service() {
    private var view: TextView? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val v = TextView(this).apply {
            text = "🤖"; textSize = 36f; gravity = Gravity.CENTER
            setBackgroundColor(0xFF10202B.toInt())
        }
        val p = WindowManager.LayoutParams(
            160, 160,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 240 }
        var dx = 0f; var dy = 0f; var downX = 0; var downY = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX - p.x; dy = e.rawY - p.y; downX = p.x; downY = p.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val nx = (e.rawX - dx).toInt(); val ny = (e.rawY - dy).toInt()
                    if (kotlin.math.abs(nx - downX) + kotlin.math.abs(ny - downY) > 12) moved = true
                    p.x = nx; p.y = ny; wm.updateViewLayout(v, p); true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) startActivity(Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }
                else -> false
            }
        }
        v.setOnLongClickListener { stopSelf(); true }
        view = v; wm.addView(v, p)
    }
    override fun onDestroy() {
        view?.let { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) }
        super.onDestroy()
    }
}
