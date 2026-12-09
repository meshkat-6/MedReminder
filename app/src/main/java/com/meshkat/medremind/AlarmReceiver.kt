package com.meshkat.medremind

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class AlarmReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", -1)
        val slot = i.getIntExtra("slot", 0)
        val n = i.getIntExtra("n", 0)
        val code = Scheduler.code(id, slot)
        val nm = NotificationManagerCompat.from(c)

        if (i.action == ACTION_TAKEN) {
            nm.cancel(code)
            val r = Store.take(c, id, slot)
            if (r != null) Notif.checkLow(c, r.first, r.second)
            return
        }
        if (i.action == ACTION_SNOOZE) {
            nm.cancel(code)
            Scheduler.followUp(c, id, slot, 1, 10)
            return
        }

        val m = Store.load(c).firstOrNull { it.id == id } ?: return
        if (slot >= m.times.size) return
        if (n == 0) Scheduler.scheduleSlot(c, m, slot)
        if (Store.isTaken(m, slot)) return

        Notif.ensureChannel(c)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(c, code, Intent(c, MainActivity::class.java), flags)
        val takenIntent = Intent(c, AlarmReceiver::class.java)
            .setAction(ACTION_TAKEN).putExtra("id", id).putExtra("slot", slot)
        val taken = PendingIntent.getBroadcast(c, code + 100000, takenIntent, flags)
        val snoozeIntent = Intent(c, AlarmReceiver::class.java)
            .setAction(ACTION_SNOOZE).putExtra("id", id).putExtra("slot", slot)
        val snooze = PendingIntent.getBroadcast(c, code + 200000, snoozeIntent, flags)

        val text = m.name + " - " + m.doseLabel + " • " + Store.fmt(m.times[slot])
        val notification = NotificationCompat.Builder(c, Notif.CH)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(c.getString(R.string.notif_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, c.getString(R.string.taken), taken)
            .addAction(0, c.getString(R.string.snooze), snooze)
            .build()
        nm.notify(code, notification)

        if (n < 3) Scheduler.followUp(c, id, slot, n + 1, 10)
    }

    companion object {
        const val ACTION_TAKEN = "com.meshkat.medremind.TAKEN"
        const val ACTION_SNOOZE = "com.meshkat.medremind.SNOOZE"
    }
}
