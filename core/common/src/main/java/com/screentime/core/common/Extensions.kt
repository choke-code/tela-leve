package com.screentime.core.common

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.app.KeyguardManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

// Context Extensions
fun Context.isUsageStatsPermissionGranted(): Boolean {
    val appOps = getSystemService(AppOpsManager::class.java)
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}

fun Context.openUsageAccessSettings() {
    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}

/**
 * O monitoramento roda como servico de acessibilidade (e nao como foreground
 * service), assim o app nao aparece em "Aplicativos ativos" do One UI e nao
 * precisa de notificacao permanente. O sistema liga/desliga o servico pelo
 * painel de Acessibilidade; aqui so verificamos se ele esta habilitado.
 */
private const val MONITOR_SERVICE_CLASS =
    "com.screentime.feature.blocking.service.AppMonitorService"

fun Context.isMonitorAccessibilityEnabled(): Boolean {
    val accessibilityOn = runCatching {
        Settings.Secure.getInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
    }.getOrDefault(false)
    if (!accessibilityOn) return false
    val enabled = Settings.Secure.getString(
        contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val full = "$packageName/$MONITOR_SERVICE_CLASS"
    val short = "$packageName/.feature.blocking.service.AppMonitorService"
    return enabled.split(':').any {
        it.equals(full, ignoreCase = true) || it.equals(short, ignoreCase = true)
    }
}

fun Context.openAccessibilitySettings() {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
        .onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
}

fun Context.canDrawOverlays(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        return Settings.canDrawOverlays(this)
    }
    return true // Pre-M não precisa de permissão
}

fun Context.openOverlaySettings() {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}

fun Context.isBatteryOptimizationIgnored(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val pm = getSystemService(android.os.PowerManager::class.java)
        return pm.isIgnoringBatteryOptimizations(packageName)
    }
    return true
}

fun Context.openBatteryOptimizationSettings() {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}

/**
 * Pede ao sistema, num unico dialogo, para remover o app da otimizacao de
 * bateria. E o caminho que realmente muda o resultado de
 * [isBatteryOptimizationIgnored] -- diferente da lista "Apps que nunca dormem"
 * da Samsung, que e uma camada extra e nao altera esse estado.
 */
@SuppressLint("BatteryLife")
fun Context.requestIgnoreBatteryOptimizations() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val intent = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:$packageName")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
        .onFailure { openBatteryOptimizationSettings() }
}

fun Context.openSamsungNeverSleepingSettings() {
    val intent = Intent().apply {
        action = Constants.SAMSUNG_NEVER_SLEEPING_ACTION
        setPackage(Constants.SAMSUNG_NEVER_SLEEPING_PACKAGE)
        putExtra("activity_type", Constants.SAMSUNG_NEVER_SLEEPING_TYPE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (intent.resolveActivity(packageManager) != null) {
        startActivity(intent)
    } else {
        openBatteryOptimizationSettings() // fallback
    }
}

/**
 * Modo do DNS privado do sistema: "off", "opportunistic" ou "hostname".
 * Retorna null quando o aparelho nao expoe a configuracao.
 */
fun Context.privateDnsMode(): String? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Settings.Global.getString(contentResolver, "private_dns_mode")
    } else {
        null
    }
}.getOrNull()

/**
 * DNS privado fixo (DoT com hostname). Nesse modo o Android pode resolver
 * nomes por conta propria, por fora da VPN local usada pelo filtro de sites.
 */
fun Context.isPrivateDnsStrict(): Boolean = privateDnsMode() == "hostname"

/**
 * Existe QUALQUER VPN ativa no aparelho (a do Tela Leve ou outra, como o
 * SocksLite). O Android so permite uma por vez, entao usamos isso para nao
 * derrubar a VPN do usuario e para mostrar o estado certo na tela.
 */
fun Context.isAnyVpnActive(): Boolean = runCatching {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
}.getOrDefault(false)

fun Context.openPrivateDnsSettings() {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Acao nao exposta em Settings; o Android usa este literal desde o Pie.
        Intent("android.settings.PRIVATE_DNS_SETTINGS")
    } else {
        Intent(Settings.ACTION_WIRELESS_SETTINGS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
        .onFailure {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
}

/**
 * Abre a tela de VPN do sistema (Android 10+), onde o usuario pode marcar
 * "VPN sempre ativa" para o Tela Leve. Assim o proprio Android religa o
 * filtro no boot e depois de uma queda, sem depender do app abrir.
 */
fun Context.openVpnSettings() {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent(Settings.ACTION_VPN_SETTINGS)
    } else {
        Intent(Settings.ACTION_WIRELESS_SETTINGS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
        .onFailure {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
}

/**
 * Existe bloqueio de tela (PIN, padrao ou senha) configurado no aparelho.
 * Usado como recuperacao quando o usuario esquece o PIN do Tela Leve.
 */
fun Context.isDeviceSecure(): Boolean = runCatching {
    getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}.getOrDefault(false)

/**
 * Intent nativa do Android para confirmar o bloqueio de tela do aparelho
 * (PIN, padrao ou senha). Retorna null se nao houver bloqueio configurado.
 */
fun Context.createDeviceCredentialIntent(title: String, description: String): Intent? =
    runCatching {
        getSystemService(KeyguardManager::class.java)
            ?.createConfirmDeviceCredentialIntent(title, description)
    }.getOrNull()

fun Context.getAppLabel(packageName: String): String {
    return try {
        packageManager.getApplicationLabel(
            packageManager.getApplicationInfo(packageName, 0)
        ).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        packageName
    }
}

fun Context.getAppIcon(packageName: String): android.graphics.drawable.Drawable? {
    return try {
        packageManager.getApplicationIcon(packageName)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}

fun Context.isSystemApp(packageName: String): Boolean {
    return try {
        val info = packageManager.getApplicationInfo(packageName, 0)
        (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}

// Time formatting
fun Long.formatDuration(): String {
    if (this <= 0) return "0 min"
    val hours = TimeUnit.MILLISECONDS.toHours(this)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(this) % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}min"
        hours > 0 -> "${hours}h"
        else -> "${minutes}min"
    }
}

fun Long.formatDurationShort(): String {
    if (this <= 0) return "0m"
    val hours = TimeUnit.MILLISECONDS.toHours(this)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(this) % 60
    return when {
        hours > 0 -> "${hours}h${if (minutes > 0) " ${minutes}m" else ""}"
        else -> "${minutes}m"
    }
}

fun Long.formatTimeOfDay(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(this)
}

/** Formata minutos desde a meia-noite como "HH:mm". */
fun formatTimeOfDayMinutes(minutes: Int): String {
    val normalized = ((minutes % 1440) + 1440) % 1440
    return String.format(Locale.getDefault(), "%02d:%02d", normalized / 60, normalized % 60)
}

fun Long.formatDate(): String {
    return SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(this)
}

fun Long.formatDateTime(): String {
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(this)
}

// Calendar helpers
fun Calendar.startOfDay(): Calendar {
    return apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
}

fun Calendar.endOfDay(): Calendar {
    return apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
}

fun getTodayStartMillis(): Long {
    return Calendar.getInstance().apply { startOfDay() }.timeInMillis
}

fun getTodayEndMillis(): Long {
    return Calendar.getInstance().apply { endOfDay() }.timeInMillis
}

fun getWeekStartMillis(): Long {
    return Calendar.getInstance().apply {
        setFirstDayOfWeek(Calendar.SUNDAY)
        set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
        startOfDay()
    }.timeInMillis
}

fun getMonthStartMillis(): Long {
    return Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        startOfDay()
    }.timeInMillis
}

fun getCurrentDayOfWeek(): Int {
    val cal = Calendar.getInstance()
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> Constants.DAY_SUNDAY
        Calendar.MONDAY -> Constants.DAY_MONDAY
        Calendar.TUESDAY -> Constants.DAY_TUESDAY
        Calendar.WEDNESDAY -> Constants.DAY_WEDNESDAY
        Calendar.THURSDAY -> Constants.DAY_THURSDAY
        Calendar.FRIDAY -> Constants.DAY_FRIDAY
        Calendar.SATURDAY -> Constants.DAY_SATURDAY
        else -> Constants.DAY_MONDAY
    }
}

// Coroutine helpers
fun CoroutineScope.launchIO(block: suspend CoroutineScope.() -> Unit) {
    launch(Dispatchers.IO) { block() }
}

fun CoroutineScope.launchMain(block: suspend CoroutineScope.() -> Unit) {
    launch(Dispatchers.Main) { block() }
}

// String helpers
fun String.toIntOrDefault(default: Int): Int {
    return try { toInt() } catch (e: NumberFormatException) { default }
}

fun String.toLongOrDefault(default: Long): Long {
    return try { toLong() } catch (e: NumberFormatException) { default }
}