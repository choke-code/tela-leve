package com.screentime.feature.settings.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BedtimeOff
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.Constants
import com.screentime.core.ui.component.SectionHeader
import com.screentime.core.ui.component.SettingsItem
import com.screentime.core.ui.component.SwitchItem
import com.screentime.core.ui.theme.BrandColors
import java.io.File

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
    val exportImportError by viewModel.exportImportError.collectAsStateWithLifecycle()
    val exportImportSuccess by viewModel.exportImportSuccess.collectAsStateWithLifecycle()

    var showExportDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showResetHourDialog by remember { mutableStateOf(false) }
    var showGraceDialog by remember { mutableStateOf(false) }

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

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = { Text("Configuracoes") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(title = "Permissoes", subtitle = "Obrigatorias para o funcionamento")
            }
            item {
                Card {
                    PermissionItem(
                        title = "Acesso as estatisticas de uso",
                        subtitle = "Monitorar tempo de tela dos apps",
                        icon = Icons.Filled.Timer,
                        granted = usageAccessGranted,
                        onClick = { viewModel.openUsageAccessSettings() }
                    )
                }
            }
            item {
                Card {
                    PermissionItem(
                        title = "Exibir sobre outros apps",
                        subtitle = "Bloquear apps com sobreposicao",
                        icon = Icons.Filled.Layers,
                        granted = overlayGranted,
                        onClick = { viewModel.openOverlaySettings() }
                    )
                }
            }
            item {
                Card {
                    PermissionItem(
                        title = "Ignorar otimizacao de bateria",
                        subtitle = "Manter monitoramento em segundo plano",
                        icon = Icons.Filled.BatteryAlert,
                        granted = !batteryOptimized,
                        onClick = { viewModel.openBatteryOptimizationSettings() }
                    )
                }
            }
            item {
                Card {
                    PermissionItem(
                        title = "Samsung: nunca dormir",
                        subtitle = "Impedir que o sistema encerre o app",
                        icon = Icons.Filled.BedtimeOff,
                        granted = !batteryOptimized,
                        onClick = { viewModel.openSamsungNeverSleepingSettings() }
                    )
                }
            }
            item {
                Card {
                    PermissionItem(
                        title = "Notificacoes",
                        subtitle = "Alertas de limite e bloqueio",
                        icon = Icons.Filled.Notifications,
                        granted = notificationsGranted,
                        onClick = { viewModel.openNotificationSettings() }
                    )
                }
            }

            item { SectionHeader(title = "Monitoramento") }
            item {
                Card {
                    SwitchItem(
                        title = "Monitoramento ativo",
                        subtitle = "Rastrear uso de apps e sites",
                        checked = monitoringEnabled,
                        onCheckedChange = { viewModel.setMonitoringEnabled(it) }
                    )
                }
            }
            item {
                Card {
                    SettingsItem(
                        title = "Hora de reinicio diario",
                        subtitle = "Quando zerar os contadores",
                        value = "${dailyResetHour}h",
                        icon = Icons.Filled.Schedule,
                        onClick = { showResetHourDialog = true }
                    )
                }
            }
            item {
                Card {
                    SettingsItem(
                        title = "Periodo de tolerancia",
                        subtitle = "Tempo extra antes de bloquear",
                        value = "$gracePeriodMinutes min",
                        icon = Icons.Filled.TimerOff,
                        onClick = { showGraceDialog = true }
                    )
                }
            }

            item { SectionHeader(title = "Notificacoes") }
            item {
                Card {
                    SwitchItem(
                        title = "Avisar ao atingir limite de app",
                        subtitle = "Notificacao quando um app exceder o tempo",
                        checked = limitNotificationsEnabled,
                        onCheckedChange = { viewModel.setLimitNotificationsEnabled(it) }
                    )
                }
            }
            item {
                Card {
                    SwitchItem(
                        title = "Avisar ao bloquear site",
                        subtitle = "Notificacao quando um dominio for bloqueado",
                        checked = siteNotificationsEnabled,
                        onCheckedChange = { viewModel.setSiteNotificationsEnabled(it) }
                    )
                }
            }

            item { SectionHeader(title = "Aparencia") }
            item {
                Card {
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

            item { SectionHeader(title = "Dados", subtitle = "Backup e restauracao") }
            item {
                Card {
                    SettingsItem(
                        title = "Exportar configuracoes",
                        subtitle = "Salvar preferencias em JSON",
                        icon = Icons.Filled.Download,
                        onClick = { showExportDialog = true }
                    )
                }
            }
            item {
                Card {
                    SettingsItem(
                        title = "Importar configuracoes",
                        subtitle = "Restaurar preferencias de um JSON",
                        icon = Icons.Filled.Upload,
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = BrandColors.Accent.copy(alpha = 0.05f)
                    )
                ) {
                    SettingsItem(
                        title = "Limpar todos os dados",
                        subtitle = "Apagar historico, limites, sites e configuracoes",
                        icon = Icons.Filled.DeleteForever,
                        onClick = { showClearConfirm = true }
                    )
                }
            }

            item { SectionHeader(title = "Sobre") }
            item {
                Card {
                    SettingsItem(
                        title = "Versao",
                        subtitle = "Screen Time Control ${viewModel.versionName} (${viewModel.versionCode})",
                        icon = Icons.Filled.Info
                    )
                }
            }
            item {
                Card {
                    SettingsItem(
                        title = "Licenca",
                        subtitle = "GPL-3.0 - software livre",
                        icon = Icons.Filled.Gavel
                    )
                }
            }
            item {
                Card {
                    SettingsItem(
                        title = "Codigo fonte",
                        subtitle = "GitHub - contribua ou reporte bugs",
                        icon = Icons.Filled.Code,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://github.com")
                                    )
                                )
                            }
                        }
                    )
                }
            }

            exportImportError?.let { message ->
                item {
                    MessageCard(message = message, color = BrandColors.Accent) {
                        viewModel.clearMessages()
                    }
                }
            }
            exportImportSuccess?.let { message ->
                item {
                    MessageCard(message = message, color = BrandColors.Green) {
                        viewModel.clearMessages()
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            confirmButton = {
                Button(onClick = {
                    showExportDialog = false
                    exportLauncher.launch("screentime_backup.json")
                }) { Text("Escolher local") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showExportDialog = false }) { Text("Cancelar") }
            },
            title = { Text("Exportar configuracoes") },
            text = { Text("Escolha onde salvar o arquivo JSON com suas preferencias.") }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllData()
                        showClearConfirm = false
                    }
                ) { Text("Limpar tudo") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirm = false }) { Text("Cancelar") }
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
            confirmButton = {},
            dismissButton = {
                OutlinedButton(onClick = { showThemeDialog = false }) { Text("Fechar") }
            },
            title = { Text("Tema") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            title = "Periodo de tolerancia (min)",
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
}

@Composable
private fun ThemeOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onClick, modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) BrandColors.Green else MaterialTheme.colorScheme.onSurface
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = BrandColors.Green
            )
        }
    }
}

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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "$value$suffix",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandColors.Green
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    OutlinedButton(onClick = {
                        value = if (value > range.first) value - 1 else range.last
                    }) { Text("-") }
                    OutlinedButton(onClick = {
                        value = if (value < range.last) value + 1 else range.first
                    }) { Text("+") }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(value) }) { Text("Salvar") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun MessageCard(message: String, color: Color, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                color = color
            )
            TextButton(onClick = onDismiss) { Text("OK", color = color) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) BrandColors.Green else BrandColors.Accent
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(text = title, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Concedida",
                tint = BrandColors.Green
            )
        } else {
            TextButton(onClick = onClick) {
                Text(text = "Conceder", color = BrandColors.Accent, fontWeight = FontWeight.Medium)
            }
        }
    }
}
