package com.meshkat.medremind

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Med(
    val id: Int,
    var name: String,
    var doseLabel: String,
    var doseAmt: Double,
    var times: List<Int>,
    var stock: Double,
    var photo: String = "",
    var takenDay: String = "",
    var takenMask: Int = 0
)

object Store {
    private const val PREF = "meds2"
    private const val KEY = "list"

    fun load(c: Context): MutableList<Med> {
        val s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val out = mutableListOf<Med>()
        try {
            val a = JSONArray(s)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val ta = o.getJSONArray("times")
                val times = (0 until ta.length()).map { ta.getInt(it) }
                out.add(
                    Med(
                        o.getInt("id"), o.getString("name"), o.getString("dl"),
                        o.getDouble("da"), times, o.getDouble("stock"),
                        o.optString("photo", ""), o.optString("td", ""), o.optInt("tm", 0)
                    )
                )
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun save(c: Context, list: List<Med>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("dl", it.doseLabel)
                    .put("da", it.doseAmt).put("times", JSONArray(it.times))
                    .put("stock", it.stock).put("photo", it.photo)
                    .put("td", it.takenDay).put("tm", it.takenMask)
            )
        }
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply()
    }

    fun nextId(list: List<Med>): Int = (list.maxOfOrNull { it.id } ?: 0) + 1

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun isTaken(m: Med, slot: Int): Boolean =
        m.takenDay == today() && ((m.takenMask shr slot) and 1) == 1

    fun take(c: Context, id: Int, slot: Int): Pair<Med, Double>? {
        val all = load(c)
        val m = all.firstOrNull { it.id == id } ?: return null
        if (slot >= m.times.size) return null
        if (m.takenDay != today()) {
            m.takenDay = today()
            m.takenMask = 0
        }
        if (((m.takenMask shr slot) and 1) == 1) return null
        val before = m.stock
        m.takenMask = m.takenMask or (1 shl slot)
        m.stock = maxOf(0.0, m.stock - m.doseAmt)
        save(c, all)
        Scheduler.cancelFollowUp(c, id, slot)
        return Pair(m, before)
    }

    fun threshold(m: Med): Double = m.doseAmt * m.times.size * 3
    fun isLow(m: Med): Boolean = m.stock <= threshold(m)

    fun bn(s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            if (ch in '0'..'9') sb.append('০' + (ch - '0')) else sb.append(ch)
        }
        return sb.toString()
    }

    fun parseNum(s: String): Double? {
        val sb = StringBuilder()
        for (ch in s.trim()) {
            if (ch in '০'..'৯') sb.append('0' + (ch - '০'))
            else if (ch == ',') sb.append('.')
            else sb.append(ch)
        }
        return sb.toString().toDoubleOrNull()
    }

    fun plain(d: Double): String =
        if (d == Math.floor(d)) d.toLong().toString() else "%.1f".format(Locale.US, d)

    fun fmtNum(d: Double): String = bn(plain(d))

    fun period(h: Int): String = when (h) {
        in 4..11 -> "সকাল"
        in 12..15 -> "দুপুর"
        in 16..17 -> "বিকাল"
        in 18..19 -> "সন্ধ্যা"
        else -> "রাত"
    }

    fun group(h: Int): String = when (h) {
        in 4..11 -> "সকাল"
        in 12..15 -> "দুপুর"
        in 16..19 -> "বিকাল"
        else -> "রাত"
    }

    fun fmt(m: Int): String {
        val h = m / 60
        val mi = m % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return bn(period(h) + " " + h12 + ":" + "%02d".format(Locale.US, mi))
    }
}
