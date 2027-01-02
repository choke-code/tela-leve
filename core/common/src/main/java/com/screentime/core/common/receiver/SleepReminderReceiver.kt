package com.screentime.core.common.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.screentime.core.common.SleepRoutineNotifier
import com.screentime.core.common.SleepRoutineScheduler

/** Recebe o alarme do inicio da janela WIND_DOWN e agenda o proximo dia. */
class SleepReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_SLEEP_REMINDER) return
        runCatching {
            val now = System.currentTimeMillis()
            SleepRoutineNotifier.notifyWindDownIfNeeded(context, now)
            SleepRoutineScheduler.reschedule(context)
        }.onFailure { Log.w(TAG, "Falha ao processar lembrete de sono", it) }
    }

    private companion object {
        const val TAG = "SleepReminderReceiver"
        const val ACTION_SLEEP_REMINDER = "com.screentime.app.ACTION_SLEEP_REMINDER"
    }
}
