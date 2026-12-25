package com.screentime.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Pedido de PIN pendente na tela (titulo e motivo exibidos no dialogo). */
data class PinRequest(
    val title: String,
    val message: String
)

/**
 * Executa uma acao sensivel na hora se o app estiver liberado; caso contrario
 * guarda a acao e publica [request] para a tela pedir o PIN.
 */
class PinGuard(private val lockManager: AppLockManager) {

    private val _request = MutableStateFlow<PinRequest?>(null)
    val request: StateFlow<PinRequest?> = _request

    private var pendingAction: (() -> Unit)? = null

    suspend fun runOrRequest(title: String, message: String, action: () -> Unit) {
        if (lockManager.isUnlocked()) {
            action()
        } else {
            pendingAction = action
            _request.value = PinRequest(title, message)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val ok = lockManager.verifyPin(pin)
        if (ok) executePending()
        return ok
    }

    suspend fun confirmWithDeviceCredential() {
        lockManager.unlockWithDeviceCredential()
        executePending()
    }

    fun cancel() {
        pendingAction = null
        _request.value = null
    }

    private fun executePending() {
        val action = pendingAction
        pendingAction = null
        _request.value = null
        action?.invoke()
    }
}
