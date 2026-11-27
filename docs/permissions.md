# Permissões Necessárias

Este documento detalha cada permissão que o app solicita, por que é necessária, como o usuário a concede e como o app verifica seu status.

---

## 1. Acesso aos Dados de Uso (`PACKAGE_USAGE_STATS`)

### O que é
Permissão **especial** (não-runtime) que permite ler estatísticas de uso de apps via `UsageStatsManager`.

### Por que precisamos
- Monitorar tempo em foreground de cada app
- Obter eventos de uso (`queryEvents`) para precisão
- Listar apps instalados com dados de uso

### Como o usuário concede
**Não há dialog de permissão.** O app deve guiar o usuário para:
```
Configurar → Apps → Acesso especial → Acesso aos dados de uso → Screen Time Control → Permitir
```

### Verificação no código
```kotlin
// Em Context (Extensions.kt)
fun Context.isUsageStatsPermissionGranted(): Boolean {
    val appOps = getSystemService(AppOpsManager::class.java)
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}

// Abrir tela de configuração
fun Context.openUsageAccessSettings() {
    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
```

### Status no Android 14+
- Continua funcionando normalmente
- Não afeta foreground services

---

## 2. Exibir sobre Outros Apps (`SYSTEM_ALERT_WINDOW`)

### O que é
Permissão para desenhar janelas sobrepostas a outros apps (overlay).

### Por que precisamos
- Mostrar `LockOverlayActivity` quando app atinge limite
- Tela de bloqueio translúcida com botão "OK"

### Como o usuário concede
**Android 6.0+:** Dialog do sistema ao chamar `Settings.ACTION_MANAGE_OVERLAY_PERMISSION`
```
Configurar → Apps → Acesso especial → Exibir sobre outros apps → Screen Time Control → Permitir
```

### Verificação no código
```kotlin
fun Context.canDrawOverlays(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        return Settings.canDrawOverlays(this)
    }
    return true // Pre-M não precisa
}

fun Context.openOverlaySettings() {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}
```

### No Manifest
```xml
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
```

### LockOverlayActivity
```xml
<activity
    android:name=".feature.blocking.ui.LockOverlayActivity"
    android:theme="@android:style/Theme.Translucent.NoTitleBar.Fullscreen"
    android:excludeFromRecents="true"
    android:launchMode="singleInstance"
    android:exported="false" />
```

---

## 3. Otimização de Bateria (Ignorar)

### O que é
Não é uma permissão declarada no manifest, mas uma configuração do sistema que permite apps rodarem em background sem restrições.

### Por que precisamos
- `AppMonitorService` (Foreground Service) deve rodar continuamente
- `DnsVpnService` deve persistir
- `BootReceiver` deve iniciar serviços no boot
- Samsung One UI mata apps agressivamente (Sleeping/Deep Sleeping)

### Como o usuário concede
**Android 6.0+ (padrão):**
```
Configurar → Apps → Screen Time Control → Bateria → Não otimizado
```

**Samsung One UI (adicional):**
```
Configurar → Bateria e cuidado do dispositivo → Bateria → Limites de uso em segundo plano → Apps que nunca dormem → Adicionar Screen Time Control
```

### Verificação no código
```kotlin
fun Context.isBatteryOptimizationIgnored(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val pm = getSystemService(ActivityManager::class.java)
        return pm.isIgnoringBatteryOptimizations(packageName)
    }
    return true
}

fun Context.openBatteryOptimizationSettings() {
    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// Samsung específico
fun Context.openSamsungNeverSleepingSettings() {
    val intent = Intent().apply {
        action = "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"
        setPackage("com.samsung.android.lool")
        putExtra("activity_type", 2) // Never sleeping apps
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (intent.resolveActivity(packageManager) != null) {
        startActivity(intent)
    } else {
        openBatteryOptimizationSettings()
    }
}
```

### Foreground Service Type (Android 14+)
O `AppMonitorService` usa `specialUse`:
```xml
<service
    android:name=".feature.blocking.service.AppMonitorService"
    android:foregroundServiceType="specialUse"
    android:permission="android.permission.BIND_FOREGROUND_SERVICE">
    <property
        android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
        android:value="User-configured app blocking for digital wellbeing: monitors which app is in the foreground via UsageStats so apps the user chose to block can be locked when their time limit runs out." />
</service>
```

**Justificativa no Play Console:** "Digital wellbeing app blocking — monitors foreground app via UsageStats to enforce user-configured time limits."

---

## 4. VPN Local (`BIND_VPN_SERVICE`)

### O que é
Permissão para criar uma interface de rede virtual via `VpnService`.

### Por que precisamos
- Bloqueio de sites via filtro DNS
- Roteia apenas consultas DNS (não tráfego HTTPS)
- Funciona sem root, sem servidor externo

### Como o usuário concede
Dialog do sistema ao chamar `VpnService.prepare(context)`:
> "Screen Time Control deseja configurar uma conexão VPN. Isso permite que ele monitore o tráfego de rede."

### Verificação no código
```kotlin
// Em DnsVpnService ou antes de iniciar
val intent = VpnService.prepare(context)
if (intent != null) {
    // Precisa de permissão - startActivityForResult
    startActivityForResult(intent, VPN_REQUEST_CODE)
} else {
    // Já tem permissão - iniciar serviço
    ContextCompat.startForegroundService(context, Intent(context, DnsVpnService::class.java))
}
```

### No Manifest
```xml
<uses-permission android:name="android.permission.BIND_VPN_SERVICE" />
<uses-permission android:name="android.permission.INTERNET" /> <!-- para DNS upstream -->

<service
    android:name=".feature.sites.service.DnsVpnService"
    android:exported="true"
    android:permission="android.permission.BIND_VPN_SERVICE">
    <intent-filter>
        <action android:name="android.net.VpnService" />
    </intent-filter>
</service>
```

### Limitação Crítica
**Apenas 1 VPN ativa por perfil de usuário.** Se o usuário tiver outro VPN (ProtonVPN, etc.), nosso serviço será revogado (`onRevoke()` chamado).

---

## 5. Notificações (`POST_NOTIFICATIONS`)

### O que é
Permissão runtime (Android 13+) para mostrar notificações.

### Por que precisamos
- Alerta quando app atinge limite
- Alerta quando site é bloqueado
- Notificação do Foreground Service (obrigatória)

### Como o usuário concede
Dialog do sistema na primeira execução (Android 13+).

### Verificação no código
```kotlin
// NotificationManagerCompat.from(context).areNotificationsEnabled()
// ou simplesmente tentar postar - falha silenciosamente se negado
```

### Canais de Notificação
```kotlin
// Criados no Application.onCreate() ou no primeiro uso
const val CHANNEL_APP_LIMITS = "app_limits"
const val CHANNEL_SITE_BLOCKS = "site_blocks"
const val CHANNEL_SYSTEM = "system" // para FGS
```

---

## 6. Inicialização no Boot (`RECEIVE_BOOT_COMPLETED`)

### O que é
Permissão normal (não perigosa) para receber broadcast de boot completo.

### Por que precisamos
- Reiniciar `AppMonitorService` após reboot
- Reiniciar `DnsVpnService` se estava ativo
- Reagendar alarmes de reset diário

### No Manifest
```xml
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />

<receiver
    android:name=".core.common.receiver.BootReceiver"
    android:exported="true"
    android:enabled="true">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED" />
        <action android:name="android.intent.action.LOCKED_BOOT_COMPLETED" />
        <action android:name="android.intent.action.QUICKBOOT_POWERON" />
    </intent-filter>
</receiver>
```

### Código do Receiver
```kotlin
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.LOCKED_BOOT_COMPLETED" ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            
            // Inicia monitor de apps
            ContextCompat.startForegroundService(context, 
                Intent(context, AppMonitorService::class.java))
            
            // Inicia VPN se habilitado
            val prefs = context.getSharedPreferences("screen_time_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("vpn_enabled", false)) {
                VpnService.prepare(context) // pode pedir permissão
                ContextCompat.startForegroundService(context,
                    Intent(context, DnsVpnService::class.java))
            }
            
            // Reagenda alarmes diários
            DailyResetScheduler.reschedule(context)
        }
    }
}
```

---

## 7. Vibração (`VIBRATE`)

### O que é
Permissão normal para vibrar o dispositivo.

### Por que precisamos
- Feedback tátil em notificações de limite/bloqueio
- Opcional, melhora UX

### No Manifest
```xml
<uses-permission android:name="android.permission.VIBRATE" />
```

---

## Resumo: Ordem de Solicitação Recomendada (Onboarding)

| Etapa | Permissão | Tela |
|-------|-----------|------|
| 1 | Usage Stats | "Para monitorar apps, preciso de acesso aos dados de uso" → `ACTION_USAGE_ACCESS_SETTINGS` |
| 2 | Overlay | "Para bloquear apps, preciso exibir sobre outros apps" → `ACTION_MANAGE_OVERLAY_PERMISSION` |
| 3 | Bateria | "Para funcionar em segundo plano, desative otimização" → `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` + Samsung Never Sleeping |
| 4 | Notificações | Dialog nativo Android 13+ (automático) |
| 5 | VPN | Só quando usuário ativar "Bloqueio de Sites" → `VpnService.prepare()` |

---

## Verificação Contínua

O app deve verificar permissões em:
- `MainActivity.onResume()` / `onStart()`
- `AppMonitorService.onCreate()` / `onStartCommand()`
- `DnsVpnService.onCreate()` 
- Tela de Configurações (status em tempo real)

Se permissão revogada → mostrar banner/aviso + botão para reabrir configurações.