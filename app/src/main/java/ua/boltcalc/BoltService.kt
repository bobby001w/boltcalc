package ua.boltcalc

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class BoltService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: BoltService? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var lastSignature = ""
    private var lastCheck = 0L
    private val hideTask = Runnable { hideOverlay() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        hideOverlay()
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()?.lowercase() ?: return
        // Пакет Bolt Driver: ee.mtakso.driver. Інші застосунки ігноруємо.
        if (!(pkg.contains("mtakso") || pkg.contains("bolt"))) return

        val now = SystemClock.uptimeMillis()
        if (now - lastCheck < 300) return
        lastCheck = now

        val root = rootInActiveWindow ?: return
        val sb = StringBuilder()
        collect(root, sb, 0)
        val text = sb.toString()

        val hasAccept = text.contains("Прийняти", ignoreCase = true) ||
            text.contains("Accept", ignoreCase = true)
        val order = if (hasAccept) Parser.parse(text) else null

        if (order == null) {
            // Картка замовлення зникла: прибираємо плашку
            if (!hasAccept && overlay != null) {
                hideOverlay()
                lastSignature = ""
            }
            return
        }

        val signature = "${order.price}|${order.pickupKm}|${order.tripKm}"
        if (signature == lastSignature && overlay != null) return
        lastSignature = signature

        val result = Calc.eval(Store.load(this), order.price, order.pickupKm, order.tripKm, order.minutes)
        showVerdict(result)
    }

    private fun collect(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 40) return
        val t = node.text ?: node.contentDescription
        if (!t.isNullOrBlank()) sb.append(t).append(" | ")
        for (i in 0 until node.childCount) {
            collect(node.getChild(i), sb, depth + 1)
        }
    }

    /** Показує тестову плашку з прикладом замовлення (кнопка в застосунку). */
    fun demo() {
        showVerdict(Calc.eval(Store.load(this), 135.19, 1.7, 2.9, 7.0))
    }

    private fun showVerdict(r: Result) {
        hideOverlay()
        val loc = Locale("uk", "UA")
        val bg: Int
        val label: String
        when (r.level) {
            Level.GOOD -> { bg = Color.parseColor("#1FA463"); label = "ВИГІДНО" }
            Level.MID -> { bg = Color.parseColor("#E0A100"); label = "СЕРЕДНЬО" }
            Level.BAD -> { bg = Color.parseColor("#D9363E"); label = "НЕВИГІДНО" }
        }
        val sign = if (r.net >= 0) "+" else "−"
        val line1 = String.format(loc, "%s%.0f ₴ чистими", sign, Math.abs(r.net))
        val hour = r.perHour?.let { String.format(loc, " · %.0f ₴/год", it) } ?: ""
        val line2 = String.format(loc, "%.1f ₴/км · %.1f км", r.netPerKm, r.km) + hour

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        box.addView(TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 34f
            setTypeface(typeface, Typeface.BOLD)
        })
        box.addView(TextView(this).apply {
            text = line1
            setTextColor(Color.WHITE)
            textSize = 24f
        })
        box.addView(TextView(this).apply {
            text = line2
            setTextColor(Color.WHITE)
            textSize = 16f
        })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            y = dp(36)
        }

        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(box, lp)
            overlay = box
            handler.removeCallbacks(hideTask)
            handler.postDelayed(hideTask, 12000)
            buzz(r.level)
        } catch (e: Exception) {
            overlay = null
        }
    }

    private fun hideOverlay() {
        handler.removeCallbacks(hideTask)
        overlay?.let {
            try {
                (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it)
            } catch (e: Exception) {
            }
        }
        overlay = null
    }

    /** Вібрація, щоб не дивитися на екран: 1 довга = вигідно, 2 = середньо, 3 короткі = невигідно. */
    private fun buzz(level: Level) {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            val pattern = when (level) {
                Level.GOOD -> longArrayOf(0, 300)
                Level.MID -> longArrayOf(0, 130, 100, 130)
                Level.BAD -> longArrayOf(0, 70, 80, 70, 80, 70)
            }
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (e: Exception) {
        }
    }
}
