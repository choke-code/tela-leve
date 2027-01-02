package com.screentime.core.common

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Ajusta automaticamente o DNS privado do sistema para "Automatico"
 * (opportunistic) enquanto a VPN local do filtro de sites estiver ativa,
 * restaurando o modo original (normalmente hostname/DoT fixo) ao desligar.
 *
 * Requer WRITE_SECURE_SETTINGS (concedida via adb/pm grant) e Android 9+.
 * Sem a permissao, nada e alterado e o app segue com o aviso manual atual.
 */
object PrivateDnsSwitcher {

    private const val TAG = "PrivateDnsSwitcher"

    private const val GLOBAL_PRIVATE_DNS_MODE = "private_dns_mode"
    private const val GLOBAL_PRIVATE_DNS_SPECIFIER = "private_dns_specifier"
    private const val MODE_HOSTNAME = "hostname"
    private const val MODE_OPPORTUNISTIC = "opportunistic"

    private const val PREF_PRIVATE_DNS_ORIGINAL_MODE = "private_dns_original_mode"
    private const val PREF_PRIVATE_DNS_ORIGINAL_SPECIFIER = "private_dns_original_specifier"
    private const val PREF_PRIVATE_DNS_CHANGED_BY_APP = "private_dns_changed_by_app"

    /** O app tem permissao e versao do Android para alterar o DNS privado. */
    fun canChange(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** DNS privado fixo (hostname/DoT), que conflita com a VPN local. */
    fun isStrict(context: Context): Boolean = context.isPrivateDnsStrict()

    /**
     * Troca o DNS privado de hostname para Automatico (opportunistic),
     * guardando o modo/specifier originais para [restoreIfChanged].
     * Retorna true se ja nao era preciso alterar ou se a troca funcionou;
     * false se a permissao falta ou a gravacao falhou.
     */
    @Synchronized
    fun switchToAutomatic(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        if (!canChange(appContext)) {
            Log.w(TAG, "WRITE_SECURE_SETTINGS nao concedida; DNS privado mantido")
            return false
        }
        return try {
            val resolver = appContext.contentResolver
            val currentMode = Settings.Global.getString(resolver, GLOBAL_PRIVATE_DNS_MODE)
            if (currentMode != MODE_HOSTNAME) {
                // Desligado ou ja Automatico: nada a fazer.
                return true
            }

            val prefs = prefs(appContext)
            val alreadyChanged = prefs.getBoolean(PREF_PRIVATE_DNS_CHANGED_BY_APP, false)
            val originalMode = if (alreadyChanged) null else currentMode
            val originalSpecifier = if (alreadyChanged) {
                null
            } else {
                Settings.Global.getString(resolver, GLOBAL_PRIVATE_DNS_SPECIFIER).orEmpty()
            }

            val written = Settings.Global.putString(
                resolver,
                GLOBAL_PRIVATE_DNS_MODE,
                MODE_OPPORTUNISTIC
            )
            if (!written) {
                Log.w(TAG, "Sistema recusou alterar private_dns_mode para opportunistic")
                return false
            }

            if (!alreadyChanged) {
                prefs.edit()
                    .putString(PREF_PRIVATE_DNS_ORIGINAL_MODE, originalMode ?: MODE_HOSTNAME)
                    .putString(PREF_PRIVATE_DNS_ORIGINAL_SPECIFIER, originalSpecifier.orEmpty())
                    .putBoolean(PREF_PRIVATE_DNS_CHANGED_BY_APP, true)
                    .apply()
            }
            Log.i(TAG, "DNS privado alterado para Automatico")
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem permissao para alterar o DNS privado", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao alterar o DNS privado para Automatico", e)
            false
        }
    }

    /**
     * Restaura o DNS privado original se foi este app que o mudou.
     * Se o usuario mudou manualmente para outro modo, nao sobrescreve.
     * Em caso de falha de gravacao, mantem a flag para tentar na proxima parada.
     */
    @Synchronized
    fun restoreIfChanged(context: Context) {
        val appContext = context.applicationContext ?: context
        try {
            val prefs = prefs(appContext)
            if (!prefs.getBoolean(PREF_PRIVATE_DNS_CHANGED_BY_APP, false)) return

            val resolver = appContext.contentResolver
            val currentMode = Settings.Global.getString(resolver, GLOBAL_PRIVATE_DNS_MODE)
            if (currentMode != MODE_OPPORTUNISTIC) {
                // O usuario mudou manualmente (ex.: off/hostname): respeita e limpa o estado.
                clearSavedState(prefs)
                Log.i(TAG, "DNS privado mudou manualmente (${currentMode}); nada a restaurar")
                return
            }

            val originalMode = prefs.getString(PREF_PRIVATE_DNS_ORIGINAL_MODE, null)
            val originalSpecifier = prefs
                .getString(PREF_PRIVATE_DNS_ORIGINAL_SPECIFIER, null)
                .orEmpty()
            if (originalMode.isNullOrBlank()) {
                clearSavedState(prefs)
                Log.w(TAG, "Modo original do DNS privado ausente; limpando estado")
                return
            }

            // Restaura o specifier antes do modo hostname, para o sistema ja
            // encontrar o hostname original configurado.
            if (originalSpecifier.isNotBlank()) {
                val specifierWritten = Settings.Global.putString(
                    resolver,
                    GLOBAL_PRIVATE_DNS_SPECIFIER,
                    originalSpecifier
                )
                if (!specifierWritten) {
                    Log.w(TAG, "Sistema recusou restaurar private_dns_specifier; tentando depois")
                    return
                }
            }

            val written = Settings.Global.putString(
                resolver,
                GLOBAL_PRIVATE_DNS_MODE,
                originalMode
            )
            if (!written) {
                Log.w(TAG, "Sistema recusou restaurar private_dns_mode; tentando depois")
                return
            }

            clearSavedState(prefs)
            Log.i(TAG, "DNS privado restaurado para $originalMode")
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem permissao para restaurar o DNS privado", e)
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao restaurar o DNS privado", e)
        }
    }

    private fun clearSavedState(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_PRIVATE_DNS_ORIGINAL_MODE)
            .remove(PREF_PRIVATE_DNS_ORIGINAL_SPECIFIER)
            .putBoolean(PREF_PRIVATE_DNS_CHANGED_BY_APP, false)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
}
