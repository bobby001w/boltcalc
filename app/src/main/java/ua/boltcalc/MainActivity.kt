package ua.boltcalc

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private val fields = listOf(
        "fuel" to "Паливо, ₴ за літр",
        "mpg" to "Витрата, mpg",
        "wear" to "Знос авто, ₴ за км",
        "good" to "«Вигідно» від, чистих ₴/км",
        "mid" to "«Середньо» від, чистих ₴/км"
    )
    private val edits = HashMap<String, EditText>()
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = Store.load(this)
        val values = mapOf(
            "fuel" to cfg.fuel, "mpg" to cfg.mpg, "wear" to cfg.wear,
            "good" to cfg.good, "mid" to cfg.mid
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        root.addView(TextView(this).apply {
            text = "Bolt Calc"
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
        })
        status = TextView(this).apply {
            textSize = 16f
            setPadding(0, dp(8), 0, dp(4))
        }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "Службу треба увімкнути вручну в налаштуваннях спеціальних можливостей. " +
                "Якщо перемикач сірий: Налаштування → Застосунки → Bolt Calc → ⋮ → «Дозволити обмежені налаштування»."
            textSize = 13f
            setPadding(0, 0, 0, dp(16))
        })

        for ((key, label) in fields) {
            root.addView(TextView(this).apply { text = label; textSize = 14f })
            val e = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                setText(fmt(values.getValue(key)))
            }
            edits[key] = e
            root.addView(e)
        }

        root.addView(makeButton("Зберегти") { save() })
        root.addView(makeButton("Показати тестову плашку") {
            val s = BoltService.instance
            if (s == null) {
                Toast.makeText(this, "Спочатку увімкни службу", Toast.LENGTH_LONG).show()
            } else {
                s.demo()
            }
        })
        root.addView(makeButton("Відкрити спеціальні можливості") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        status.text = if (BoltService.instance != null) {
            "● Служба працює"
        } else {
            "○ Служба вимкнена"
        }
    }

    private fun makeButton(title: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = title
            isAllCaps = false
            setOnClickListener { onClick() }
        }

    private fun fmt(v: Double): String =
        String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    private fun save() {
        val old = Store.load(this)
        fun read(key: String, def: Double): Double =
            edits[key]?.text?.toString()?.replace(',', '.')?.toDoubleOrNull()
                ?.takeIf { it >= 0 } ?: def
        var fuel = read("fuel", old.fuel)
        var mpg = read("mpg", old.mpg)
        if (fuel <= 0) fuel = old.fuel
        if (mpg <= 0) mpg = old.mpg
        Store.save(
            this,
            Config(fuel, mpg, read("wear", old.wear), read("good", old.good), read("mid", old.mid))
        )
        Toast.makeText(this, "Збережено", Toast.LENGTH_SHORT).show()
    }
}
