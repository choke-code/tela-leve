# Limitações Conhecidas e Mitigações

Este documento lista as limitações técnicas do Android e do hardware (especialmente Samsung) que afetam o funcionamento do app, junto com as mitigações implementadas.

---

## 1. Apenas 1 VPN Ativa por Perfil

### Problema
Android permite apenas **um** `VpnService` ativo por vez por perfil de usuário. Se o usuário tiver outro app de VPN (ProtonVPN, Mullvad, etc.), nosso bloqueio de sites será desativado quando o outro VPN conectar, e vice-versa.

### Impacto
- Bloqueio de sites para de funcionar se outro VPN estiver ativo
- Usuário precisa escolher: nosso app OU outro VPN

### Mitigação Implementada
```kotlin
// Em DnsVpnService.onRevoke()
override fun onRevoke() {
    super.onRevoke()
    // Notifica repository para atualizar status
    repository.setVpnActive(false)
    // Envia broadcast para UI avisar
    sendBroadcast(Intent(Constants.ACTION_VPN_STATUS_CHANGED)
        .putExtra("active", false)
        .putExtra("reason", "revoked_by_other_vpn"))
}

// Na UI: aviso quando VPN não pode iniciar
if (VpnService.prepare(context) != null) {
    // Mostra dialog: "Outro VPN está ativo. Pausar bloqueio de sites?"
}
```

### Documentação para Usuário
- Tela de Sites mostra status: "VPN Ativa" / "VPN Inativa (outro VPN ativo)"
- Botão "Pausar bloqueio de sites" libera o slot VPN
- FAQ no app explica a limitação

---

## 2. Lag do UsageEvents (~15 segundos)

### Problema
`UsageStatsManager.queryEvents()` retorna eventos com atraso de ~15 segundos (documentado no Android). O app não sabe *instantaneamente* quando um app vai para foreground.

### Impacto
- Bloqueio não ocorre no segundo exato do limite
- Janela de ~15s onde app pode ser usado após limite

### Mitigação Implementada
```kotlin
// Polling frequente (900ms)
private val POLL_INTERVAL_MS = 900L
private val REQUERY_OVERLAP_MS = 15_000L // Re-consulta últimos 15s

// Timer armado para tempo restante EXATO
private fun scheduleBlockTimer(packageName: String, remainingMillis: Long) {
    blockTimers[packageName]?.cancel()
    blockTimers[packageName] = CoroutineScope(Dispatchers.IO).launch {
        delay(remainingMillis)
        // Re-verifica ao disparar (pode ter mudado)
        if (isStillOverLimit(packageName)) {
            showLockOverlay(packageName)
        }
    }
}
```

### Estratégia Híbrida
1. **Polling curto (900ms)** - Detecta troca de app rapidamente
2. **Timer de tempo restante** - Bloqueia no momento calculado exato
3. **Re-verificação no timer** - Confirma se ainda está over limit antes de bloquear

---

## 3. Samsung One UI - Sleeping/Deep Sleeping Apps

### Problema
Samsung One UI coloca apps não usados em "Sleeping" (3 dias) ou "Deep Sleeping" (16 dias):
- **Sleeping**: Jobs, Alarms, Foreground Services restritos
- **Deep Sleeping**: App só roda quando aberto manualmente; nenhum background

Isso mata nosso `AppMonitorService` e `DnsVpnService`.

### Mitigação Implementada

#### 1. Foreground Service `specialUse` (Android 14+)
```xml
<service
    android:name=".feature.blocking.service.AppMonitorService"
    android:foregroundServiceType="specialUse"
    android:permission="android.permission.BIND_FOREGROUND_SERVICE">
    <property
        android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
        android:value="User-configured app blocking for digital wellbeing..." />
</service>
```
Apps com FGS `specialUse` **não** entram em sleeping no Android 14+ (One UI 6+).

#### 2. Guia "Never Sleeping Apps" no Onboarding
```kotlin
// Tela de permissões mostra status + botão direto
fun Context.openSamsungNeverSleepingSettings() {
    val intent = Intent().apply {
        action = "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"
        setPackage("com.samsung.android.lool")
        putExtra("activity_type", 2)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (intent.resolveActivity(packageManager) != null) {
        startActivity(intent)
    } else {
        openBatteryOptimizationSettings()
    }
}
```

#### 3. BootReceiver + Locked Boot
```xml
<receiver android:name=".core.common.receiver.BootReceiver" android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED" />
        <action android:name="android.intent.action.LOCKED_BOOT_COMPLETED" />
        <action android:name="android.intent.action.QUICKBOOT_POWERON" />
    </intent-filter>
</receiver>
```
Reinicia serviços após reboot (inclusive antes do unlock - `LOCKED_BOOT_COMPLETED`).

#### 4. Notification do FGS (Obrigatório)
```kotlin
// AppMonitorService cria notificação persistente
val notification = NotificationCompat.Builder(this, CHANNEL_SYSTEM)
    .setContentTitle("Screen Time Control")
    .setContentText("Monitorando uso de apps...")
    .setSmallIcon(R.drawable.ic_notification)
    .setOngoing(true)
    .build()
startForeground(NOTIFICATION_ID, notification)
```

---

## 4. DNS over HTTPS (DoH) Bypass

### Problema
Navegadores modernos (Chrome, Firefox, Edge, Brave) podem usar **Secure DNS / DNS over HTTPS (DoH)**. Isso ignora o DNS do sistema e nosso túnel VPN DNS-only.

### Apps Afetados Conhecidos
| App | Configuração DoH Padrão |
|-----|------------------------|
| Chrome | "Com DNS seguro" (pode ser desativado) |
| Firefox | "DNS sobre HTTPS" (pode ser desativado) |
| Edge | "Usar DNS seguro" (pode ser desativado) |
| Brave | Shields + DNS seguro |
| Samsung Internet | Pode usar DoH |

### Mitigação Implementada

#### 1. Detecção de Apps com DoH
```kotlin
// Lista de pacotes conhecidos com DoH
val KNOWN_DOH_APPS = setOf(
    "com.android.chrome",
    "com.chrome.beta",
    "com.chrome.dev",
    "org.mozilla.firefox",
    "org.mozilla.fenix",
    "com.microsoft.emmx",
    "com.brave.browser"
)

// Em DnsVpnService: se UID pertence a app DoH conhecido
if (KNOWN_DOH_APPS.contains(packageName)) {
    // Opção A: Bloquear TODO DNS do app (corta internet total)
    // Opção B: Avisar usuário para desativar DoH
    // Opção C: Permitir (não bloquear) - padrão atual
}
```

#### 2. UI de Aviso
```kotlin
// Na tela de Sites → Configurações VPN
if (hasKnownDohAppsEnabled()) {
    showWarning("Alguns navegadores (Chrome, Firefox, Edge) usam DNS seguro (DoH) que ignora nosso bloqueio. " +
        "Desative 'DNS seguro' nas configurações do navegador para bloqueio completo.")
}
```

#### 3. Fallback: Bloqueio por UID
```kotlin
// Se usuário quer bloquear Chrome totalmente
fun blockAppCompletely(packageName: String) {
    // Adiciona à lista de UIDs bloqueados no VpnService
    // Todo DNS desse app retorna 0.0.0.0
    blockedUids.add(uid)
}
```

---

## 5. Apps com IP Hardcoded

### Problema
Alguns apps (raros) usam IPs fixos em vez de DNS. Nosso filtro DNS não afeta.

### Mitigação
- Bloqueio por UID (corta todo tráfego DNS do app)
- Documentado como limitação rara

---

## 6. Work Profile / Island / Shelter

### Problema
Apps em perfil de trabalho (Work Profile) ou apps clonados (Island, Shelter, Parallel Space) têm UIDs separados. Nossa VPN roda apenas no perfil principal.

### Mitigação
- Documentação: "Bloqueio de sites funciona apenas no perfil principal"
- Usuário deve instalar app no perfil de trabalho se quiser bloqueio lá
- `VpnService` não cruza perfis por design do Android

---

## 7. Android 14+ Foreground Service Restrictions

### Problema
Android 14 exige `foregroundServiceType` declarado. Tipos válidos: `camera`, `location`, `microphone`, `dataSync`, `mediaPlayback`, `mediaProjection`, `phoneCalls`, `specialUse`.

### Nossa Solução
- `AppMonitorService`: `specialUse` com justificativa no manifest + Play Console
- `DnsVpnService`: É `VpnService`, não FGS (não precisa de tipo)

### Play Console Declaration
Na seção "Foreground services" do Play Console:
```
Service name: com.screentime.app.feature.blocking.service.AppMonitorService
Type: specialUse
Description: User-configured app blocking for digital wellbeing: monitors which app is in the foreground via UsageStats so apps the user chose to block can be locked when their time limit runs out.
```

---

## 8. Precisão do UsageStats (Buckets Diários)

### Problema
`queryUsageStats(INTERVAL_DAILY, ...)` usa buckets que começam às 00:00 UTC ou horário do fabricante, não meia-noite local do usuário.

### Mitigação: Replay de Events
```kotlin
// Em vez de confiar nos buckets, fazemos replay dos events brutos
fun calculateTodayUsage(packageName: String): Long {
    val todayStart = getTodayStartMillis() // 00:00 local
    val now = System.currentTimeMillis()
    
    val events = usageStatsManager.queryEvents(todayStart, now)
    var currentForeground: String? = null
    var lastForegroundTime = todayStart
    var total = 0L
    
    val event = UsageEvents.Event()
    while (events.hasNextEvent()) {
        events.getNextEvent(event)
        if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
            // App anterior saiu do foreground
            if (currentForeground != null) {
                total += event.timeStamp - lastForegroundTime
            }
            currentForeground = event.packageName
            lastForegroundTime = event.timeStamp
        } else if (event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND
            && event.packageName == currentForeground) {
            total += event.timeStamp - lastForegroundTime
            currentForeground = null
        }
    }
    
    // Adiciona sessão atual se app ainda em foreground
    if (currentForeground == packageName) {
        total += now - lastForegroundTime
    }
    
    return total
}
```
Baseado na técnica do app **ReClaim** (dev.to/tryreclaim).

---

## 9. Permissão Overlay em Android 12+ (API 31+)

### Problema
Android 12+ restringe `SYSTEM_ALERT_WINDOW` para apps que não são "system alert window" legítimos. Alguns OEMs bloqueiam.

### Mitigação
- Usamos `Activity` translúcida (`LockOverlayActivity`) em vez de `WindowManager` direto
- `launchMode="singleInstance"` + `excludeFromRecents`
- Funciona consistentemente em Android 8+

---

## 10. Consumo de Bateria

### Problema
- Polling 900ms + FGS persistente + VPN = uso de bateria
- Samsung pode flaggar como "alto consumo"

### Mitigação
```kotlin
// Otimizações no AppMonitorService
private val POLL_INTERVAL_MS = 900L // Não menor que 500ms
private val REQUERY_OVERLAP_MS = 15_000L // Não re-ler tudo

// VPN DNS-only: só roteia UDP 53 + TCP 443 (DoH)
// Tráfego normal (vídeo, download) passa direto - ZERO overhead

// WorkManager para reset diário (não AlarmManager exato)
// Batch de writes no Room (upsert em lote)
```

### Medição Esperada
- **AppMonitorService**: ~1-2% bateria/dia (similar a Digital Wellbeing nativo)
- **DnsVpnService**: ~0.5-1% bateria/dia (só DNS)
- **Total**: <3% bateria/dia em uso normal

---

## 11. Resumo: O que FUNCIONA vs NÃO FUNCIONA

| Funcionalidade | Funciona? | Condições |
|----------------|-----------|-----------|
| Monitorar tempo de apps | ✅ Sim | Usage Access concedido |
| Limites diários por app | ✅ Sim | Monitoramento ativo |
| Programação semanal | ✅ Sim | Limites configurados |
| Bloqueio de apps (overlay) | ✅ Sim | Overlay permission + FGS rodando |
| Bloqueio de sites (DNS) | ✅ Sim | VPN permission + nenhum outro VPN ativo |
| Sites com wildcard (*.domain.com) | ✅ Sim | DomainTrie implementado |
| Agendamento semanal por site | ✅ Sim | Schedules configurados |
| Log de tentativas de acesso | ✅ Sim | VPN ativa |
| Estatísticas/gráficos | ✅ Sim | Dados no Room |
| Export/Import configurações | ✅ Sim | JSON via FileProvider |
| Tema Claro/Escuro/Sistema | ✅ Sim | Material3 Dynamic Color |
| Auto-start no boot | ✅ Sim | BootReceiver + FGS specialUse |
| Samsung Never Sleeping | ✅ Guiado | Deep link para configurações |

| Limitação | Status |
|-----------|--------|
| Bloqueio instantâneo (0 lag) | ❌ ~15s lag inerente ao Android |
| Bloqueio com outro VPN ativo | ❌ Limitação do Android (1 VPN) |
| Bloqueio DoH (Chrome Secure DNS) | ⚠️ Parcial - precisa desativar DoH |
| Bloqueio em Work Profile | ❌ Perfil separado |
| Apps com IP fixo | ❌ Raro, não filtrável por DNS |

---

## 12. Testes de Compatibilidade (Checklist)

- [ ] Samsung Galaxy A17 (Android 15, One UI 7/8.5) - **ALVO PRIMÁRIO**
- [ ] Pixel 8/9 (Android 14/15, stock)
- [ ] Xiaomi (MIUI/HyperOS) - background restrictions
- [ ] OnePlus (OxygenOS) - battery optimization
- [ ] Motorola (stock-ish)
- [ ] Android 8.0 (API 26) - minSdk
- [ ] Android 14 (API 34) - FGS types
- [ ] Android 15 (API 35) - targetSdk
- [ ] Tablet / Foldable - layout adaptativo (Material3 Adaptive)