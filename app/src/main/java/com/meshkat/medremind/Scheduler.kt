package com.meshkat.medremind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object Scheduler {

    fun code(id: Int, slot: Int): Int = id * 10 + slot

    fun scheduleSlot(c: Context, m: Med, slot: Int) {
        if (slot >= m.times.size) return
        val mins = m.times[slot]
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, mins / 60)
        cal.set(Calendar.MINUTE, mins % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        setAlarm(c, cal.timeInMillis, pending(c, m.id, slot, 0, false))
    }

    fun scheduleMed(c: Context, m: Med) {
        for (s in m.times.indices) scheduleSlot(c, m, s)
    }

    fun scheduleAll(c: Context) {
        Store.load(c).forEach { scheduleMed(c, it) }
    }

    fun cancelMed(c: Context, id: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (s in 0..9) {
            am.cancel(pending(c, id, s, 0, false))
            am.cancel(pending(c, id, s, 0, true))
        }
    }

    fun followUp(c: Context, id: Int, slot: Int, n: Int, minutes: Int) {
        setAlarm(c, System.currentTimeMillis() + minutes * 60000L, pending(c, id, slot, n, true))
    }

    fun cancelFollowUp(c: Context, id: Int, slot: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(c, id, slot, 0, true))
    }

    private fun setAlarm(c: Context, at: Long, pi: PendingIntent) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun pending(c: Context, id: Int, slot: Int, n: Int, follow: Boolean): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
            .putExtra("id", id).putExtra("slot", slot).putExtra("n", n)
        val rc = code(id, slot) + (if (follow) 5000000 else 0)
        return PendingIntent.getBroadcast(
            c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
