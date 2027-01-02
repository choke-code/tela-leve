package com.screentime.core.common

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Uma noite de sono registrada (manual ou detectada automaticamente).
 *
 * [nightKey] e o horario previsto de acordar (epoch ms) e identifica a noite:
 * assim a deteccao automatica e o botao manual nao criam dois registros para
 * a mesma noite.
 */
data class SleepSession(
    val nightKey: Long,
    val startedAt: Long,
    val targetWakeAt: Long,
    val endedAt: Long?,
    val autoStarted: Boolean,
    val confirmed: Boolean?,
    val confirmedAt: Long?,
    val notified: Boolean
) {
    val isActive: Boolean get() = endedAt == null

    fun durationMillis(now: Long = System.currentTimeMillis()): Long =
        ((endedAt ?: now) - startedAt).coerceAtLeast(0L)

    /** A confirmacao fica disponivel 30 min depois de acordar. */
    fun confirmDueAt(): Long =
        (endedAt ?: targetWakeAt) +
            Constants.SLEEP_CONFIRM_DELAY_MINUTES * 60_000L

    val pointsEarned: Int get() = if (confirmed == true) 1 else 0
}

data class SleepTrackerSnapshot(
    val sessions: List<SleepSession>,
    val active: SleepSession?,
    val pendingConfirmation: SleepSession?,
    val totalPoints: Int,
    val streak: Int
) {
    val completedSessions: List<SleepSession>
        get() = sessions.filter { it.endedAt != null }

    companion object {
        val EMPTY = SleepTrackerSnapshot(emptyList(), null, null, 0, 0)
    }
}

/**
 * Registro de sono em SharedPreferences (JSON), sincrono para ser usado pelo
 * servico de acessibilidade e pela interface.
 *
 * - Manual: botao "Estou dormindo" inicia a contagem e "Acordei agora" encerra.
 * - Automatico: se a tela ficar apagada por 30 min dentro do horario de dormir
 *   (fase NIGHT da rotina), a noite e registrada sozinha a partir do momento
 *   em que o celular foi deixado de lado.
 * - Depois de 30 min do horario de acordar, o app pergunta se acordou na hora
 *   certa; cada "sim" vale +1 ponto e aumenta a sequencia de noites.
 */
object SleepTracker {

    private const val KEY_SESSIONS = "sleep_sessions_v1"
    private const val KEY_LAST_SCREEN_OFF = "sleep_last_screen_off_ms"

    private const val MAX_SESSIONS = 60
    private const val MAX_SESSION_MS = 16L * 60 * 60 * 1000
    private const val MAX_LATE_WAKE_MS = 4L * 60 * 60 * 1000
    private const val CONFIRM_WINDOW_MS = 24L * 60 * 60 * 1000

    /** Fim real da noite: tela acendeu depois de acordar, com limite de seguranca. */
    private fun cappedEnd(startedAt: Long, targetWakeAt: Long, now: Long): Long =
        minOf(now, targetWakeAt + MAX_LATE_WAKE_MS, startedAt + MAX_SESSION_MS)
            .coerceAtLeast(startedAt)

    private val lock = Any()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)

    private fun JSONObject.optNullableLong(name: String): Long? =
        if (!has(name) || isNull(name)) null else optLong(name)

    private fun JSONObject.optNullableBoolean(name: String): Boolean? =
        if (!has(name) || isNull(name)) null else optBoolean(name)

    private fun SleepSession.toJson(): JSONObject = JSONObject().apply {
        put("nightKey", nightKey)
        put("startedAt", startedAt)
        put("targetWakeAt", targetWakeAt)
        put("endedAt", endedAt ?: JSONObject.NULL)
        put("autoStarted", autoStarted)
        put("confirmed", confirmed ?: JSONObject.NULL)
        put("confirmedAt", confirmedAt ?: JSONObject.NULL)
        put("notified", notified)
    }

    private fun sessionFromJson(obj: JSONObject): SleepSession? = runCatching {
        SleepSession(
            nightKey = obj.getLong("nightKey"),
            startedAt = obj.getLong("startedAt"),
            targetWakeAt = obj.getLong("targetWakeAt"),
            endedAt = obj.optNullableLong("endedAt"),
            autoStarted = obj.optBoolean("autoStarted", false),
            confirmed = obj.optNullableBoolean("confirmed"),
            confirmedAt = obj.optNullableLong("confirmedAt"),
            notified = obj.optBoolean("notified", false)
        )
    }.getOrNull()

    private fun loadSessions(prefs: SharedPreferences): List<SleepSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    sessionFromJson(obj)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList()).sortedByDescending { it.targetWakeAt }
    }

    private fun saveSessions(prefs: SharedPreferences, sessions: List<SleepSession>) {
        val array = JSONArray()
        sessions.sortedByDescending { it.targetWakeAt }
            .take(MAX_SESSIONS)
            .forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_SESSIONS, array.toString()).apply()
    }

    /**
     * Encerra sessoes ativas cujo horario de acordar ja passou. Sem isso, uma
     * noite com o servico parado ficaria "dormindo" para sempre.
     */
    private fun loadAndFinalize(prefs: SharedPreferences, now: Long): List<SleepSession> {
        val current = loadSessions(prefs)
        var changed = false
        val updated = current.map { session ->
            if (session.isActive && now >= session.targetWakeAt) {
                changed = true
                session.copy(
                    endedAt = cappedEnd(session.startedAt, session.targetWakeAt, now)
                )
            } else session
        }
        if (changed) saveSessions(prefs, updated)
        return updated.sortedByDescending { it.targetWakeAt }
    }

    fun snapshot(context: Context, now: Long = System.currentTimeMillis()): SleepTrackerSnapshot =
        synchronized(lock) {
            val prefs = prefs(context)
            val sessions = loadAndFinalize(prefs, now)
            val active = sessions.firstOrNull { it.isActive }
            val pending = sessions.firstOrNull { session ->
                session.endedAt != null &&
                    session.confirmed == null &&
                    now >= session.confirmDueAt() &&
                    now - session.confirmDueAt() <= CONFIRM_WINDOW_MS
            }
            val totalPoints = sessions.count { it.confirmed == true }
            var streak = 0
            for (session in sessions) {
                when (session.confirmed) {
                    true -> streak++
                    false -> break
                    null -> {
                        // Noite ainda em andamento ou confirmacao ainda aberta:
                        // segue para a noite anterior. Prazo vencido quebra a sequencia.
                        val stillOpen = session.endedAt == null ||
                            now - session.confirmDueAt() <= CONFIRM_WINDOW_MS
                        if (!stillOpen) break
                    }
                }
            }
            SleepTrackerSnapshot(
                sessions = sessions,
                active = active,
                pendingConfirmation = pending,
                totalPoints = totalPoints,
                streak = streak
            )
        }

    fun activeSession(context: Context, now: Long = System.currentTimeMillis()): SleepSession? =
        snapshot(context, now).active

    fun tick(context: Context, now: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            loadAndFinalize(prefs(context), now)
        }
    }

    /**
     * Horario previsto de acordar para uma contagem iniciada agora, seguindo
     * a mesma regra de [startManual] (se o proximo horario estiver a mais de
     * 16h, usa 8h a partir de agora).
     */
    fun predictWakeAt(context: Context, now: Long = System.currentTimeMillis()): Long {
        val config = SleepRoutineConfig.fromPreferences(prefs(context))
        val nextWakeAt = SleepRoutineSchedule.nextWakeAt(now, config.wakeTimeMinutes)
        return if (nextWakeAt - now > 16L * 60 * 60 * 1000) {
            now + 8L * 60 * 60 * 1000
        } else {
            nextWakeAt
        }
    }

    /** Inicia a contagem pelo botao "Estou dormindo". */
    fun startManual(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        synchronized(lock) {
            val prefs = prefs(context)
            val sessions = loadAndFinalize(prefs, now).toMutableList()
            if (sessions.any { it.isActive }) return@synchronized false
            val targetWakeAt = predictWakeAt(context, now)
            if (sessions.any { it.nightKey == targetWakeAt }) return@synchronized false
            val session = SleepSession(
                nightKey = targetWakeAt,
                startedAt = now,
                targetWakeAt = targetWakeAt,
                endedAt = null,
                autoStarted = false,
                confirmed = null,
                confirmedAt = null,
                notified = false
            )
            sessions.add(0, session)
            saveSessions(prefs, sessions)
            runCatching { SleepConfirmationNotifier.cancel(context) }
            runCatching { SleepRoutineNotifier.cancelNotification(context) }
            true
        }

    /** Encerra agora uma sessao ativa (botao "Acordei agora"). */
    fun endManual(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        synchronized(lock) {
            val prefs = prefs(context)
            val sessions = loadAndFinalize(prefs, now).toMutableList()
            val index = sessions.indexOfFirst { it.isActive }
            if (index < 0) return@synchronized false
            val session = sessions[index]
            val end = maxOf(now, session.startedAt)
            sessions[index] = session.copy(endedAt = end)
            saveSessions(prefs, sessions)
            true
        }

    /**
     * Corrige o inicio de uma noite em andamento (ex.: detectada automaticamente
     * cedo demais porque o celular ficou sem uso). Recomeca a contagem agora.
     */
    fun restartActive(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        synchronized(lock) {
            val prefs = prefs(context)
            val sessions = loadAndFinalize(prefs, now).toMutableList()
            val index = sessions.indexOfFirst { it.isActive && now < it.targetWakeAt }
            if (index < 0) return@synchronized false
            val session = sessions[index]
            sessions[index] = session.copy(startedAt = now, autoStarted = false)
            saveSessions(prefs, sessions)
            true
        }

    /** Responde "acordou na hora certa?"; sim soma +1 ponto. */
    fun confirm(
        context: Context,
        nightKey: Long,
        onTime: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean = synchronized(lock) {
        val prefs = prefs(context)
        val sessions = loadAndFinalize(prefs, now)
        var changed = false
        val updated = sessions.map { session ->
            if (session.nightKey == nightKey && session.endedAt != null && session.confirmed == null) {
                changed = true
                session.copy(confirmed = onTime, confirmedAt = now)
            } else session
        }
        if (!changed) return@synchronized false
        saveSessions(prefs, updated)
        runCatching { SleepConfirmationNotifier.cancel(context) }
        true
    }

    /** Sessao que ja pode receber a notificacao de confirmacao (uma vez so). */
    fun nextConfirmationToNotify(
        context: Context,
        now: Long = System.currentTimeMillis()
    ): SleepSession? = synchronized(lock) {
        val prefs = prefs(context)
        loadAndFinalize(prefs, now).firstOrNull { session ->
            session.endedAt != null &&
                session.confirmed == null &&
                !session.notified &&
                now >= session.confirmDueAt() &&
                now - session.confirmDueAt() <= CONFIRM_WINDOW_MS
        }
    }

    fun markConfirmationNotified(
        context: Context,
        nightKey: Long,
        now: Long = System.currentTimeMillis()
    ) = synchronized(lock) {
        val prefs = prefs(context)
        val sessions = loadAndFinalize(prefs, now)
        val updated = sessions.map { session ->
            if (session.nightKey == nightKey) session.copy(notified = true) else session
        }
        saveSessions(prefs, updated)
    }

    /** Guarda quando a tela apagou (usado pela deteccao automatica). */
    fun onScreenOff(context: Context, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_SCREEN_OFF, now).apply()
    }

    /**
     * Quando o servico sobe com a tela ja apagada, grava o instante atual como
     * inicio aproximado. Assim uma noite em andamento ainda e detectada.
     */
    fun onScreenOffIfMissing(context: Context, now: Long = System.currentTimeMillis()) {
        val prefs = prefs(context)
        if (prefs.getLong(KEY_LAST_SCREEN_OFF, 0L) <= 0L) {
            prefs.edit().putLong(KEY_LAST_SCREEN_OFF, now).apply()
        }
    }

    /**
     * Chamado quando a tela acende. Se ficou apagada por pelo menos 30 min
     * dentro da fase de dormir (NIGHT), registra a noite automaticamente.
     *
     * @return true se uma noite foi detectada/registrada agora.
     */
    fun onScreenOn(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        synchronized(lock) {
            val prefs = prefs(context)
            val offAt = prefs.getLong(KEY_LAST_SCREEN_OFF, 0L)
            prefs.edit().putLong(KEY_LAST_SCREEN_OFF, 0L).apply()
            if (offAt <= 0L) return@synchronized false
            val offDuration = now - offAt
            val minOff = Constants.SLEEP_AUTO_DETECT_MINUTES * 60_000L
            if (offDuration < minOff || offDuration > MAX_SESSION_MS) return@synchronized false

            val config = SleepRoutineConfig.fromPreferences(prefs)
            if (!config.enabled) return@synchronized false
            val window = findNightWindow(offAt, now, config) ?: return@synchronized false
            val sessions = loadAndFinalize(prefs, now).toMutableList()

            val overlapStart = maxOf(offAt, window.sleepAtMillis)
            val overlapEnd = minOf(now, window.wakeAtMillis)
            if (overlapEnd - overlapStart < minOff) return@synchronized false
            if (sessions.any { it.nightKey == window.wakeAtMillis }) return@synchronized false
            if (sessions.any { it.isActive }) return@synchronized false

            // Conta a partir do horario de dormir configurado, nunca antes do
            // inicio da janela de dormir; evita contar o "desacelerar" como sono.
            val startedAt = maxOf(offAt, window.sleepAtMillis)
            val endedAt: Long? = if (now >= window.wakeAtMillis) {
                cappedEnd(startedAt, window.wakeAtMillis, now)
            } else {
                null
            }
            if (endedAt != null && endedAt <= startedAt) return@synchronized false

            val session = SleepSession(
                nightKey = window.wakeAtMillis,
                startedAt = startedAt,
                targetWakeAt = window.wakeAtMillis,
                endedAt = endedAt,
                autoStarted = true,
                confirmed = null,
                confirmedAt = null,
                notified = false
            )
            sessions.add(0, session)
            saveSessions(prefs, sessions)
            true
        }

    private fun findNightWindow(
        offAt: Long,
        onAt: Long,
        config: SleepRoutineConfig
    ): SleepWindow? {
        val lookup = config.copy(enabled = true)
        val duration = (onAt - offAt).coerceAtLeast(0L)
        val minOff = Constants.SLEEP_AUTO_DETECT_MINUTES * 60_000L
        val samples = longArrayOf(
            offAt,
            onAt,
            offAt + duration / 2,
            minOf(onAt, offAt + minOff),
            maxOf(offAt, onAt - 60_000L)
        )
        for (t in samples) {
            val window = SleepRoutineSchedule.evaluate(t, lookup) ?: continue
            val overlapStart = maxOf(offAt, window.sleepAtMillis)
            val overlapEnd = minOf(onAt, window.wakeAtMillis)
            if (overlapEnd - overlapStart >= minOff) return window
        }
        return null
    }

    fun clearAll(context: Context) {
        synchronized(lock) {
            prefs(context).edit()
                .remove(KEY_SESSIONS)
                .remove(KEY_LAST_SCREEN_OFF)
                .apply()
            runCatching { SleepConfirmationNotifier.cancel(context) }
        }
    }
}

/** Notificacao para confirmar se acordou na hora certa e somar o ponto. */
object SleepConfirmationNotifier {

    const val CHANNEL_ID = "sleep_confirmation"
    const val EXTRA_OPEN_SLEEP = "com.screentime.app.OPEN_SLEEP"
    private const val NOTIFICATION_ID = 0x51EE01

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Confirmação de sono",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Pergunta se você acordou na hora certa para somar pontos"
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyDue(context: Context, session: SleepSession): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        ensureChannel(context)
        val launch = createOpenSleepIntent(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val wakeCal = Calendar.getInstance().apply { timeInMillis = session.targetWakeAt }
        val wakeLabel = formatTimeOfDayMinutes(
            wakeCal.get(Calendar.HOUR_OF_DAY) * 60 + wakeCal.get(Calendar.MINUTE)
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Você acordou na hora certa?")
            .setContentText("Planejado para $wakeLabel. Toque para confirmar e ganhar +1 ponto.")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        true
    }.getOrDefault(false)

    fun cancel(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID)
        }
    }
}
