package uz.efir.tv.work

import uz.efir.tv.tr

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import uz.efir.tv.EfirApp
import uz.efir.tv.R
import uz.efir.tv.data.Reminder
import uz.efir.tv.player.PlayerActivity
import uz.efir.tv.ui.formatTime

/** Нагадування про передачі: сповіщення за 5 хвилин до початку. */
object Reminders {
    const val CHANNEL = "reminders"
    private const val LEAD = 5 * 60 * 1000L

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Koʻrsatuv eslatmalari", "Напоминания о передачах"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Eslatishni soʻragan koʻrsatuvlaringiz boshlanishidan oldin bildirishnoma", "Уведомления перед началом передач, о которых вы просили напомнить")
            },
        )
    }

    private fun pending(context: Context, r: Reminder): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra("c", r.channelId).putExtra("n", r.channelName).putExtra("s", r.start).putExtra("t", r.title)
        return PendingIntent.getBroadcast(
            context, r.key.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun add(context: Context, r: Reminder) {
        EfirApp.repo.prefs.putReminder(r)
        val am = context.getSystemService(AlarmManager::class.java)
        val at = (r.start - LEAD).coerceAtLeast(System.currentTimeMillis() + 5_000)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, r))
    }

    fun remove(context: Context, r: Reminder) {
        EfirApp.repo.prefs.removeReminder(r.key)
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, r))
    }

    fun toggle(context: Context, r: Reminder): Boolean {
        val exists = r.key in EfirApp.repo.prefs.reminders.value
        if (exists) remove(context, r) else add(context, r)
        return !exists
    }

    /** Після перезавантаження телефона будильники зникають: ставимо їх знову. */
    fun rescheduleAll(context: Context) {
        val prefs = EfirApp.repo.prefs
        prefs.pruneReminders(System.currentTimeMillis())
        for (r in prefs.reminders.value.values) add(context, r)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, r: Reminder) {
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, r.key.hashCode(),
            PlayerActivity.intent(context, r.channelId, listOf(r.channelId)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val minutes = ((r.start - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(r.title)
            .setContentText(
                if (minutes > 0) tr("${r.channelName}: ${formatTime(r.start)} da, $minutes daqiqadan soʻng", "${r.channelName} в ${formatTime(r.start)}, через $minutes мин")
                else tr("${r.channelName}: boshlanmoqda", "${r.channelName}: уже начинается"),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, tr("Koʻrish", "Смотреть"), open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(r.key.hashCode(), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Reminders.rescheduleAll(context)
            return
        }
        val r = Reminder(
            intent.getStringExtra("c") ?: return,
            intent.getStringExtra("n").orEmpty(),
            intent.getLongExtra("s", 0L),
            intent.getStringExtra("t").orEmpty(),
        )
        Reminders.show(context, r)
        EfirApp.repo.prefs.removeReminder(r.key)
    }
}
