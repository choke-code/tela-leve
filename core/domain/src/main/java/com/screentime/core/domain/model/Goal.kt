package com.screentime.core.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Meta (goal): um compromisso de tempo para um ou mais apps.
 *
 * Durante o periodo escolhido (1 semana, 3 semanas ou 1 mes), o tempo de uso
 * dos apps da meta e somado e limitado por semana ao [weeklyLimitMillis]. Os
 * limites diarios e a programacao semanal de cada app continuam valendo (o que
 * estourar primeiro bloqueia).
 *
 * A meta so pode ser encerrada antes do prazo com PIN (ou senha do celular).
 */
@Entity(tableName = "goals")
@Serializable
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Pacotes dos apps da meta, separados por virgula. */
    val packageNames: String = "",
    /** Limite semanal compartilhado entre os apps da meta. */
    val weeklyLimitMillis: Long = 0,
    /** Duracao escolhida: 7, 21 ou 30 dias. */
    val durationDays: Int = 7,
    val startAt: Long = System.currentTimeMillis(),
    val endAt: Long = System.currentTimeMillis() + 7L * DAY_MS,
    val createdAt: Long = System.currentTimeMillis(),
    /** Preenchido quando a meta foi encerrada antes do prazo. */
    val endedEarlyAt: Long? = null
) {
    val packages: List<String>
        get() = packageNames.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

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
    }
}
