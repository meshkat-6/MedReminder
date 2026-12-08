package com.meshkat.medremind

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Med(
    val id: Int,
    val name: String,
    val dose: String,
    val hour: Int,
    val minute: Int,
    var takenDate: String = ""
)

object Store {
    private const val PREF = "meds"
    private const val KEY = "list"

    fun load(c: Context): MutableList<Med> {
        val s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val a = JSONArray(s)
        val out = mutableListOf<Med>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(
                Med(
                    o.getInt("id"), o.getString("name"), o.getString("dose"),
                    o.getInt("h"), o.getInt("m"), o.optString("t", "")
                )
            )
        }
        out.sortWith(compareBy({ it.hour }, { it.minute }))
        return out
    }

    fun save(c: Context, list: List<Med>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("dose", it.dose)
                    .put("h", it.hour).put("m", it.minute).put("t", it.takenDate)
            )
        }
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply()
    }

    fun nextId(list: List<Med>): Int = (list.maxOfOrNull { it.id } ?: 0) + 1

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun fmt(h: Int, m: Int): String {
        val period = when (h) {
            in 4..11 -> "সকাল"
            in 12..15 -> "দুপুর"
            in 16..17 -> "বিকাল"
            in 18..19 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$period $h12:${"%02d".format(Locale.US, m)}"
    }
}
