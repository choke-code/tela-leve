package com.screentime.feature.blocking.service

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.screentime.core.common.isMonitorAccessibilityEnabled
import com.screentime.core.database.AppDatabase
import com.screentime.core.domain.model.UsageHistory
import com.screentime.feature.blocking.ui.LockOverlayActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * Monitor de apps.
 *
 * Roda como servico de acessibilidade (e nao como foreground service): o
 * sistema mantem o servico vivo enquanto ele estiver habilitado em
 * Configuracoes > Acessibilidade, sem notificacao permanente e sem aparecer
 * em "Aplicativos ativos" do One UI. O rastreamento continua sendo feito por
 * UsageStats (o servico de acessibilidade serve de "ancora" de ciclo de vida
 * e reage instantaneamente ao apertar o botao Pausar dos Ajustes).
 */
class AppMonitorService : AccessibilityService() {

    companion object {
        private const val TAG = "AppMonitorService"
        private const val CHANNEL_LIMITS = "app_limits"

        // Os eventos de uso vem com horario; consultar a cada 2s nao perde
        // nada e reduz pela metade os despertares da CPU em relacao a 900ms.
        private const val POLL_INTERVAL_MS = 2_000L
        private const val REQUERY_OVERLAP_MS = 15_000L

        /** De quanto em quanto tempo o tempo em andamento e gravado no banco. */
        private const val CHECKPOINT_INTERVAL_MS = 20_000L

        /** Limite de recuperacao ao religar depois de muito tempo parado. */
        private const val MAX_REPLAY_MS = 24L * 60 * 60 * 1000

        private const val MONITORING_ENABLED_KEY = "monitoring_enabled"
        private const val KEY_LAST_EVENT = "monitor_last_event_ms"
        private const val KEY_FG_PACKAGE = "monitor_fg_package"
        private const val KEY_SESSION_START = "monitor_session_start_ms"
        private const val KEY_CHECKPOINT = "monitor_checkpoint_ms"

        @Volatile
        var isRunning: Boolean = false
            private set

        val monitoringStatus = MutableStateFlow(false)

        @Volatile
        var currentForegroundPackage: String? = null

        @Volatile
        var foregroundStartTime: Long = 0

        private val blockTimers = ConcurrentHashMap<String, Job>()

        /**
         * Servico de acessibilidade nao pode ser iniciado por startService:
         * quem o liga e o sistema quando o usuario habilita o app em
         * Configuracoes > Acessibilidade. Mantido para compatibilidade dos
         * chamadores; apenas registra se ele esta habilitado.
         */
        fun start(context: Context) {
            Log.d(TAG, "start(): acessibilidade habilitada=${context.isMonitorAccessibilityEnabled()}")
        }

        fun stop(context: Context) {
            // O servico segue conectado (gerenciado pelo sistema); o flag
            // monitoring_enabled e o que liga/desliga o loop de monitoramento.
            Log.d(TAG, "stop(): pause solicitado via preferencias")
        }

        fun isMonitoringActive(): Boolean = isRunning
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val usageStatsManager: UsageStatsManager by lazy {
        getSystemService(UsageStatsManager::class.java)
    }
    private val pm: PackageManager by lazy { applicationContext.packageManager }
    private var database: AppDatabase? = null
    private var pollingJob: Job? = null
    private var currentSessionStart: Long = 0
    private var lastProcessedEventTime: Long = 0
    private var lastCheckpointTime: Long = 0
    private var lastSelfUsageSample: Long = 0

    private val prefs by lazy {
        getSharedPreferences(com.screentime.core.common.Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * O consumo so importa com a tela ligada. Parar o polling com a tela
     * apagada e o que evita gasto de bateria durante a noite/madrugada sem
     * perder dados: os eventos ficam no historico do Android e sao lidos de
     * volta quando a tela acende.
     */
    private val screenOn = MutableStateFlow(true)

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> screenOn.value = true
                Intent.ACTION_SCREEN_OFF -> screenOn.value = false
            }
        }
    }

    @Volatile
    private var connected = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == MONITORING_ENABLED_KEY) {
            val enabled = prefs.getBoolean(key, true)
            Log.d(TAG, "monitoring_enabled alterado para $enabled")
            if (enabled && connected) {
                if (!isRunning) {
                    restoreState()
                    startMonitoring()
                }
            } else if (isRunning) {
                persistState()
                stopMonitoring()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        database = AppDatabase.getInstance(this)
        createNotificationChannels()
        restoreState()
        registerScreenReceiver()
        runCatching { prefs.registerOnSharedPreferenceChangeListener(prefsListener) }
    }

    private fun registerScreenReceiver() {
        val power = getSystemService(PowerManager::class.java)
        screenOn.value = power?.isInteractive ?: true
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.onFailure { Log.w(TAG, "Nao foi possivel observar a tela", it) }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        Log.i(TAG, "Servico de acessibilidade conectado")
        if (prefs.getBoolean(MONITORING_ENABLED_KEY, true)) {
            startMonitoring()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // O rastreamento usa UsageStats (polling); o servico de acessibilidade
        // existe apenas para manter o processo vivo sem foreground service.
    }

    override fun onInterrupt() {
        Log.d(TAG, "onInterrupt")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.d(TAG, "onUnbind")
        connected = false
        stopMonitoring()
        return super.onUnbind(intent)
    }

    /**
     * O Android pode matar o servico (economia de bateria, One UI, reinicio).
     * Guardamos o estado em disco para que, ao voltar, o servico recupere os
     * eventos perdidos em vez de simplesmente zerar o acompanhamento.
     */
    private fun restoreState() {
        lastProcessedEventTime = prefs.getLong(KEY_LAST_EVENT, 0L)
        currentForegroundPackage = prefs.getString(KEY_FG_PACKAGE, null)
        currentSessionStart = prefs.getLong(KEY_SESSION_START, 0L)
        lastCheckpointTime = prefs.getLong(KEY_CHECKPOINT, 0L)

        if (currentForegroundPackage == null) {
            currentSessionStart = 0
            lastCheckpointTime = 0
        } else if (lastCheckpointTime <= 0) {
            lastCheckpointTime = currentSessionStart
        }
        Log.d(
            TAG,
            "Estado restaurado: pkg=${currentForegroundPackage ?: "-"} " +
                "ultimoEvento=${lastProcessedEventTime}"
        )
    }

    private fun persistState() {
        prefs.edit()
            .putLong(KEY_LAST_EVENT, lastProcessedEventTime)
            .putString(KEY_FG_PACKAGE, currentForegroundPackage)
            .putLong(KEY_SESSION_START, currentSessionStart)
            .putLong(KEY_CHECKPOINT, lastCheckpointTime)
            .apply()
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        connected = false
        runCatching { prefs.unregisterOnSharedPreferenceChangeListener(prefsListener) }
        runCatching { unregisterReceiver(screenReceiver) }
        persistState()
        stopMonitoring()
        scope.cancel()
        super.onDestroy()
    }

    private fun startMonitoring() {
        if (isRunning) return

        if (!hasUsageStatsPermission()) {
            Log.w(TAG, "Permissao de uso nao concedida")
            monitoringStatus.value = false
            return
        }

        isRunning = true
        monitoringStatus.value = true
        pollingJob = scope.launch { pollLoop() }
        Log.i(TAG, "Monitoramento iniciado")
    }

    private fun stopMonitoring() {
        if (!isRunning) return
        isRunning = false
        monitoringStatus.value = false
        pollingJob?.cancel()
        pollingJob = null
        blockTimers.values.forEach { it.cancel() }
        blockTimers.clear()
        currentForegroundPackage = null
        Log.i(TAG, "Monitoramento parado")
    }

    private suspend fun pollLoop() {
        val now0 = System.currentTimeMillis()
        var lastQueryTime = if (lastProcessedEventTime > 0) {
            maxOf(lastProcessedEventTime, now0 - MAX_REPLAY_MS)
        } else {
            now0 - REQUERY_OVERLAP_MS
        }

        while (scope.isActive && isRunning) {
            if (!screenOn.value) {
                // Fica suspenso, sem despertar a CPU, ate a tela acender.
                screenOn.first { it }
                // Ao voltar, a consulta abaixo recupera tudo que passou.
            }
            try {
                val now = System.currentTimeMillis()
                val events = usageStatsManager.queryEvents(lastQueryTime, now + REQUERY_OVERLAP_MS)
                lastQueryTime = now
                if (events != null) processUsageEvents(events, now)
                checkpointSession(now)
                sampleSelfUsage(now)
                persistState()
                delay(POLL_INTERVAL_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Erro no polling", e)
                delay(POLL_INTERVAL_MS * 2)
            }
        }
    }

    /**
     * Grava o tempo da sessao em andamento a cada ~20s. Sem isso, se o sistema
     * matar o servico, todo o tempo desde a abertura do app era perdido (a
     * sessao so era gravada quando o usuario saia do app).
     */
    private suspend fun checkpointSession(now: Long) {
        val pkg = currentForegroundPackage ?: return
        if (lastCheckpointTime <= 0) {
            lastCheckpointTime = currentSessionStart
        }
        val delta = now - lastCheckpointTime
        if (delta < CHECKPOINT_INTERVAL_MS) return
        recordUsage(pkg, now, delta, countLaunch = false)
        lastCheckpointTime = now
    }

    /**
     * Alimenta o relatorio de consumo do proprio app (Ajustes > Consumo do app).
     * Uma amostra por minuto basta: o relogio de CPU e cumulativo, entao nada
     * se perde entre amostras -- so a atribuicao para a hora certa.
     */
    private fun sampleSelfUsage(now: Long) {
        if (now - lastSelfUsageSample < 60_000L) return
        lastSelfUsageSample = now
        runCatching { com.screentime.core.common.SelfBatteryUsage.record(this) }
    }

    private suspend fun processUsageEvents(events: UsageEvents, now: Long) {
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)

            // A consulta usa uma sobreposicao de 15s para nao perder eventos.
            // Ignora eventos ja processados para nao contar o tempo duas vezes.
            if (event.timeStamp < lastProcessedEventTime) continue
            lastProcessedEventTime = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    val previous = currentForegroundPackage
                    if (previous != null && previous != event.packageName) {
                        closeSession(previous, event.timeStamp)
                    }
                    currentForegroundPackage = event.packageName
                    currentSessionStart = event.timeStamp
                    foregroundStartTime = event.timeStamp
                    lastCheckpointTime = event.timeStamp
                    if (event.packageName != null) {
                        checkAndScheduleBlock(event.packageName, now)
                    }
                }

                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (event.packageName != null && event.packageName == currentForegroundPackage) {
                        closeSession(event.packageName, event.timeStamp)
                        currentForegroundPackage = null
                        currentSessionStart = 0
                        lastCheckpointTime = 0
                        foregroundStartTime = 0
                    }
                }
            }
        }
    }

    private suspend fun closeSession(packageName: String, end: Long) {
        // So grava o que ainda nao foi gravado pelo checkpoint.
        val start = if (lastCheckpointTime > 0) lastCheckpointTime else currentSessionStart
        val duration = end - start
        if (duration <= 0) return
        recordUsage(packageName, end, duration, countLaunch = true)
    }

    private suspend fun recordUsage(
        packageName: String,
        endTime: Long,
        duration: Long,
        countLaunch: Boolean
    ) {
        val db = database ?: return
        try {
            val todayStart = com.screentime.core.common.getTodayStartMillis()
            val existing = db.appDao().getUsageHistory(packageName, todayStart).firstOrNull()
            val updated = UsageHistory(
                packageName = packageName,
                date = todayStart,
                totalForegroundMillis = (existing?.totalForegroundMillis ?: 0L) + duration,
                launchCount = (existing?.launchCount ?: 0) + if (countLaunch) 1 else 0,
                lastEventTimestamp = endTime
            )
            db.appDao().upsertUsageHistory(updated)
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao gravar uso de $packageName", e)
        }
    }

    private fun checkAndScheduleBlock(packageName: String, now: Long) {
        scope.launch {
            try {
                val db = database ?: return@launch
                val limit = db.appDao().getLimit(packageName).firstOrNull()
                if (limit == null || !limit.isEnabled) {
                    cancelBlockTimer(packageName)
                    return@launch
                }

                val schedules = db.appDao().getSchedulesForApp(packageName).firstOrNull().orEmpty()
                val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                val todaySchedule = schedules.firstOrNull { it.dayOfWeek == dayOfWeek }
                val effectiveLimit = todaySchedule?.limitMillis?.takeIf { it > 0 } ?: limit.dailyLimitMillis

                if (effectiveLimit <= 0) {
                    cancelBlockTimer(packageName)
                    return@launch
                }

                val todayStart = com.screentime.core.common.getTodayStartMillis()
                val usage = db.appDao().getUsageHistory(packageName, todayStart).firstOrNull()
                val usedMillis = usage?.totalForegroundMillis ?: 0L
                val inSession = if (packageName == currentForegroundPackage) {
                    now - foregroundStartTime
                } else 0L
                val currentUsed = usedMillis + inSession
                val remaining = effectiveLimit - currentUsed

                if (remaining <= 0) {
                    showLockOverlay(packageName)
                } else {
                    scheduleBlockTimer(packageName, remaining)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao verificar limite de $packageName", e)
            }
        }
    }

    private fun scheduleBlockTimer(packageName: String, remainingMillis: Long) {
        cancelBlockTimer(packageName)
        val job = scope.launch {
            try {
                delay(remainingMillis + getGracePeriodMillis())
                if (currentForegroundPackage == packageName && isStillOverLimit(packageName)) {
                    showLockOverlay(packageName)
                }
            } catch (e: CancellationException) {
                // cancelado
            }
        }
        blockTimers[packageName] = job
    }

    private fun cancelBlockTimer(packageName: String) {
        blockTimers.remove(packageName)?.cancel()
    }

    private suspend fun isStillOverLimit(packageName: String): Boolean {
        val db = database ?: return false
        val limit = db.appDao().getLimit(packageName).firstOrNull() ?: return false
        if (!limit.isEnabled) return false

        val schedules = db.appDao().getSchedulesForApp(packageName).firstOrNull().orEmpty()
        val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        val todaySchedule = schedules.firstOrNull { it.dayOfWeek == dayOfWeek }
        val effectiveLimit = todaySchedule?.limitMillis?.takeIf { it > 0 } ?: limit.dailyLimitMillis
        if (effectiveLimit <= 0) return false

        val todayStart = com.screentime.core.common.getTodayStartMillis()
        val usage = db.appDao().getUsageHistory(packageName, todayStart).firstOrNull()
        val storedMillis = usage?.totalForegroundMillis ?: 0L
        // A sessao atual ainda nao foi gravada no banco (so e gravada ao sair do app),
        // portanto soma o tempo em andamento para saber se o limite foi atingido agora.
        val inSession = if (packageName == currentForegroundPackage) {
            System.currentTimeMillis() - foregroundStartTime
        } else 0L
        return storedMillis + inSession >= effectiveLimit
    }

    private fun showLockOverlay(packageName: String) {
        Log.i(TAG, "Bloqueando $packageName")
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            putExtra("package_name", packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao abrir overlay", e)
        }
        sendLimitNotification(packageName)
    }

    private fun getGracePeriodMillis(): Long = 30_000L // 30s de tolerancia

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(AppOpsManager::class.java)
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun getAppLabel(packageName: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: Exception) {
        packageName
    }

    private fun openAppIntent(): PendingIntent {
        val intent = pm.getLaunchIntentForPackage(this.packageName)
            ?: Intent(Settings.ACTION_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val limits = NotificationChannel(
                CHANNEL_LIMITS,
                "Limites atingidos",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos quando um app atinge o limite diario"
            }
            manager.createNotificationChannel(limits)
            // Canais do antigo foreground service: nao existem mais.
            runCatching { manager.deleteNotificationChannel("app_monitor_v2") }
            runCatching { manager.deleteNotificationChannel("app_monitor") }
        }
    }

    private fun sendLimitNotification(packageName: String) {
        val label = getAppLabel(packageName)
        val notification = NotificationCompat.Builder(this, CHANNEL_LIMITS)
            .setContentTitle("Limite atingido")
            .setContentText("$label excedeu o tempo limite diario")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify((packageName.hashCode() and 0x7FFFFFFF), notification)
    }
}
