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
        val list = Store.load(c)
        val m = list.firstOrNull { it.id == id } ?: return

        if (i.action == ACTION_TAKEN) {
            m.takenDate = Store.today()
            Store.save(c, list)
            NotificationManagerCompat.from(c).cancel(id)
            return
        }

        Notif.ensureChannel(c)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java), flags)
        val takenIntent = Intent(c, AlarmReceiver::class.java).setAction(ACTION_TAKEN).putExtra("id", id)
        val taken = PendingIntent.getBroadcast(c, id + 100000, takenIntent, flags)

        val text = if (m.dose.isEmpty()) m.name else "${m.name} - ${m.dose}"
        val n = NotificationCompat.Builder(c, Notif.CH)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(c.getString(R.string.notif_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, c.getString(R.string.taken), taken)
            .build()
        NotificationManagerCompat.from(c).notify(id, n)

        Scheduler.schedule(c, m)
    }

    companion object {
        const val ACTION_TAKEN = "com.meshkat.medremind.TAKEN"
    }
}
