package com.screentime.feature.blocking.service

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.KeyguardManager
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
import com.screentime.core.common.SleepConfirmationNotifier
import com.screentime.core.common.SleepRoutineNotifier
import com.screentime.core.common.SleepRoutineSchedule
import com.screentime.core.common.SleepRoutineScheduler
import com.screentime.core.common.SleepTracker
import com.screentime.core.common.SleepWindow
import com.screentime.core.common.getTodayStartMillis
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

        /** Buraco maior que isso (servico parado/relogio mudou) nao e contado. */
        private const val MAX_CHECKPOINT_GAP_MS = 2 * 60_000L

        /** Duracao maxima aceita em uma unica gravacao (defensivo). */
        private const val MAX_RECORD_DURATION_MS = 24L * 60 * 60 * 1000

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

        /** Intervalo minimo entre aberturas do overlay de sono (evita duplicar intent). */
        private const val SLEEP_OVERLAY_DEBOUNCE_MS = 700L

        /** Ignora o fallback do UsageStats por instantes apos abrir relogio/telefone. */
        private const val SLEEP_ALLOWED_GRACE_MS = 3_000L

        /** Intervalo minimo entre reenvios forcados do overlay (traz o overlay de volta). */
        private const val SLEEP_FORCE_THROTTLE_MS = 500L

        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

        /**
         * Apps de relogio/alarme liberados durante a rotina de sono. Eles
         * podem ficar em primeiro plano sem o overlay (o usuario precisa
         * conseguir configurar alarme, ver horas e usar cronometro).
         */
        private val SLEEP_CLOCK_PACKAGES = setOf(
            "com.sec.android.app.clockpackage",
            "com.samsung.android.app.clockpack",
            "com.samsung.android.clock",
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.android.deskclock2",
            "com.miui.clock",
            "com.xiaomi.deskclock",
            "com.oplus.alarmclock",
            "com.coloros.alarmclock"
        )

        /**
         * Telefone/emergencia continuam acessiveis durante o bloqueio: o
         * Android sempre precisa permitir ligacoes (inclusive de emergencia).
         */
        private val SLEEP_PHONE_PACKAGES = setOf(
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.samsung.android.phone",
            "com.samsung.android.app.telephonyui",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.phone",
            "com.android.incallui",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.sec.android.emergencylauncher"
        )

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

    /** Controle da rotina de sono (bloqueio noturno/ao acordar). */
    private var lastSleepOverlayLaunchAt: Long = 0L

    /**
     * Quando relogio/telefone abrem, o overlay e fechado. O UsageStats pode
     * demorar ate o proximo ciclo para atualizar o app em primeiro plano;
     * essa janela curta evita reabrir o overlay em cima do app permitido.
     */
    @Volatile
    private var lastSleepAllowedForegroundAt: Long = 0L

    private val siteRefreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope.launch { rebuildSiteRules() }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    screenOn.value = true
                    val now = System.currentTimeMillis()
                    if (SleepTracker.onScreenOn(this@AppMonitorService, now)) {
                        Log.i(TAG, "Sono detectado automaticamente (30 min sem tela no horario de dormir)")
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    SleepTracker.onScreenOff(this@AppMonitorService, System.currentTimeMillis())
                    screenOn.value = false
                }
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
        // Reagenda o aviso 30 min antes de dormir caso o alarme tenha se perdido.
        runCatching { SleepRoutineScheduler.reschedule(this) }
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
        if (!screenOn.value) {
            SleepTracker.onScreenOffIfMissing(this, System.currentTimeMillis())
        }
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
        runCatching {
            SleepRoutineScheduler.reschedule(this)
            SleepRoutineNotifier.notifyWindDownIfNeeded(this)
        }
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

        val now = System.currentTimeMillis()
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // Durante a rotina de sono o bloqueio tem prioridade sobre os
            // bloqueios de site/limite e reage assim que uma janela muda.
            if (handleSleepWindowEvent(pkg, now)) return
        }
        if (pkg !in BROWSER_PACKAGES) return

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
        // Durante a rotina de sono o bloqueio noturno tem prioridade e cobre
        // qualquer app, inclusive navegadores.
        if (SleepRoutineSchedule.activeWindow(this, now) != null) return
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
        val now = System.currentTimeMillis()
        val todayStart = getTodayStartMillis()
        // Timestamp futuro (relogio alterado/corrupcao) e descartado.
        lastProcessedEventTime = prefs.getLong(KEY_LAST_EVENT, 0L).coerceIn(0L, now)

        val fg = prefs.getString(KEY_FG_PACKAGE, null)
        val sessionStart = prefs.getLong(KEY_SESSION_START, 0L)
        val checkpoint = prefs.getLong(KEY_CHECKPOINT, 0L)
        val interactive = runCatching {
            getSystemService(PowerManager::class.java)?.isInteractive ?: true
        }.getOrDefault(true)

        // So restaura sessao recente, do dia atual, coerente e com tela ligada.
        // Caso contrario descarta sem perder o lastProcessedEventTime valido.
        val sessionValid = fg != null &&
            interactive &&
            sessionStart in 1..now &&
            checkpoint in 1..now &&
            sessionStart >= todayStart &&
            checkpoint >= todayStart &&
            now - checkpoint <= MAX_CHECKPOINT_GAP_MS
        if (sessionValid) {
            currentForegroundPackage = fg
            currentSessionStart = sessionStart
            lastCheckpointTime = checkpoint
            foregroundStartTime = sessionStart
        } else {
            if (fg != null) {
                Log.w(
                    TAG,
                    "Sessao restaurada descartada: pkg=$fg inicio=$sessionStart " +
                        "checkpoint=$checkpoint interactive=$interactive"
                )
            }
            clearCurrentSession()
        }
        // Persiste o estado saneado para nao ressuscitar sessao invalida.
        persistState()
        Log.d(
            TAG,
            "Estado restaurado: pkg=${currentForegroundPackage ?: "-"} " +
                "ultimoEvento=${lastProcessedEventTime}"
        )
    }

    private fun clearCurrentSession() {
        currentForegroundPackage = null
        currentSessionStart = 0L
        lastCheckpointTime = 0L
        foregroundStartTime = 0L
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
        if (isRunning) {
            isRunning = false
            monitoringStatus.value = false
            pollingJob?.cancel()
            pollingJob = null
            blockTimers.values.forEach { it.cancel() }
            blockTimers.clear()
            Log.i(TAG, "Monitoramento parado")
        }
        clearCurrentSession()
        persistState()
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
                checkSleepRoutine(now)
                checkSleepTracker(now)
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
        if (currentSessionStart <= 0L || currentSessionStart > now) {
            // Sessao sem inicio valido: evita gravar intervalo absurdo.
            currentSessionStart = now
            foregroundStartTime = now
            lastCheckpointTime = now
            return
        }
        if (lastCheckpointTime <= 0L) {
            lastCheckpointTime = currentSessionStart
        }
        val delta = now - lastCheckpointTime
        if (delta <= 0L || delta > MAX_CHECKPOINT_GAP_MS) {
            // Buraco grande ou relogio fora de ordem: nao grava o intervalo.
            lastCheckpointTime = now
            return
        }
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
                        clearCurrentSession()
                    }
                }

                // Tela apagada/bloqueada nao conta como uso do app atual.
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    val pkg = currentForegroundPackage
                    if (pkg != null) {
                        closeSession(pkg, event.timeStamp)
                    }
                    clearCurrentSession()
                }
            }
        }
    }

    private suspend fun closeSession(packageName: String, end: Long) {
        // So grava o que ainda nao foi gravado pelo checkpoint.
        val start = if (lastCheckpointTime > 0) lastCheckpointTime else currentSessionStart
        val duration = end - start
        if (duration <= 0L || duration > MAX_CHECKPOINT_GAP_MS) return
        recordUsage(packageName, end, duration, countLaunch = true)
    }

    private suspend fun recordUsage(
        packageName: String,
        endTime: Long,
        duration: Long,
        countLaunch: Boolean
    ) {
        if (duration <= 0L || duration > MAX_RECORD_DURATION_MS) {
            Log.w(TAG, "Duracao invalida ignorada para $packageName: $duration")
            return
        }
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
        if (SleepRoutineSchedule.activeWindow(this, now) != null) return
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
        val todayStart = getTodayStartMillis()
        if (goal != null && goal.isSharedPool && goal.sharedLimitMillis > 0) {
            val packages = goal.packages
            if (packages.isNotEmpty()) {
                val groupUsed = dao.getUsageSumForPackagesOnce(packages, todayStart, todayStart) +
                    inFlightMillis(packageName, now)
                val goalRemaining = goal.sharedLimitMillis - groupUsed
                if (remaining == null || goalRemaining < remaining) {
                    remaining = goalRemaining
                    goalLimited = true
                }
            }
        } else {
            val goalLimit = goal?.limitFor(packageName) ?: 0L
            if (goalLimit > 0) {
                val usage = dao.getUsageHistory(packageName, todayStart).firstOrNull()
                val used = (usage?.totalForegroundMillis ?: 0L) + inFlightMillis(packageName, now)
                val goalRemaining = goalLimit - used
                if (remaining == null || goalRemaining < remaining) {
                    remaining = goalRemaining
                    goalLimited = true
                }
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
        // Se a rotina de sono esta ativa, ela manda no bloqueio: mostra a tela
        // de descanso em vez do aviso de limite/meta.
        val sleepWindow = SleepRoutineSchedule.activeWindow(this, System.currentTimeMillis())
        if (sleepWindow != null) {
            showSleepOverlay(sleepWindow, packageName)
            return
        }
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

    private fun isSleepInteractiveAllowed(packageName: String): Boolean =
        packageName in SLEEP_CLOCK_PACKAGES || packageName in SLEEP_PHONE_PACKAGES

    private fun isSystemUi(packageName: String): Boolean =
        packageName == SYSTEM_UI_PACKAGE

    private fun isKeyguardLocked(): Boolean = runCatching {
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    }.getOrDefault(false)

    private fun overlayMismatch(window: SleepWindow): Boolean =
        LockOverlayActivity.sleepOverlayPhase != window.phase ||
            LockOverlayActivity.sleepOverlayWindowStart != window.windowStartMillis

    /**
     * Reavalia a rotina de sono a cada ciclo de polling. Mantem o overlay
     * enquanto a janela estiver ativa, libera relogio/telefone e reabre o
     * bloqueio quando o usuario volta para a tela inicial ou outro app.
     */
    private fun checkSleepRoutine(now: Long) {
        // Fallback do alarme: com a tela ligada, garante o aviso de 30 min
        // antes de dormir mesmo se o AlarmManager nao disparou. Idempotente.
        SleepRoutineNotifier.notifyWindDownIfNeeded(this, now)
        val window = SleepRoutineSchedule.activeWindow(this, now)
        if (window == null) {
            if (LockOverlayActivity.isSleepOverlayVisible) {
                LockOverlayActivity.dismissSleepOverlay()
            }
            return
        }
        if (LockOverlayActivity.isCredentialPromptActive) return

        // Janela ativa do acessibilidade = app realmente em foco, inclusive
        // antes do UsageStats atualizar. Se for a barra de notificacoes ou a
        // tela de bloqueio (systemui), nao mexe no overlay: notificacoes
        // continuam acessiveis e o bloqueio volta quando o usuario sair.
        val activeWindowPkg = runCatching {
            rootInActiveWindow?.packageName?.toString()
        }.getOrNull()
        if (activeWindowPkg == SYSTEM_UI_PACKAGE) return

        val pkg = activeWindowPkg ?: currentForegroundPackage
        if (pkg == null) {
            if (LockOverlayActivity.isSleepOverlayVisible && overlayMismatch(window)) {
                showSleepOverlay(window, null)
            }
            return
        }

        if (pkg == packageName) {
            // Overlay do Tela Leve em primeiro plano: so atualiza se a fase mudou.
            if (LockOverlayActivity.isSleepOverlayForeground) {
                if (overlayMismatch(window)) showSleepOverlay(window, pkg)
            } else if (!isKeyguardLocked()) {
                // O app normal do Tela Leve tambem fica bloqueado no periodo.
                showSleepOverlay(window, pkg, force = true)
            }
            return
        }

        if (isSystemUi(pkg)) return

        if (isSleepInteractiveAllowed(pkg)) {
            lastSleepAllowedForegroundAt = now
            if (LockOverlayActivity.isSleepOverlayVisible) {
                LockOverlayActivity.dismissSleepOverlay()
            }
            return
        }

        if (isKeyguardLocked()) return
        if (now - lastSleepAllowedForegroundAt < SLEEP_ALLOWED_GRACE_MS) return
        showSleepOverlay(window, pkg, force = true)
    }

    /**
     * Reacao imediata a mudanca de janela (via acessibilidade). Retorna true
     * quando a rotina de sono esta ativa e o bloqueio noturno ja foi tratado.
     */
    private fun handleSleepWindowEvent(pkg: String, now: Long): Boolean {
        if (!isRunning) return false
        if (!prefs.getBoolean(Constants.KEY_SLEEP_ROUTINE_ENABLED, false)) return false
        val window = SleepRoutineSchedule.activeWindow(this, now) ?: return false
        if (LockOverlayActivity.isCredentialPromptActive) return true

        if (pkg == packageName) {
            if (LockOverlayActivity.isSleepOverlayForeground) {
                if (overlayMismatch(window)) showSleepOverlay(window, pkg)
            } else if (!isKeyguardLocked()) {
                showSleepOverlay(window, pkg, force = true)
            }
            return true
        }
        if (isSystemUi(pkg)) return true
        if (isSleepInteractiveAllowed(pkg)) {
            lastSleepAllowedForegroundAt = now
            if (LockOverlayActivity.isSleepOverlayVisible) {
                LockOverlayActivity.dismissSleepOverlay()
            }
            return true
        }
        if (!isKeyguardLocked()) showSleepOverlay(window, pkg, force = true)
        return true
    }

    private fun isAllowedAppLaunchGrace(now: Long): Boolean =
        now < LockOverlayActivity.allowedAppLaunchUntil

    /**
     * Encerra a noite no horario de acordar e, 30 min depois, avisa uma unica
     * vez para o usuario confirmar se acordou na hora certa (+1 ponto).
     */
    private fun checkSleepTracker(now: Long) {
        SleepTracker.tick(this, now)
        val due = SleepTracker.nextConfirmationToNotify(this, now) ?: return
        if (SleepConfirmationNotifier.notifyDue(this, due)) {
            SleepTracker.markConfirmationNotified(this, due.nightKey, now)
        }
    }

    private fun showSleepOverlay(window: SleepWindow, pkg: String?, force: Boolean = false) {
        val now = System.currentTimeMillis()
        // Enquanto o relogio/telefone esta abrindo, nao reabre o overlay por
        // cima do app permitido.
        if (isAllowedAppLaunchGrace(now)) return
        val mismatch = overlayMismatch(window)
        if (!force) {
            if (LockOverlayActivity.isSleepOverlayForeground && !mismatch) return
            if (!LockOverlayActivity.isSleepOverlayVisible &&
                now - lastSleepOverlayLaunchAt < SLEEP_OVERLAY_DEBOUNCE_MS
            ) return
        } else if (now - lastSleepOverlayLaunchAt < SLEEP_FORCE_THROTTLE_MS) {
            return
        }
        lastSleepOverlayLaunchAt = now
        Log.i(
            TAG,
            "Rotina de sono: bloqueando ${pkg ?: "-"} fase=${window.phase} " +
                "ate=${window.windowEndMillis}"
        )
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            putExtra("block_reason", "sleep")
            putExtra("sleep_phase", window.phase.name)
            putExtra("sleep_window_start_ms", window.windowStartMillis)
            putExtra("sleep_window_end_ms", window.windowEndMillis)
            putExtra("sleep_at_ms", window.sleepAtMillis)
            putExtra("sleep_wake_at_ms", window.wakeAtMillis)
            if (pkg != null) putExtra("package_name", pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao abrir overlay da rotina de sono", e)
        }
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
            SleepConfirmationNotifier.ensureChannel(this)
            SleepRoutineNotifier.ensureChannel(this)
            // Canais do antigo foreground service: nao existem mais.
            runCatching { manager.deleteNotificationChannel("app_monitor_v2") }
            runCatching { manager.deleteNotificationChannel("app_monitor") }
        }
    }

    private fun sendLimitNotification(packageName: String, goalLimited: Boolean = false) {
        val label = getAppLabel(packageName)
        val notification = NotificationCompat.Builder(this, CHANNEL_LIMITS)
            .setContentTitle(if (goalLimited) "Meta diária atingida" else "Limite atingido")
            .setContentText(
                if (goalLimited) "$label atingiu o limite diário da sua meta"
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
