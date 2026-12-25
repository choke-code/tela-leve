package com.screentime.core.data

import android.content.Context
import com.screentime.core.common.isDeviceSecure
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Controla o bloqueio por PIN do app.
 *
 * O PIN nao e pedido ao abrir o app: ele so protege acoes que removem ou
 * desativam bloqueios (excluir/desativar site, desligar filtro DNS, pausar
 * monitoramento, limpar/importar dados). Depois de acertar o PIN (ou a senha
 * do celular), as acoes ficam liberadas por uma janela curta, para nao pedir
 * o PIN a cada toque.
 */
@Singleton
class AppLockManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) {

    private var unlockedUntilMs: Long = 0L

    /** Fluxo do estado da protecao por PIN (para telas que reagem a ativacao). */
    val lockEnabledFlow: Flow<Boolean> get() = settingsRepository.pinLockEnabled

    suspend fun isLockEnabled(): Boolean = settingsRepository.pinLockEnabled.first()

    suspend fun isUnlocked(): Boolean =
        !isLockEnabled() || System.currentTimeMillis() < unlockedUntilMs

    suspend fun verifyPin(pin: String): Boolean {
        val ok = settingsRepository.verifyPin(pin)
        if (ok) extendSession()
        return ok
    }

    suspend fun unlockWithDeviceCredential() {
        extendSession()
    }

    fun lockNow() {
        unlockedUntilMs = 0L
    }

    suspend fun setPin(pin: String): Boolean {
        val ok = settingsRepository.setPin(pin)
        if (ok) lockNow()
        return ok
    }

    suspend fun disableLock() {
        settingsRepository.disablePinLock()
        lockNow()
    }

    fun isDeviceSecure(): Boolean = context.isDeviceSecure()

    private fun extendSession() {
        unlockedUntilMs = System.currentTimeMillis() + UNLOCK_WINDOW_MS
    }

    companion object {
        /** Tempo em que as acoes ficam liberadas depois de autenticar. */
        const val UNLOCK_WINDOW_MS = 60_000L
    }
}
