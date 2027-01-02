package com.screentime.core.common

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Intent que abre o app direto na tela de Sono. Usado pelas notificacoes da
 * rotina de sono (confirmacao ao acordar e aviso antes de dormir).
 */
internal fun createOpenSleepIntent(context: Context): Intent {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent().setClassName(context.packageName, "com.screentime.app.MainActivity")
    return launch.apply {
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        putExtra(SleepConfirmationNotifier.EXTRA_OPEN_SLEEP, true)
    }
}

/**
 * Notificacao e reagendamento do aviso 30 min antes de dormir (inicio da
 * janela WIND_DOWN da rotina de sono).
 */
object SleepRoutineNotifier {

    const val CHANNEL_ID = "sleep_wind_down"
    private const val NOTIFICATION_ID = 0x51EE02
    private const val CONTENT_INTENT_REQUEST_CODE = 0x51EE03

    private val lock = Any()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rotina de sono",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Aviso 30 minutos antes do horário de dormir"
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Mostra o aviso se agora estiver na janela WIND_DOWN da rotina ativa.
     * Idempotente: o mesmo [SleepWindow.windowStartMillis] so notifica uma vez.
     * Retorna true quando a notificacao foi publicada agora.
     */
    fun notifyWindDownIfNeeded(
        context: Context,
        now: Long = System.currentTimeMillis()
    ): Boolean = synchronized(lock) {
        runCatching {
            notifyWindDownLocked(context.applicationContext, now)
        }.getOrDefault(false)
    }

    private fun notifyWindDownLocked(appContext: Context, now: Long): Boolean {
        val prefs = appContext.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val config = SleepRoutineConfig.fromPreferences(prefs)
        if (!config.enabled) return false
        if (!SleepRoutineSchedule.isValidConfig(
                config.sleepTimeMinutes,
                config.wakeTimeMinutes,
                config.wakeBlockMinutes
            )
        ) return false

        val window = SleepRoutineSchedule.evaluate(now, config) ?: return false
        if (window.phase != SleepPhase.WIND_DOWN) return false
        if (SleepRoutineSchedule.isBypassed(prefs, window.windowStartMillis)) return false

        val lastNotified = prefs.getLong(
            Constants.KEY_SLEEP_LAST_NOTIFIED_WINDOW_START,
            -1L
        )
        if (lastNotified == window.windowStartMillis) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false

        ensureChannel(appContext)
        val sleepLabel = formatTimeOfDayMinutes(config.sleepTimeMinutes)
        val title = "Faltam 30 min para dormir"
        val text = "Desacelere: feche as telas, leia um livro ou tome um banho. " +
            "Horário de dormir: $sleepLabel."
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            CONTENT_INTENT_REQUEST_CODE,
            createOpenSleepIntent(appContext),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        prefs.edit()
            .putLong(
                Constants.KEY_SLEEP_LAST_NOTIFIED_WINDOW_START,
                window.windowStartMillis
            )
            .apply()
        return true
    }

    /** Remove so a notificacao ja exibida (mantem o controle de ja notificado). */
    fun cancelNotification(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID)
        }
    }
}

/**
 * Agenda/cancela o alarme do inicio da janela WIND_DOWN e o aviso pendente.
 */
object SleepRoutineScheduler {

    private const val ACTION_SLEEP_REMINDER = "com.screentime.app.ACTION_SLEEP_REMINDER"
    private const val ALARM_REQUEST_CODE = 0x51EE10

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, com.screentime.core.common.receiver.SleepReminderReceiver::class.java)
            .setAction(ACTION_SLEEP_REMINDER)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Le a rotina atual e agenda o proximo inicio de janela. Se a rotina
     * estiver desligada ou invalida, cancela alarme, notificacao e o controle
     * de "ja notificado".
     */
    fun reschedule(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            val config = SleepRoutineConfig.fromPreferences(prefs)
            val now = System.currentTimeMillis()
            val nextStart = SleepRoutineSchedule.nextWindowStart(now, config)
            if (nextStart == null) {
                cancelInternal(appContext)
                return
            }
            // Se a rotina foi ligada/ajustada ja dentro da janela de 30 min,
            // mostra o aviso agora (idempotente por janela).
            SleepRoutineNotifier.notifyWindDownIfNeeded(appContext, now)
            val alarmManager = appContext.getSystemService(AlarmManager::class.java)
                ?: return
            val pendingIntent = alarmPendingIntent(appContext)
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
            runCatching {
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextStart,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextStart,
                        pendingIntent
                    )
                }
            }.onFailure {
                // Sem permissao de alarme exato (Android 12+): usa o modo
                // tolerante a Doze, que nao exige permissao adicional.
                runCatching {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextStart,
                        pendingIntent
                    )
                }
            }
        }
    }

    /** Cancela alarme, notificacao e o registro da ultima janela notificada. */
    fun cancel(context: Context) {
        runCatching { cancelInternal(context.applicationContext) }
    }

    private fun cancelInternal(appContext: Context) {
        runCatching {
            appContext.getSystemService(AlarmManager::class.java)
                ?.cancel(alarmPendingIntent(appContext))
        }
        runCatching { alarmPendingIntent(appContext).cancel() }
        SleepRoutineNotifier.cancelNotification(appContext)
        appContext.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(Constants.KEY_SLEEP_LAST_NOTIFIED_WINDOW_START)
            .apply()
    }
}
