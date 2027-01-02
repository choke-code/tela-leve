package com.screentime.feature.sites.service

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.screentime.core.common.Constants

/**
 * Esconde o icone de chave da VPN na barra de status adicionando o token
 * "vpn" em Settings.Secure "icon_blacklist".
 *
 * Requer WRITE_SECURE_SETTINGS (concedida via adb/pm grant). Sem a permissao,
 * apenas ignora e registra aviso, sem afetar o funcionamento da VPN.
 */
object VpnIndicatorHider {

    private const val TAG = "VpnIndicatorHider"
    private const val SECURE_KEY_ICON_BLACKLIST = "icon_blacklist"
    private const val VPN_TOKEN = "vpn"
    private const val PREF_VPN_ICON_BLACKLISTED_BY_APP = "vpn_icon_blacklisted_by_app"

    /**
     * Adiciona "vpn" a lista de icones ocultos preservando os tokens existentes.
     * Retorna true se o token ja estava presente ou foi adicionado com sucesso.
     * So marca a flag interna quando o app efetivamente adicionou o token.
     */
    @Synchronized
    fun hide(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        return try {
            val resolver = appContext.contentResolver
            val current = Settings.Secure.getString(resolver, SECURE_KEY_ICON_BLACKLIST).orEmpty()
            val tokens = parseTokens(current)
            if (VPN_TOKEN in tokens) {
                // Ja estava na lista (ex.: definido manualmente ou por outro app):
                // nao marca a flag para nao remover algo que nao adicionamos.
                Log.d(TAG, "Icone de VPN ja oculto; nada a fazer")
                return true
            }

            val updated = if (current.isBlank()) {
                VPN_TOKEN
            } else {
                current.trim().trim(',').let { base ->
                    if (base.isEmpty()) VPN_TOKEN else "$base,$VPN_TOKEN"
                }
            }
            val written = Settings.Secure.putString(
                resolver,
                SECURE_KEY_ICON_BLACKLIST,
                updated
            )
            if (!written) {
                Log.w(TAG, "Sistema recusou gravar icon_blacklist")
                return false
            }
            prefs(appContext).edit()
                .putBoolean(PREF_VPN_ICON_BLACKLISTED_BY_APP, true)
                .apply()
            Log.i(TAG, "Icone de VPN ocultado")
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem WRITE_SECURE_SETTINGS para ocultar o icone de VPN", e)
            false
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao ocultar o icone de VPN", e)
            false
        }
    }

    /**
     * Remove apenas o token "vpn" da lista, se e somente se foi este app que
     * o adicionou. Caso contrario, nao altera nada.
     */
    @Synchronized
    fun restore(context: Context) {
        val appContext = context.applicationContext ?: context
        try {
            val prefs = prefs(appContext)
            if (!prefs.getBoolean(PREF_VPN_ICON_BLACKLISTED_BY_APP, false)) return

            val resolver = appContext.contentResolver
            val current = Settings.Secure.getString(resolver, SECURE_KEY_ICON_BLACKLIST).orEmpty()
            val tokens = parseTokens(current)
            if (VPN_TOKEN in tokens) {
                val updated = tokens.filterNot { it == VPN_TOKEN }.joinToString(",")
                val written = Settings.Secure.putString(
                    resolver,
                    SECURE_KEY_ICON_BLACKLIST,
                    updated
                )
                if (!written) {
                    Log.w(TAG, "Sistema recusou restaurar icon_blacklist")
                    return
                }
            }
            prefs.edit()
                .putBoolean(PREF_VPN_ICON_BLACKLISTED_BY_APP, false)
                .apply()
            Log.i(TAG, "Icone de VPN restaurado")
        } catch (e: SecurityException) {
            Log.w(TAG, "Sem WRITE_SECURE_SETTINGS para restaurar o icone de VPN", e)
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao restaurar o icone de VPN", e)
        }
    }

    private fun parseTokens(value: String): List<String> =
        value.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun prefs(context: Context) =
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
}
