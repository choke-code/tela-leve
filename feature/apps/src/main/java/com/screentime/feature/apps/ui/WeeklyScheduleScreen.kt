package com.screentime.feature.apps.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.Constants
import com.screentime.core.common.formatDuration
import com.screentime.core.domain.model.WeeklySchedule
import com.screentime.core.ui.component.FilterChip
import com.screentime.core.ui.component.PinGuardHost
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeeklyScheduleScreen(
    navController: androidx.navigation.NavController,
    viewModel: AppsViewModel = hiltViewModel(),
    packageName: String
) {
    val schedules by viewModel.appRepository
        .getSchedulesForApp(packageName)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var appLabel by remember(packageName) { mutableStateOf(packageName) }
    LaunchedEffect(packageName) {
        appLabel = viewModel.appRepository.getApp(packageName).first()?.label ?: packageName
    }

    var editingDay by remember { mutableStateOf<Int?>(null) }
    var copiedSchedule by remember { mutableStateOf<WeeklySchedule?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()
    val activeGoalPackages by viewModel.activeGoalPackages.collectAsStateWithLifecycle()
    val lockedByGoal = activeGoalPackages.contains(packageName)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Programação: $appLabel",
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (lockedByGoal) {
                        "Este app está em uma meta ativa: a programação fica travada até o fim da meta."
                    } else {
                        "Toque em um dia para editar. Segure para copiar a programação do dia. Alterações pedem PIN."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                infoMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(Constants.DAYS_OF_WEEK) { day ->
                        val schedule = schedules.firstOrNull { it.dayOfWeek == day }
                        DayScheduleCard(
                            dayName = Constants.DAY_NAMES[day] ?: "",
                            limitMillis = schedule?.limitMillis ?: 0,
                            isEnabled = schedule?.isEnabled == true,
                            isSelected = editingDay == day,
                            onClick = {
                                if (lockedByGoal) {
                                    infoMessage = "App em uma meta ativa: encerre a meta em Metas para editar."
                                } else {
                                    editingDay = day
                                }
                            },
                            onLongClick = {
                                if (schedule != null && schedule.limitMillis > 0) {
                                    copiedSchedule = schedule
                                    infoMessage = "Copiado: ${Constants.DAY_NAMES[day]} (${schedule.limitMillis.formatDuration()})."
                                } else {
                                    infoMessage = "Esse dia não tem limite para copiar."
                                }
                            }
                        )
                    }
                }

                copiedSchedule?.let { copied ->
                    Text(
                        text = "Programação copiada: ${copied.dayName} • ${copied.limitMillis.formatDuration()}. Abra outro dia e use \"Colar\".",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    editingDay?.let { day ->
        DayEditorDialog(
            dayName = Constants.DAY_NAMES[day] ?: "",
            initialSchedule = schedules.firstOrNull { it.dayOfWeek == day },
            copiedSchedule = copiedSchedule,
            onDismiss = { editingDay = null },
            onSave = { minutes, enabled ->
                editingDay = null
                viewModel.updateDaySchedule(
                    packageName = packageName,
                    dayOfWeek = day,
                    limitMillis = minutes * 60_000L,
                    isEnabled = enabled
                ) {
                    infoMessage = "${Constants.DAY_NAMES[day]}: limite salvo."
                }
            },
            onClear = {
                editingDay = null
                viewModel.updateDaySchedule(
                    packageName = packageName,
                    dayOfWeek = day,
                    limitMillis = 0,
                    isEnabled = false
                ) {
                    infoMessage = "${Constants.DAY_NAMES[day]}: sem limite."
                }
            }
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

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun DayScheduleCard(
    dayName: String,
    limitMillis: Long,
    isEnabled: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val hasLimit = limitMillis > 0 && isEnabled

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(MaterialShapes.Cookie4Sided.toShape())
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialShapes.Cookie4Sided.toShape(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> colors.primaryContainer
                hasLimit -> colors.surfaceContainerLowest
                else -> colors.surfaceContainerLow
            },
            contentColor = when {
                isSelected || hasLimit -> colors.onPrimaryContainer
                else -> colors.onSurfaceVariant
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = if (isSelected || hasLimit) colors.onPrimaryContainer else colors.onSurfaceVariant
                    )
                    if (hasLimit) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(MaterialShapes.Pill.toShape())
                                .background(colors.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Limite ativo",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PauseCircle,
                            contentDescription = "Sem limite",
                            tint = colors.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Text(
                    text = when {
                        hasLimit -> limitMillis.formatDuration()
                        limitMillis > 0 -> "Desativado"
                        else -> "Sem limite"
                    },
                    style = if (hasLimit) {
                        MaterialTheme.typography.headlineSmallEmphasized
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (hasLimit) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayEditorDialog(
    dayName: String,
    initialSchedule: WeeklySchedule?,
    copiedSchedule: WeeklySchedule?,
    onDismiss: () -> Unit,
    onSave: (minutes: Int, enabled: Boolean) -> Unit,
    onClear: () -> Unit
) {
    val initialMinutes = ((initialSchedule?.limitMillis ?: 0L) / 60_000L).toInt()
    var hoursText by remember { mutableStateOf((initialMinutes / 60).toString()) }
    var minutesText by remember { mutableStateOf((initialMinutes % 60).toString()) }
    var enabled by remember { mutableStateOf(initialSchedule?.isEnabled ?: true) }

    val hours = hoursText.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minutes = minutesText.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val totalMinutes = hours * 60 + minutes

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(dayName, style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Limite ativo",
                            style = MaterialTheme.typography.titleSmallEmphasized
                        )
                        Text(
                            text = "Desligue para nao limitar nesse dia",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { new ->
                            if (new.length <= 2 && new.all { it.isDigit() }) hoursText = new
                        },
                        label = { Text("Horas") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { new ->
                            if (new.length <= 2 && new.all { it.isDigit() }) minutesText = new
                        },
                        label = { Text("Minutos") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30, 60, 120, 180).forEach { preset ->
                        FilterChip(
                            text = if (preset < 60) "${preset}min" else "${preset / 60}h",
                            selected = totalMinutes == preset && enabled,
                            onClick = {
                                hoursText = (preset / 60).toString()
                                minutesText = (preset % 60).toString()
                                enabled = true
                            }
                        )
                    }
                }

                if (copiedSchedule != null) {
                    TextButton(onClick = {
                        val mins = (copiedSchedule.limitMillis / 60_000L).toInt()
                        hoursText = (mins / 60).toString()
                        minutesText = (mins % 60).toString()
                        enabled = copiedSchedule.isEnabled
                    }) {
                        Text(
                            text = "Colar programação de ${copiedSchedule.dayName}",
                            style = MaterialTheme.typography.labelLargeEmphasized
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(totalMinutes, enabled) },
                enabled = totalMinutes > 0
            ) { Text("Salvar", style = MaterialTheme.typography.labelLargeEmphasized) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onClear) { Text("Limpar") }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}
