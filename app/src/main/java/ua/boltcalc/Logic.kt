package ua.boltcalc

import android.content.Context

data class Config(
    val fuel: Double,   // ціна палива, грн за літр
    val mpg: Double,    // витрата, милі на галон (US)
    val wear: Double,   // знос авто, грн за км
    val good: Double,   // "вигідно" від, чистих грн за км
    val mid: Double     // "середньо" від, чистих грн за км
)

object Store {
    private const val FILE = "boltcalc"

    fun load(c: Context): Config {
        val p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        fun d(key: String, def: Double): Double =
            p.getString(key, null)?.toDoubleOrNull() ?: def
        return Config(
            fuel = d("fuel", 79.9),
            mpg = d("mpg", 24.0),
            wear = d("wear", 3.0),
            good = d("good", 10.0),
            mid = d("mid", 4.0)
        )
    }

    fun save(c: Context, cfg: Config) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("fuel", cfg.fuel.toString())
            .putString("mpg", cfg.mpg.toString())
            .putString("wear", cfg.wear.toString())
            .putString("good", cfg.good.toString())
            .putString("mid", cfg.mid.toString())
            .apply()
    }
}

enum class Level { GOOD, MID, BAD }

data class Result(
    val level: Level,
    val net: Double,       // чисті гроші, грн
    val netPerKm: Double,  // чисті грн за км (з дорогою до клієнта)
    val km: Double,        // всього км
    val perHour: Double?   // чисті грн за годину в дорозі
)

object Calc {
    fun eval(cfg: Config, price: Double, pickupKm: Double, tripKm: Double, minutes: Double?): Result {
        val km = pickupKm + tripKm
        val litersPer100 = 235.215 / cfg.mpg
        val fuelPerKm = cfg.fuel * litersPer100 / 100.0
        val net = price - km * (fuelPerKm + cfg.wear)
        val netPerKm = net / km
        val level = when {
            netPerKm >= cfg.good -> Level.GOOD
            netPerKm >= cfg.mid -> Level.MID
            else -> Level.BAD
        }
        val perHour = if (minutes != null && minutes > 0) net / (minutes / 60.0) else null
        return Result(level, net, netPerKm, km, perHour)
    }
}

data class Order(val price: Double, val pickupKm: Double, val tripKm: Double, val minutes: Double?)

object Parser {
    // Сума з гривнею, але не "28,97 ₴/km"
    private val priceRe = Regex("""(\d{1,5}(?:[.,]\d{1,2})?)\s*₴(?!\s*/)""")
    // Кілометри: перше число - до клієнта, друге - поїздка
    private val kmRe = Regex("""(\d{1,3}(?:[.,]\d+)?)\s*(?:km|км)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val minRe = Regex("""(\d{1,3})\s*(?:хв|min)(?!\p{L})""", RegexOption.IGNORE_CASE)

    private fun toD(s: String): Double? = s.replace(',', '.').toDoubleOrNull()

    fun parse(text: String): Order? {
        val price = priceRe.find(text)?.groupValues?.get(1)?.let { toD(it) } ?: return null
        val kms = kmRe.findAll(text).mapNotNull { toD(it.groupValues[1]) }.toList()
        if (kms.size < 2) return null
        val mins = minRe.findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.take(2).toList()
        val total = if (mins.size == 2) mins[0] + mins[1] else null
        return Order(price, kms[0], kms[1], total)
    }
}
