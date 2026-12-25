package com.midotheeng.gambit

import android.Manifest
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
import java.time.LocalDate
import java.time.ZoneId

/**
 * The daily study reminder and the end-of-part alert. Both are single system alarms:
 * nothing runs in between, so they cost practically no battery.
 */
object Reminders {
    const val DAILY = "com.midotheeng.gambit.DAILY"
    const val TIMER = "com.midotheeng.gambit.TIMER"
    private const val CH_DAILY = "daily"
    private const val CH_TIMER = "timer"
    private const val ID_DAILY = 1
    private const val ID_TIMER = 2

    private fun alarm(ctx: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        ctx, action.hashCode(), Intent(ctx, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun setAt(ctx: Context, at: Long, action: String) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(ctx, action))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(ctx, action))
    }

    /** Sets (or clears) the next daily reminder. Safe to call as often as you like. */
    fun schedule(ctx: Context) {
        if (!Store.reminderOn) {
            ctx.getSystemService(AlarmManager::class.java).cancel(alarm(ctx, DAILY))
            return
        }
        val zone = ZoneId.systemDefault()
        fun at(d: LocalDate) = d.atTime(Store.reminderMin / 60, Store.reminderMin % 60).atZone(zone).toInstant().toEpochMilli()
        val day = LocalDate.now()
        val next = at(day).takeIf { it > System.currentTimeMillis() + 1000 } ?: at(day.plusDays(1))
        setAt(ctx, next, DAILY)
    }

    fun scheduleTimer(ctx: Context) {
        if (Store.timerEnd > 0) setAt(ctx, Store.timerEnd, TIMER)
        else ctx.getSystemService(AlarmManager::class.java).cancel(alarm(ctx, TIMER))
    }

    fun allowed(ctx: Context) =
        (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun show(ctx: Context, id: Int, channel: String, title: String, text: String) {
        if (!allowed(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_DAILY, t("تنبيه المذاكرة", "Study reminder"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_TIMER, t("مؤقت الأجزاء", "Part timer"), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            ctx, 10, Intent(ctx, MainActivity::class.java).putExtra("today", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        nm.notify(
            id,
            NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat_pawn)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .build(),
        )
    }

    fun daily(ctx: Context) {
        val left = Plan.steps().filter { !Plan.done(it.id) }
        if (left.isEmpty() || StudyTimer.active()) return // finished, or already studying
        show(
            ctx, ID_DAILY, CH_DAILY, t("وقت الشطرنج ♟ ${Plan.dayTitle()}", "Chess time ♟ ${Plan.dayTitle()}"),
            left.joinToString(" • ") { t("${it.title} (${it.minutes} د)", "${it.title} (${it.minutes} min)") },
        )
    }

    fun partOver(ctx: Context, key: String) {
        val day = key.substringBefore(":").toLongOrNull() ?: return
        val steps = Plan.steps(day)
        val finished = steps.firstOrNull { it.id == key.substringAfter(":") } ?: return
        val next = steps.firstOrNull { !Plan.done(it.id, day) }
        show(
            ctx, ID_TIMER, CH_TIMER, t("خلص وقت: ${finished.title}", "Time's up: ${finished.title}"),
            next?.let { t("اللي بعده: ${it.title} (${it.minutes} دقيقة)", "Next: ${it.title} (${it.minutes} min)") }
                ?: t("خلصت خطة النهارده. برافو!", "Today's plan is finished. Well done!"),
        )
    }
}

/** One countdown at a time. Only its end time is stored, so it survives closing the app. */
object StudyTimer {
    fun left(): Long = if (Store.timerEnd > 0) (Store.timerEnd - System.currentTimeMillis()).coerceAtLeast(0) else Store.timerLeft

    /** Is a part of today running or paused? One left over from another day never blocks today. */
    fun active(): Boolean = Store.timerKey.startsWith("${today()}:")

    fun start(ctx: Context, key: String, minutes: Int) {
        Store.setTimer(key, System.currentTimeMillis() + minutes * 60_000L, 0)
        Reminders.scheduleTimer(ctx)
    }

    fun pause(ctx: Context) {
        Store.setTimer(Store.timerKey, 0, left())
        Reminders.scheduleTimer(ctx)
    }

    fun resume(ctx: Context) {
        Store.setTimer(Store.timerKey, System.currentTimeMillis() + Store.timerLeft, 0)
        Reminders.scheduleTimer(ctx)
    }

    fun stop(ctx: Context) {
        Store.setTimer("", 0, 0)
        Reminders.scheduleTimer(ctx)
    }

    /** Ticks the part off when its time has run out. Returns its key the first time only. */
    @Synchronized
    fun finishIfOver(ctx: Context): String? {
        val key = Store.timerKey
        if (key.isBlank() || Store.timerEnd <= 0 || System.currentTimeMillis() < Store.timerEnd) return null
        stop(ctx)
        Plan.setDone(key, true)
        return key
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.init(ctx)
        when (intent.action) {
            Reminders.DAILY -> {
                Reminders.schedule(ctx)
                if (Store.ghToken.isBlank()) { Reminders.daily(ctx); return }
                // ask first: the plan may already be finished on the other device
                val pending = goAsync()
                Thread {
                    val sync = Thread { Cloud.sync() }
                    sync.start()
                    sync.join(7000) // offline or slow: remind anyway
                    runCatching { Reminders.daily(ctx) }
                    pending.finish()
                }.start()
            }
            Reminders.TIMER -> StudyTimer.finishIfOver(ctx)?.let { Reminders.partOver(ctx, it) }
            // restart, app update, clock or time-zone change: alarms must be set again
            else -> { Reminders.schedule(ctx); Reminders.scheduleTimer(ctx) }
        }
    }
}
