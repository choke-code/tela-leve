package com.screentime.core.common.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.screentime.core.common.Constants
import com.screentime.core.common.isPrivateDnsStrict

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.LOCKED_BOOT_COMPLETED" ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            Log.d("BootReceiver", "Boot completed: $action")

            val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            val monitoringEnabled = prefs.getBoolean("monitoring_enabled", true)
            val vpnEnabled = prefs.getBoolean("vpn_enabled", false)
            val autoStartVpn = prefs.getBoolean("auto_start_vpn", true)

            if (monitoringEnabled) {
                runCatching {
                    ContextCompat.startForegroundService(
                        context,
                        Intent().setClassName(
                            context,
                            "com.screentime.feature.blocking.service.AppMonitorService"
                        )
                    )
                }
            }

            // Com DNS privado fixo a VPN local derruba a resolucao do sistema
            // ("nao foi possivel acessar o servidor DNS privado"). Melhor nao
            // religar sozinho e deixar o usuario escolher na tela Sites.
            if (vpnEnabled && autoStartVpn && !context.isPrivateDnsStrict()) {
                runCatching {
                    android.net.VpnService.prepare(context)
                    ContextCompat.startForegroundService(
                        context,
                        Intent().setClassName(
                            context,
                            "com.screentime.feature.sites.service.DnsVpnService"
                        )
                    )
                }
            }

            DailyResetScheduler.reschedule(context)
        }
    }
}

object DailyResetScheduler {
    fun reschedule(context: Context) {
        // Agendamento do reset diario e feito via WorkManager no modulo feature:blocking.
    }
}
