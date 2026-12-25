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
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.screentime.core.common.Constants
import com.screentime.core.common.getTodayEndMillis
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.common.getWeekStartMillis
import com.screentime.core.common.isMonitorAccessibilityEnabled
import com.screentime.core.database.AppDatabase
import com.screentime.core.domain.model.Goal
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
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
import java.net.URI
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

        /** Intervalo minimo entre leituras da arvore de acessibilidade de um navegador. */
        private const val BROWSER_CHECK_INTERVAL_MS = 400L

        /** Revalida a lista de sites bloqueados de tempos em tempos, alem do broadcast. */
        private const val SITE_RULES_MAX_AGE_MS = 5 * 60_000L

        /** Evita disparar o overlay repetido para o mesmo site em sequencia. */
        private const val BLOCK_DEDUP_MS = 2_000L

        private const val MAX_ACCESSIBILITY_NODES = 500

        private val URL_VIEW_ID_HINTS = listOf("url", "location", "address", "omnibox", "domain")

        /** Navegadores conhecidos onde a barra de endereco expoe o dominio acessivelmente. */
        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.sec.android.app.sbrowser",
            "com.sec.android.app.sbrowser.beta",
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "org.mozilla.focus",
            "com.microsoft.emmx",
            "com.brave.browser",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.duckduckgo.mobile.android",
            "mark.via",
            "mark.via.gp",
            "org.kiwibrowser.browser",
            "com.kiwibrowser.browser",
            "com.vivaldi.browser",
            "com.ecosia.android",
            "com.qwant.liberty",
            "com.yandex.browser",
            "com.android.browser",
            "com.mi.globalbrowser",
            "com.heytap.browser",
            "com.transsion.phoenix"
        )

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

    private data class SiteRule(
        val baseDomain: String,
        val blockSubdomains: Boolean,
        val schedules: List<SiteSchedule>
    )

    @Volatile
    private var siteRules: List<SiteRule> = emptyList()

    @Volatile
    private var siteRulesLoadedAt: Long = 0L

    private var lastBrowserCheckAt: Long = 0L
    private var lastBlockedDomain: String? = null
    private var lastBlockedAt: Long = 0L

    private val siteRefreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope.launch { rebuildSiteRules() }
        }
    }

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
        registerSiteRefreshReceiver()
        scope.launch { rebuildSiteRules() }
        runCatching { prefs.registerOnSharedPreferenceChangeListener(prefsListener) }
    }

    private fun registerSiteRefreshReceiver() {
        runCatching {
            ContextCompat.registerReceiver(
                this,
                siteRefreshReceiver,
                IntentFilter(Constants.ACTION_REFRESH_DOMAIN_TRIE),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }.onFailure { Log.w(TAG, "Nao foi possivel observar mudancas de sites", it) }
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
        scope.launch { rebuildSiteRules() }
        if (prefs.getBoolean(MONITORING_ENABLED_KEY, true)) {
            startMonitoring()
        }
    }

    /**
     * O rastreamento de tempo continua sendo feito por UsageStats (polling).
     * Aqui usamos o conteudo acessivel apenas para ler a barra de endereco de
     * navegadores conhecidos e bloquear dominios da lista do usuario.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in BROWSER_PACKAGES) return

        val now = System.currentTimeMillis()
        if (now - siteRulesLoadedAt > SITE_RULES_MAX_AGE_MS) {
            scope.launch { rebuildSiteRules() }
        }
        if (siteRules.isEmpty()) return
        if (now - lastBrowserCheckAt < BROWSER_CHECK_INTERVAL_MS) return
        lastBrowserCheckAt = now

        try {
            val host = extractBrowserHost(event) ?: return
            val rule = findBlockedSite(host, now) ?: return
            blockSite(rule, host, pkg, now)
        } catch (e: Exception) {
            // Uma arvore de acessibilidade instavel nao pode derrubar o servico.
            Log.w(TAG, "Falha ao verificar site no navegador", e)
        }
    }

    private fun extractBrowserHost(event: AccessibilityEvent): String? {
        val pkg = event.packageName?.toString()
        val root = rootInActiveWindow
        if (root != null && (pkg == null || root.packageName?.toString() == pkg)) {
            findHostInTree(root)?.let { return it }
        }
        event.source?.let { source ->
            findHostInTree(source)?.let { return it }
        }
        for (i in 0 until event.text.size) {
            val text = event.text[i]?.toString() ?: continue
            if (text.trim().startsWith("http://", true) ||
                text.trim().startsWith("https://", true)
            ) {
                hostFromCandidate(text)?.let { return it }
            }
        }
        return null
    }

    private fun findHostInTree(root: AccessibilityNodeInfo): String? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var fallback: String? = null

        while (queue.isNotEmpty() && visited < MAX_ACCESSIBILITY_NODES) {
            val node = queue.removeFirst()
            visited++
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val idLooksLikeUrl = URL_VIEW_ID_HINTS.any { id.contains(it) }

            val texts = ArrayList<String>(2)
            node.text?.toString()?.let { texts.add(it) }
            node.contentDescription?.toString()?.let { texts.add(it) }

            if (idLooksLikeUrl) {
                for (text in texts) {
                    hostFromCandidate(text)?.let { return it }
                }
            }
            if (fallback == null) {
                for (text in texts) {
                    val trimmed = text.trim()
                    if (trimmed.startsWith("http://", true) ||
                        trimmed.startsWith("https://", true)
                    ) {
                        hostFromCandidate(trimmed)?.let { fallback = it }
                    }
                }
            }

            val childCount = node.childCount.coerceAtMost(60)
            for (i in 0 until childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return fallback
    }

    /** Converte o texto da barra de endereco em um host normalizado. */
    private fun hostFromCandidate(raw: String?): String? {
        val text = raw?.trim()?.lowercase().orEmpty()
        if (text.isEmpty() || text.length > 2048 || text.any { it.isWhitespace() }) return null
        val normalized = when {
            text.startsWith("http://") || text.startsWith("https://") -> text
            text.contains("://") -> return null
            else -> "https://$text"
        }
        val host = runCatching { URI(normalized).host }.getOrNull()
            ?.lowercase()?.trimEnd('.') ?: return null
        if (host.isEmpty() || !host.contains('.')) return null
        return host
    }

    private fun findBlockedSite(host: String, now: Long): SiteRule? {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        val day = cal.get(Calendar.DAY_OF_WEEK)
        val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return siteRules.firstOrNull { rule ->
            val domainMatches = host == rule.baseDomain ||
                (rule.blockSubdomains && host.endsWith(".${rule.baseDomain}"))
            if (!domainMatches) return@firstOrNull false
            val schedules = rule.schedules
            schedules.isEmpty() || schedules.any { it.dayOfWeek == day && it.isActiveAt(minutes) }
        }
    }

    private fun blockSite(rule: SiteRule, host: String, pkg: String, now: Long) {
        if (rule.baseDomain == lastBlockedDomain && now - lastBlockedAt < BLOCK_DEDUP_MS) return
        if (LockOverlayActivity.isOverlayVisible &&
            LockOverlayActivity.visibleSite == rule.baseDomain
        ) return

        lastBlockedDomain = rule.baseDomain
        lastBlockedAt = now
        Log.i(TAG, "Site bloqueado: ${rule.baseDomain} (host=$host, app=$pkg)")

        scope.launch {
            try {
                database?.siteDao()?.logAccessAttempt(
                    SiteAccessAttempt(
                        domain = rule.baseDomain,
                        packageName = pkg,
                        timestamp = now,
                        wasBlocked = true
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao registrar bloqueio de site", e)
            }
        }

        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            putExtra("blocked_site", rule.baseDomain)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao abrir overlay de site", e)
        }
    }

    private suspend fun rebuildSiteRules() {
        try {
            val db = database ?: return
            val sites = db.siteDao().getEnabledSites().first()
            val schedulesByDomain = db.siteDao().getAllSchedules().first().groupBy { it.domain }
            siteRules = sites.map { site ->
                SiteRule(
                    baseDomain = site.domain.removePrefix("*.").lowercase(),
                    blockSubdomains = site.blockSubdomains || site.isWildcard,
                    schedules = schedulesByDomain[site.domain].orEmpty()
                )
            }
            siteRulesLoadedAt = System.currentTimeMillis()
            Log.d(TAG, "Regras de sites atualizadas: ${siteRules.size}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao carregar regras de sites", e)
        }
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
        runCatching { unregisterReceiver(siteRefreshReceiver) }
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
        // O que foi importado do UsageStats ja esta no banco; nao recontamos
        // eventos anteriores ao momento da importacao.
        val importedUntil = prefs.getLong(Constants.KEY_HISTORY_IMPORT_TODAY, 0L)
        if (importedUntil in 1 until now0) {
            lastQueryTime = maxOf(lastQueryTime, importedUntil)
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
                if (now - siteRulesLoadedAt > SITE_RULES_MAX_AGE_MS) rebuildSiteRules()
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
            db.withTransaction {
                val existing = db.appDao().getUsageHistoryOnce(packageName, todayStart)
                val updated = UsageHistory(
                    packageName = packageName,
                    date = todayStart,
                    totalForegroundMillis = (existing?.totalForegroundMillis ?: 0L) + duration,
                    launchCount = (existing?.launchCount ?: 0) + if (countLaunch) 1 else 0,
                    lastEventTimestamp = endTime
                )
                db.appDao().upsertUsageHistory(updated)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao gravar uso de $packageName", e)
        }
    }

    /** Quanto ainda falta para bloquear o app e se quem manda nisso e a meta semanal. */
    private data class Allowance(
        val remainingMillis: Long,
        val goalLimited: Boolean
    )

    private fun checkAndScheduleBlock(packageName: String, now: Long) {
        scope.launch {
            try {
                val db = database ?: return@launch
                val allowance = computeAllowance(db, packageName, now)
                if (allowance == null) {
                    cancelBlockTimer(packageName)
                    return@launch
                }
                if (allowance.remainingMillis <= 0) {
                    showLockOverlay(packageName, allowance.goalLimited)
                } else {
                    scheduleBlockTimer(packageName, allowance.remainingMillis)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Erro ao verificar limite de $packageName", e)
            }
        }
    }

    /**
     * Calcula o menor tempo restante entre o limite diario/programacao do app e
     * o limite semanal da meta ativa que inclui o app. Retorna null quando o app
     * nao tem nenhum limite valido.
     *
     * O uso gravado no banco ja inclui os checkpoints da sessao atual; o trecho
     * ainda nao gravado (agora - ultimo checkpoint) e somado em [inFlightMillis].
     */
    private suspend fun computeAllowance(db: AppDatabase, packageName: String, now: Long): Allowance? {
        val dao = db.appDao()
        var remaining: Long? = null
        var goalLimited = false

        val limit = dao.getLimit(packageName).firstOrNull()
        if (limit != null && limit.isEnabled) {
            val schedules = dao.getSchedulesForApp(packageName).firstOrNull().orEmpty()
            val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
            val todaySchedule = schedules.firstOrNull { it.dayOfWeek == dayOfWeek }
            val effectiveLimit = todaySchedule?.limitMillis?.takeIf { it > 0 } ?: limit.dailyLimitMillis
            if (effectiveLimit > 0) {
                val todayStart = getTodayStartMillis()
                val usage = dao.getUsageHistory(packageName, todayStart).firstOrNull()
                val used = (usage?.totalForegroundMillis ?: 0L) + inFlightMillis(packageName, now)
                remaining = effectiveLimit - used
            }
        }

        val goal = findActiveGoalForPackage(dao, packageName, now)
        if (goal != null && goal.weeklyLimitMillis > 0) {
            val weekStart = getWeekStartMillis()
            val weekEnd = getTodayEndMillis()
            val stored = dao.getUsageSumForPackagesOnce(goal.packages, weekStart, weekEnd)
            val currentPkg = currentForegroundPackage
            val inFlight = if (currentPkg != null && goal.packages.contains(currentPkg)) {
                inFlightMillis(currentPkg, now)
            } else 0L
            val goalRemaining = goal.weeklyLimitMillis - (stored + inFlight)
            if (remaining == null || goalRemaining < remaining) {
                remaining = goalRemaining
                goalLimited = true
            }
        }

        val value = remaining ?: return null
        return Allowance(value, goalLimited)
    }

    private suspend fun findActiveGoalForPackage(
        dao: com.screentime.core.database.dao.AppDao,
        packageName: String,
        now: Long
    ): Goal? = dao.getAllGoalsOnce().firstOrNull {
        it.isActiveAt(now) && it.packages.contains(packageName)
    }

    /**
     * Tempo da sessao atual que ainda nao foi gravado no banco. O checkpoint
     * grava a cada ~20s e atualiza lastCheckpointTime, entao isso evita contar
     * o mesmo tempo duas vezes.
     */
    private fun inFlightMillis(packageName: String, now: Long): Long {
        if (packageName != currentForegroundPackage) return 0L
        if (lastCheckpointTime <= 0L) return 0L
        return (now - lastCheckpointTime).coerceAtLeast(0L)
    }

    private fun scheduleBlockTimer(packageName: String, remainingMillis: Long) {
        cancelBlockTimer(packageName)
        val job = scope.launch {
            try {
                delay(remainingMillis + getGracePeriodMillis())
                if (currentForegroundPackage == packageName) {
                    val db = database ?: return@launch
                    val allowance = computeAllowance(db, packageName, System.currentTimeMillis())
                    if (allowance != null && allowance.remainingMillis <= 0) {
                        showLockOverlay(packageName, allowance.goalLimited)
                    }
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

    private fun showLockOverlay(packageName: String, goalLimited: Boolean = false) {
        Log.i(TAG, "Bloqueando $packageName (meta=$goalLimited)")
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            putExtra("package_name", packageName)
            if (goalLimited) putExtra("block_reason", "goal")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao abrir overlay", e)
        }
        sendLimitNotification(packageName, goalLimited)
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

    private fun sendLimitNotification(packageName: String, goalLimited: Boolean = false) {
        val label = getAppLabel(packageName)
        val notification = NotificationCompat.Builder(this, CHANNEL_LIMITS)
            .setContentTitle(if (goalLimited) "Meta semanal atingida" else "Limite atingido")
            .setContentText(
                if (goalLimited) "$label atingiu o limite semanal da sua meta"
                else "$label excedeu o tempo limite diario"
            )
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
