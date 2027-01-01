package com.screentime.feature.settings.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BedtimeOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.Constants
import com.screentime.core.common.SelfBatteryUsage
import com.screentime.core.common.SleepRoutineSchedule
import com.screentime.core.common.formatTimeOfDayMinutes
import com.screentime.core.ui.component.GroupDivider
import com.screentime.core.ui.component.LeveHeader
import com.screentime.core.ui.component.NoticeCard
import com.screentime.core.ui.component.PinGuardHost
import com.screentime.core.ui.component.PinSetupDialog
import com.screentime.core.ui.component.SettingsGroup
import com.screentime.core.ui.component.SettingsItem
import com.screentime.core.ui.component.StatusPill
import com.screentime.core.ui.component.SwitchItem
import com.screentime.core.ui.component.TimeOfDayPickerDialog
import com.screentime.core.ui.component.TonalIcon
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    navController: androidx.navigation.NavController,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current

    val monitoringEnabled by viewModel.monitoringEnabled.collectAsStateWithLifecycle()
    val dailyResetHour by viewModel.dailyResetHour.collectAsStateWithLifecycle()
    val gracePeriodMinutes by viewModel.gracePeriodMinutes.collectAsStateWithLifecycle()
    val limitNotificationsEnabled by viewModel.limitNotificationsEnabled.collectAsStateWithLifecycle()
    val siteNotificationsEnabled by viewModel.siteNotificationsEnabled.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val usageAccessGranted by viewModel.usageAccessGranted.collectAsStateWithLifecycle()
    val overlayGranted by viewModel.overlayGranted.collectAsStateWithLifecycle()
    val batteryOptimized by viewModel.batteryOptimized.collectAsStateWithLifecycle()
    val notificationsGranted by viewModel.notificationsGranted.collectAsStateWithLifecycle()
    val accessibilityGranted by viewModel.accessibilityGranted.collectAsStateWithLifecycle()
    val exportImportError by viewModel.exportImportError.collectAsStateWithLifecycle()
    val exportImportSuccess by viewModel.exportImportSuccess.collectAsStateWithLifecycle()
    val selfUsage by viewModel.selfUsage.collectAsStateWithLifecycle()
    val pinLockEnabled by viewModel.pinLockEnabled.collectAsStateWithLifecycle()
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()
    val showPinSetup by viewModel.showPinSetup.collectAsStateWithLifecycle()
    val sleepRoutineEnabled by viewModel.sleepRoutineEnabled.collectAsStateWithLifecycle()
    val sleepTimeMinutes by viewModel.sleepTimeMinutes.collectAsStateWithLifecycle()
    val wakeTimeMinutes by viewModel.wakeTimeMinutes.collectAsStateWithLifecycle()
    val wakeBlockMinutes by viewModel.wakeBlockMinutes.collectAsStateWithLifecycle()

    var showExportDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showResetHourDialog by remember { mutableStateOf(false) }
    var showGraceDialog by remember { mutableStateOf(false) }
    var showSleepTimeDialog by remember { mutableStateOf(false) }
    var showWakeTimeDialog by remember { mutableStateOf(false) }
    var showWakeBlockDialog by remember { mutableStateOf(false) }
    var sleepError by remember { mutableStateOf<String?>(null) }

    val colors = MaterialTheme.colorScheme
    val pendingCount = listOf(
        usageAccessGranted,
        overlayGranted,
        !batteryOptimized,
        notificationsGranted,
        accessibilityGranted
    ).count { !it }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val temp = File(context.cacheDir, "screentime_export.json")
            viewModel.exportData(temp)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                temp.inputStream().use { input -> input.copyTo(out) }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val temp = File(context.cacheDir, "screentime_import.json")
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out -> input.copyTo(out) }
            }
            viewModel.importData(temp)
        }
    }

    Scaffold(containerColor = colors.background) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LeveHeader(
                    title = "Ajustes",
                    subtitle = "No seu ritmo, do seu jeito",
                    trailing = {
                        StatusPill(
                            text = if (monitoringEnabled) "Ativo" else "Pausado",
                            color = if (monitoringEnabled) colors.primary else colors.secondary
                        )
                    }
                )
            }

            if (pendingCount > 0) {
                item {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = if (pendingCount == 1) "1 permissao pendente" else "$pendingCount permissoes pendentes",
                        message = "Sem elas o monitoramento pode falhar em segundo plano.",
                        tint = colors.secondary
                    )
                }
            }

            item { SectionLabel("Permissoes") }
            item {
                SettingsGroup {
                    PermissionRow(
                        title = "Acesso as estatisticas de uso",
                        subtitle = "Medir o tempo de tela dos apps",
                        icon = Icons.Filled.Timer,
                        granted = usageAccessGranted,
                        onClick = { viewModel.openUsageAccessSettings() }
                    )
                    GroupDivider()
                    PermissionRow(
                        title = "Exibir sobre outros apps",
                        subtitle = "Mostrar a tela de bloqueio",
                        icon = Icons.Filled.Layers,
                        granted = overlayGranted,
                        onClick = { viewModel.openOverlaySettings() }
                    )
                    GroupDivider()
                    PermissionRow(
                        title = "Servico de acessibilidade",
                        subtitle = "Mantem o monitoramento ativo e bloqueia sites nos navegadores",
                        icon = Icons.Filled.AccessibilityNew,
                        granted = accessibilityGranted,
                        onClick = { viewModel.openAccessibilitySettings() }
                    )
                    GroupDivider()
                    PermissionRow(
                        title = "Bateria sem restricoes",
                        subtitle = "Pedir ao sistema para nao pausar o app",
                        icon = Icons.Filled.BatteryAlert,
                        granted = !batteryOptimized,
                        onClick = { viewModel.requestIgnoreBatteryOptimizations() }
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Samsung: nunca dormir",
                        subtitle = "Opcional, reforca a protecao no One UI",
                        icon = Icons.Filled.BedtimeOff,
                        onClick = { viewModel.openSamsungNeverSleepingSettings() }
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "VPN sempre ativa",
                        subtitle = "O sistema religa o filtro de sites sozinho",
                        icon = Icons.Filled.VpnKey,
                        onClick = { viewModel.openVpnSettings() }
                    )
                    GroupDivider()
                    PermissionRow(
                        title = "Notificacoes",
                        subtitle = "Alertas de limite e bloqueio",
                        icon = Icons.Filled.Notifications,
                        granted = notificationsGranted,
                        onClick = { viewModel.openNotificationSettings() }
                    )
                }
            }

            item { SectionLabel("Monitoramento") }
            item {
                SettingsGroup {
                    SwitchItem(
                        title = "Monitoramento ativo",
                        subtitle = "Acompanhar apps e sites",
                        checked = monitoringEnabled,
                        onCheckedChange = { viewModel.setMonitoringEnabled(it) }
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Reinicio diario",
                        subtitle = "Quando os contadores zeram",
                        value = "${dailyResetHour}h",
                        icon = Icons.Filled.Schedule,
                        onClick = { showResetHourDialog = true }
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Tolerancia",
                        subtitle = "Tempo extra antes de bloquear",
                        value = "$gracePeriodMinutes min",
                        icon = Icons.Filled.TimerOff,
                        onClick = { showGraceDialog = true }
                    )
                }
            }

            item { SectionLabel("Rotina de sono") }
            item {
                SettingsGroup {
                    SwitchItem(
                        title = "Rotina de sono",
                        subtitle = "Bloqueia o celular antes de dormir e ao acordar",
                        icon = Icons.Filled.Bedtime,
                        checked = sleepRoutineEnabled,
                        onCheckedChange = { enabled ->
                            sleepError = null
                            viewModel.setSleepRoutineEnabled(enabled)
                        }
                    )
                    if (sleepRoutineEnabled) {
                        GroupDivider()
                        SettingsItem(
                            title = "Dormir às",
                            subtitle = "Bloqueio começa 30 min antes",
                            value = formatTimeOfDayMinutes(sleepTimeMinutes),
                            icon = Icons.Filled.Bedtime,
                            onClick = { showSleepTimeDialog = true }
                        )
                        GroupDivider()
                        SettingsItem(
                            title = "Acordar às",
                            subtitle = "Sugestão de sol ao acordar",
                            value = formatTimeOfDayMinutes(wakeTimeMinutes),
                            icon = Icons.Filled.WbSunny,
                            onClick = { showWakeTimeDialog = true }
                        )
                        GroupDivider()
                        SettingsItem(
                            title = "Tempo de sol pela manhã",
                            subtitle = "Bloqueio depois de acordar",
                            value = "$wakeBlockMinutes min",
                            icon = Icons.Filled.WbSunny,
                            onClick = { showWakeBlockDialog = true }
                        )
                    }
                    GroupDivider()
                    SettingsItem(
                        title = "Calculadora e registro de sono",
                        subtitle = "Horário para dormir, Estou dormindo e pontos",
                        icon = Icons.Filled.Bedtime,
                        onClick = { navController.navigate("sleep") }
                    )
                }
            }
            if (sleepError != null) {
                item {
                    Text(
                        text = sleepError.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.error,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp)
                    )
                }
            }
            if (sleepRoutineEnabled) {
                item {
                    val blockStart = (sleepTimeMinutes - Constants.SLEEP_WIND_DOWN_MINUTES + 1440) % 1440
                    val blockEnd = (wakeTimeMinutes + wakeBlockMinutes) % 1440
                    Text(
                        text = "Celular bloqueado das ${formatTimeOfDayMinutes(blockStart)} às " +
                            "${formatTimeOfDayMinutes(blockEnd)}. Nesse período funcionam relógio, alarme, " +
                            "ligações de emergência e notificações. Desativar ou mudar os horários pede PIN (se ativado).",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.9f),
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp)
                    )
                }
            }

            item { SectionLabel("Proteção") }
            item {
                SettingsGroup {
                    SwitchItem(
                        title = "Proteger alterações com PIN",
                        subtitle = "Pede PIN para remover sites, desligar bloqueios ou mudar regras",
                        icon = Icons.Filled.Lock,
                        checked = pinLockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                viewModel.requestSetOrChangePin(requireCurrent = false)
                            } else {
                                viewModel.disablePinLock()
                            }
                        }
                    )
                    if (pinLockEnabled) {
                        GroupDivider()
                        SettingsItem(
                            title = "Alterar PIN",
                            subtitle = "Trocar o PIN de proteção",
                            icon = Icons.Filled.Password,
                            onClick = { viewModel.requestSetOrChangePin(requireCurrent = true) }
                        )
                    }
                }
            }
            if (pinLockEnabled) {
                item {
                    Text(
                        text = if (viewModel.deviceSecure) {
                            "Se esquecer o PIN, use a senha/bloqueio de tela do celular para recuperar."
                        } else {
                            "Seu celular não tem bloqueio de tela configurado: se esquecer o PIN, só limpando os dados do app."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp)
                    )
                }
            }

            item { SectionLabel("Notificacoes") }
            item {
                SettingsGroup {
                    SwitchItem(
                        title = "Limite de app",
                        subtitle = "Avisar ao atingir o tempo",
                        checked = limitNotificationsEnabled,
                        onCheckedChange = { viewModel.setLimitNotificationsEnabled(it) }
                    )
                    GroupDivider()
                    SwitchItem(
                        title = "Site bloqueado",
                        subtitle = "Avisar quando um dominio for barrado",
                        checked = siteNotificationsEnabled,
                        onCheckedChange = { viewModel.setSiteNotificationsEnabled(it) }
                    )
                }
            }

            item { SectionLabel("Aparencia") }
            item {
                SettingsGroup {
                    SettingsItem(
                        title = "Tema",
                        subtitle = "Sistema, claro ou escuro",
                        value = when (themeMode) {
                            Constants.ThemeMode.LIGHT -> "Claro"
                            Constants.ThemeMode.DARK -> "Escuro"
                            else -> "Sistema"
                        },
                        icon = Icons.Filled.Palette,
                        onClick = { showThemeDialog = true }
                    )
                }
            }

            item { SectionLabel("Dados") }
            item {
                SettingsGroup {
                    SettingsItem(
                        title = "Exportar configuracoes",
                        subtitle = "Salvar suas preferencias em JSON",
                        icon = Icons.Filled.Download,
                        onClick = { showExportDialog = true }
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Importar configuracoes",
                        subtitle = "Restaurar de um arquivo JSON",
                        icon = Icons.Filled.Upload,
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Limpar todos os dados",
                        subtitle = "Historico, limites, sites e ajustes",
                        icon = Icons.Filled.DeleteForever,
                        onClick = { showClearConfirm = true }
                    )
                }
            }

            item { SectionLabel("Consumo do app") }
            item {
                SettingsGroup {
                    SelfUsageRow(
                        title = "Últimas 24 horas",
                        period = selfUsage.last24h,
                        hasData = selfUsage.hasData
                    )
                    GroupDivider()
                    SelfUsageRow(
                        title = "Últimos 7 dias",
                        period = selfUsage.last7d,
                        hasData = selfUsage.hasData
                    )
                    GroupDivider()
                    SelfUsageRow(
                        title = "Últimos 30 dias",
                        period = selfUsage.last30d,
                        hasData = selfUsage.hasData
                    )
                }
            }
            item {
                Text(
                    text = "Estimativa pelo tempo de CPU do Tela Leve " +
                        "(referência de ${SelfBatteryUsage.REFERENCE_CAPACITY_MAH.toInt()} mAh). " +
                        "O Android não libera o consumo exato por app.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp)
                )
            }

            item { SectionLabel("Sobre") }
            item {
                SettingsGroup {
                    SettingsItem(
                        title = "Versao",
                        subtitle = "${viewModel.versionName} (${viewModel.versionCode})",
                        icon = Icons.Filled.Info
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Licenca",
                        subtitle = "GPL-3.0 - software livre",
                        icon = Icons.Filled.Gavel
                    )
                    GroupDivider()
                    SettingsItem(
                        title = "Codigo fonte",
                        subtitle = "GitHub - contribua ou reporte bugs",
                        icon = Icons.Filled.Code,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://github.com/choke-code/tela-leve")
                                    )
                                )
                            }
                        }
                    )
                }
            }

            exportImportError?.let { message ->
                item {
                    MessageCard(message = message, tone = colors.error) {
                        viewModel.clearMessages()
                    }
                }
            }
            exportImportSuccess?.let { message ->
                item {
                    MessageCard(message = message, tone = colors.primary) {
                        viewModel.clearMessages()
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
            }
            item {
                Text(
                    text = "Tela Leve — feito para te devolver o tempo",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        exportLauncher.launch("screentime_backup.json")
                    },
                    shape = CircleShape
                ) { Text("Escolher local") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showExportDialog = false },
                    shape = CircleShape
                ) { Text("Cancelar") }
            },
            title = { Text("Exportar configuracoes") },
            text = { Text("Escolha onde salvar o arquivo JSON com suas preferencias.") }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllData()
                        showClearConfirm = false
                    },
                    shape = CircleShape
                ) { Text("Limpar tudo") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearConfirm = false },
                    shape = CircleShape
                ) { Text("Cancelar") }
            },
            title = { Text("Confirmar limpeza") },
            text = {
                Text("Isso apagara TODO o historico, limites de apps, sites bloqueados e configuracoes. Nao pode ser desfeito.")
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {},
            dismissButton = {
                OutlinedButton(
                    onClick = { showThemeDialog = false },
                    shape = CircleShape
                ) { Text("Fechar") }
            },
            title = { Text("Tema") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeOption("Sistema", themeMode == Constants.ThemeMode.SYSTEM) {
                        viewModel.setThemeMode(Constants.ThemeMode.SYSTEM)
                        showThemeDialog = false
                    }
                    ThemeOption("Claro", themeMode == Constants.ThemeMode.LIGHT) {
                        viewModel.setThemeMode(Constants.ThemeMode.LIGHT)
                        showThemeDialog = false
                    }
                    ThemeOption("Escuro", themeMode == Constants.ThemeMode.DARK) {
                        viewModel.setThemeMode(Constants.ThemeMode.DARK)
                        showThemeDialog = false
                    }
                }
            }
        )
    }

    if (showResetHourDialog) {
        NumberPickerDialog(
            title = "Hora do reinicio diario",
            initial = dailyResetHour,
            range = 0..23,
            suffix = "h",
            onDismiss = { showResetHourDialog = false },
            onConfirm = {
                viewModel.setDailyResetHour(it)
                showResetHourDialog = false
            }
        )
    }

    if (showGraceDialog) {
        NumberPickerDialog(
            title = "Periodo de tolerancia",
            initial = gracePeriodMinutes,
            range = 0..60,
            suffix = " min",
            onDismiss = { showGraceDialog = false },
            onConfirm = {
                viewModel.setGracePeriodMinutes(it)
                showGraceDialog = false
            }
        )
    }

    if (showSleepTimeDialog) {
        TimeOfDayPickerDialog(
            title = "Hora de dormir",
            initialMinutes = sleepTimeMinutes,
            onDismiss = { showSleepTimeDialog = false },
            onConfirm = { minutes ->
                showSleepTimeDialog = false
                if (!SleepRoutineSchedule.isValidConfig(minutes, wakeTimeMinutes, wakeBlockMinutes)) {
                    sleepError = "Escolha horários de dormir e acordar que deixem uma noite de descanso válida."
                } else {
                    sleepError = null
                    viewModel.setSleepTimeMinutes(minutes)
                }
            }
        )
    }

    if (showWakeTimeDialog) {
        TimeOfDayPickerDialog(
            title = "Hora de acordar",
            initialMinutes = wakeTimeMinutes,
            onDismiss = { showWakeTimeDialog = false },
            onConfirm = { minutes ->
                showWakeTimeDialog = false
                if (!SleepRoutineSchedule.isValidConfig(sleepTimeMinutes, minutes, wakeBlockMinutes)) {
                    sleepError = "Escolha horários de dormir e acordar que deixem uma noite de descanso válida."
                } else {
                    sleepError = null
                    viewModel.setWakeTimeMinutes(minutes)
                }
            }
        )
    }

    if (showWakeBlockDialog) {
        WakeBlockDialog(
            current = wakeBlockMinutes,
            onDismiss = { showWakeBlockDialog = false },
            onConfirm = { minutes ->
                showWakeBlockDialog = false
                viewModel.setWakeBlockMinutes(minutes)
            }
        )
    }

    if (showPinSetup) {
        PinSetupDialog(
            title = if (pinLockEnabled) "Alterar PIN" else "Criar PIN",
            onDismiss = { viewModel.dismissPinSetup() },
            onConfirm = { pin -> viewModel.savePin(pin) }
        )
    }

    PinGuardHost(
        title = pinRequest?.title,
        message = pinRequest?.message,
        onSubmitPin = { pin -> viewModel.submitPin(pin) },
        onDeviceCredentialConfirmed = { viewModel.submitDeviceCredential() },
        onCancel = { viewModel.cancelPinRequest() }
    )
}

/* ------------------------------------------------------------------------- */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMediumEmphasized,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 2.dp)
    )
}

/* ------------------------------------------------------------------------- */
/* Consumo do proprio app (estimativa pelo tempo de CPU)                      */
/* ------------------------------------------------------------------------- */

private val PtBr: Locale = Locale("pt", "BR")

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SelfUsageRow(
    title: String,
    period: SelfBatteryUsage.Period,
    hasData: Boolean
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TonalIcon(
            icon = Icons.Filled.BatteryChargingFull,
            tint = colors.primary,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (hasData) {
                    "${formatCpuTime(period.cpuMillis)} de CPU · " +
                        "${formatBatteryPercent(period.percent)} da bateria"
                } else {
                    "Aguardando dados"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (hasData) formatMilliAmps(period.estimatedMah) else "—",
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = if (hasData) colors.primary else colors.onSurfaceVariant
        )
    }
}

/** mAh com a precisao que faz sentido em numeros pequenos. */
private fun formatMilliAmps(mah: Float): String = when {
    mah < 0.1f -> "<0,1 mAh"
    mah < 10f -> String.format(PtBr, "%.1f mAh", mah)
    else -> String.format(PtBr, "%.0f mAh", mah)
}

private fun formatBatteryPercent(percent: Float): String = when {
    percent < 0.01f -> "<0,01%"
    percent < 1f -> String.format(PtBr, "%.2f%%", percent)
    percent < 10f -> String.format(PtBr, "%.1f%%", percent)
    else -> String.format(PtBr, "%.0f%%", percent)
}

private fun formatCpuTime(millis: Long): String {
    val seconds = millis / 1000
    return when {
        seconds < 1 -> "<1 s"
        seconds < 60 -> "$seconds s"
        seconds < 3600 -> {
            val minutes = seconds / 60
            val rest = seconds % 60
            if (rest == 0L) "$minutes min" else "$minutes min $rest s"
        }
        else -> {
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            if (minutes == 0L) "$hours h" else "$hours h $minutes min"
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    granted: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !granted) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TonalIcon(
            icon = icon,
            tint = if (granted) colors.primary else colors.secondary,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(MaterialShapes.Cookie4Sided.toShape())
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Concedida",
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(17.dp)
                )
            }
        } else {
            TextButton(onClick = onClick) {
                Text(
                    text = "Conceder",
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = colors.secondary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemeOption(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NumberPickerDialog(
    title: String,
    initial: Int,
    range: IntRange,
    suffix: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    val colors = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "$value$suffix",
                    style = MaterialTheme.typography.displayMediumEmphasized,
                    color = colors.primary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { value = if (value > range.first) value - 1 else range.last },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) { Text("-") }
                    OutlinedButton(
                        onClick = { value = if (value < range.last) value + 1 else range.first },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) { Text("+") }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(value) }, shape = MaterialShapes.Pill.toShape()) { Text("Salvar") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = MaterialShapes.Pill.toShape()) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WakeBlockDialog(
    current: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var selected by remember(current) { mutableStateOf(current.coerceIn(15, 30)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text("Tempo de sol pela manhã") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Por quanto tempo o celular fica bloqueado depois de acordar?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                listOf(15, 20, 30).forEach { minutes ->
                    ThemeOption("$minutes min", selected == minutes) { selected = minutes }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selected) },
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Salvar") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MessageCard(message: String, tone: Color, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = tone.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = tone
            )
            TextButton(onClick = onDismiss) {
                Text("OK", color = tone, style = MaterialTheme.typography.labelMediumEmphasized)
            }
        }
    }
}
