package com.meshkat.medremind

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notif {
    const val CH = "meds"
    const val CH_STOCK = "stock"

    fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) {
            val ch = NotificationChannel(CH, c.getString(R.string.channel), NotificationManager.IMPORTANCE_HIGH)
            ch.enableVibration(true)
            ch.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CH_STOCK) == null) {
            val ch2 = NotificationChannel(CH_STOCK, c.getString(R.string.stock_channel), NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(ch2)
        }
    }

    @SuppressLint("MissingPermission")
    fun checkLow(c: Context, m: Med, before: Double) {
        val th = Store.threshold(m)
        if (before > th && m.stock <= th) {
            ensureChannel(c)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), flags)
            val text = c.getString(R.string.stock_notif_text, m.name, Store.fmtNum(m.stock))
            val n = NotificationCompat.Builder(c, CH_STOCK)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(c.getString(R.string.stock_notif_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            NotificationManagerCompat.from(c).notify(9000000 + m.id, n)
        }
    }
}
