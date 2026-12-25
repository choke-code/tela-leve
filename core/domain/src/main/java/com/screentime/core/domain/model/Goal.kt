package com.screentime.core.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Meta (goal): um compromisso de limite DIARIO para um ou mais apps.
 *
 * Cada app da meta tem o seu proprio limite diario (ex.: YouTube 3h/dia,
 * Instagram 1h/dia), que zera todo dia. O limite fica travado pelo periodo
 * escolhido (1 semana, 3 semanas ou 1 mes): encerrar antes do prazo ou mexer
 * nos limites desses apps exige PIN (ou a senha do celular).
 *
 * Os limites diarios e a programacao semanal que o app ja tinha continuam
 * valendo (o que estourar primeiro bloqueia).
 */
@Entity(tableName = "goals")
@Serializable
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Limites diarios por app no formato "pacote=millis;pacote=millis". */
    val appLimits: String = "",
    /** Duracao escolhida: 7, 21 ou 30 dias. */
    val durationDays: Int = 7,
    val startAt: Long = System.currentTimeMillis(),
    val endAt: Long = System.currentTimeMillis() + 7L * DAY_MS,
    val createdAt: Long = System.currentTimeMillis(),
    /** Preenchido quando a meta foi encerrada antes do prazo. */
    val endedEarlyAt: Long? = null
) {
    /** Limite diario de cada app da meta (pacote -> millis). */
    val limits: Map<String, Long>
        get() = appLimits.split(';').mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val pkg = entry.substring(0, idx).trim()
            val millis = entry.substring(idx + 1).trim().toLongOrNull() ?: return@mapNotNull null
            if (pkg.isEmpty() || millis <= 0) null else pkg to millis
        }.toMap()

    val packages: List<String>
        get() = limits.keys.toList()

    fun limitFor(packageName: String): Long = limits[packageName] ?: 0L

    fun isActiveAt(now: Long = System.currentTimeMillis()): Boolean =
        endedEarlyAt == null && now < endAt

    val isCompleted: Boolean
        get() = endedEarlyAt == null && System.currentTimeMillis() >= endAt

    val wasEndedEarly: Boolean
        get() = endedEarlyAt != null

    val durationLabel: String
        get() = when (durationDays) {
            7 -> "1 semana"
            21 -> "3 semanas"
            30 -> "1 mês"
            else -> "$durationDays dias"
        }

    fun daysRemaining(now: Long = System.currentTimeMillis()): Int {
        val left = endAt - now
        if (left <= 0) return 0
        return ((left + DAY_MS - 1) / DAY_MS).toInt()
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val DURATION_ONE_WEEK = 7
        const val DURATION_THREE_WEEKS = 21
        const val DURATION_ONE_MONTH = 30
        const val RECOMMENDED_DURATION_DAYS = DURATION_ONE_WEEK
        val DURATION_OPTIONS = listOf(
            DURATION_ONE_WEEK,
            DURATION_THREE_WEEKS,
            DURATION_ONE_MONTH
        )

        fun encodeLimits(limits: Map<String, Long>): String =
            limits.filterValues { it > 0 }
                .entries
                .joinToString(";") { "${it.key}=${it.value}" }
    }
}
