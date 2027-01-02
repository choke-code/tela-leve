package com.screentime.feature.apps.ui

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.screentime.core.common.SleepSession
import com.screentime.core.common.SleepTracker
import com.screentime.core.common.formatDuration
import com.screentime.core.common.formatTimeOfDay
import com.screentime.core.common.formatTimeOfDayMinutes
import com.screentime.core.ui.component.PinGuardHost
import com.screentime.core.ui.component.SectionHeader
import com.screentime.core.ui.component.StatusPill
import com.screentime.core.ui.component.TimeOfDayPickerDialog
import com.screentime.core.ui.component.TonalIcon
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SleepScreen(
    navController: NavController,
    viewModel: SleepViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    var showWakePicker by remember { mutableStateOf(false) }
    var showStartConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
        while (true) {
            delay(10_000)
            viewModel.refresh()
        }
    }

    if (showWakePicker) {
        TimeOfDayPickerDialog(
            title = "Hora de acordar",
            initialMinutes = state.wakeTimeMinutes,
            onDismiss = { showWakePicker = false },
            onConfirm = { minutes ->
                showWakePicker = false
                viewModel.saveWakeTime(minutes)
            }
        )
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("Sono", style = MaterialTheme.typography.titleLargeEmphasized)
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.snapshot.pendingConfirmation?.let { pending ->
                item(key = "confirm_${pending.nightKey}") {
                    SleepConfirmationCard(
                        session = pending,
                        onOnTime = { viewModel.confirm(true) },
                        onLate = { viewModel.confirm(false) }
                    )
                }
            }

            state.message?.let { message ->
                item(key = "message") {
                    MessageBanner(message = message, onDismiss = { viewModel.clearMessage() })
                }
            }

            item {
                SleepHeroCard(
                    active = state.snapshot.active,
                    routineEnabled = state.routineEnabled,
                    now = state.now,
                    onStartSleeping = { showStartConfirm = true },
                    onEndSleeping = { viewModel.endSleeping() },
                    onRestartSleeping = { viewModel.restartSleeping() }
                )
            }

            item {
                SleepPointsCard(
                    points = state.snapshot.totalPoints,
                    streak = state.snapshot.streak
                )
            }

            item {
                SleepCalculatorCard(
                    wakeMinutes = state.wakeTimeMinutes,
                    feedback = state.wakeSaveFeedback,
                    onChangeWake = { showWakePicker = true }
                )
            }

            item { SectionHeader(title = "Últimas noites") }

            val completed = state.snapshot.completedSessions.take(7)
            if (completed.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surfaceContainerLowest
                    ) {
                        Text(
                            text = "Nenhuma noite registrada ainda. Toque em \"Estou dormindo\" ao deitar ou deixe o celular sem tela por 30 min no horário de dormir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surfaceContainerLowest
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            completed.forEachIndexed { index, session ->
                                SleepHistoryRow(session = session, now = state.now)
                                if (index < completed.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                                        color = colors.outlineVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Detecção automática: se a tela ficar apagada por 30 min dentro do horário de dormir, a noite é registrada a partir do momento em que você deixou o celular de lado. Precisa do monitoramento ativo; o botão \"Estou dormindo\" funciona sempre. Se a detecção começar cedo demais, use \"Recomeçar contagem agora\".",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
    }

    if (showStartConfirm) {
        val plannedWakeAt = remember(state.now, state.wakeTimeMinutes) {
            SleepTracker.predictWakeAt(context, state.now)
        }
        AlertDialog(
            onDismissRequest = { showStartConfirm = false },
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                TonalIcon(
                    icon = Icons.Filled.Bedtime,
                    tint = colors.primary,
                    size = 44.dp
                )
            },
            title = {
                Text(
                    text = "Estou dormindo?",
                    style = MaterialTheme.typography.titleLargeEmphasized
                )
            },
            text = {
                Text(
                    text = "Iniciar a contagem de sono agora? O despertador está previsto para " +
                        "${wakeTimeLabel(plannedWakeAt)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStartConfirm = false
                        viewModel.startSleeping()
                    },
                    shape = MaterialShapes.Pill.toShape()
                ) {
                    Text("Sim, estou dormindo")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showStartConfirm = false },
                    shape = MaterialShapes.Pill.toShape()
                ) {
                    Text("Ainda não")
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepConfirmationCard(
    session: SleepSession,
    onOnTime: () -> Unit,
    onLate: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(icon = Icons.Filled.WbSunny, tint = colors.primary, size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Você acordou na hora certa?",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onPrimaryContainer
                    )
                    Text(
                        text = "Planejado para ${wakeTimeLabel(session.targetWakeAt)}. Se acordou no horário, ganha +1 ponto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
            Button(
                onClick = onOnTime,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = MaterialShapes.Pill.toShape()
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sim, acordei na hora", style = MaterialTheme.typography.titleSmallEmphasized)
            }
            OutlinedButton(
                onClick = onLate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = MaterialShapes.Pill.toShape()
            ) {
                Text("Não acordei na hora certa")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MessageBanner(message: String, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.secondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("OK", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepHeroCard(
    active: SleepSession?,
    routineEnabled: Boolean,
    now: Long,
    onStartSleeping: () -> Unit,
    onEndSleeping: () -> Unit,
    onRestartSleeping: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val content = colors.onPrimary
    val heroShape = MaterialTheme.shapes.extraLarge

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary)))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 24.dp, y = (-20).dp)
                .size(116.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(content.copy(alpha = 0.10f))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(content.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (active != null) Icons.Filled.Bedtime else Icons.Filled.WbSunny,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (active != null) "ESTOU DORMINDO" else "SEU SONO",
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = content.copy(alpha = 0.85f)
                )
            }

            if (active != null) {
                Text(
                    text = active.durationMillis(now).formatDuration(),
                    style = MaterialTheme.typography.displayMediumEmphasized,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Iniciado às ${active.startedAt.formatTimeOfDay()} · " +
                        "despertador às ${wakeTimeLabel(active.targetWakeAt)} · " +
                        if (active.autoStarted) "detectado automaticamente" else "iniciado manualmente",
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Button(
                    onClick = onEndSleeping,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = MaterialShapes.Pill.toShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = content,
                        contentColor = colors.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Acordei agora",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        fontSize = 16.sp
                    )
                }
                if (active.autoStarted) {
                    TextButton(onClick = onRestartSleeping) {
                        Text(
                            text = "Recomeçar contagem agora",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            color = content.copy(alpha = 0.85f)
                        )
                    }
                }
            } else {
                Text(
                    text = "Estou dormindo",
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    color = content
                )
                Text(
                    text = if (routineEnabled) {
                        "Toque ao deitar para começar a contar suas horas. Se a tela ficar apagada por 30 min no horário de dormir, o app detecta sozinho."
                    } else {
                        "Toque ao deitar para contar suas horas. Ative a rotina de sono em Ajustes para o bloqueio noturno e a detecção automática."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.82f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Button(
                    onClick = onStartSleeping,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = MaterialShapes.Pill.toShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = content,
                        contentColor = colors.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bedtime,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Estou dormindo",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepPointsCard(points: Int, streak: Int) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SleepStat(
                    icon = Icons.Filled.Star,
                    value = points.toString(),
                    label = if (points == 1) "ponto" else "pontos",
                    modifier = Modifier.weight(1f)
                )
                SleepStat(
                    icon = Icons.Filled.EmojiEvents,
                    value = streak.toString(),
                    label = if (streak == 1) "noite seguida" else "noites seguidas",
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = if (points > 0) {
                    "Boa! Continue acordando no horário e confirmando para somar mais pontos."
                } else {
                    "Depois de 30 min do horário de acordar, confirme se acordou na hora certa para ganhar +1 ponto."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TonalIcon(icon = icon, tint = colors.primary, size = 40.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = colors.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepCalculatorCard(
    wakeMinutes: Int,
    feedback: WakeSaveFeedback?,
    onChangeWake: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val wakeLabel = formatTimeOfDayMinutes(wakeMinutes)
    val bedtime9 = bedtimeForWake(wakeMinutes, 9)
    val bedtime8 = bedtimeForWake(wakeMinutes, 8)
    val bedtime7 = bedtimeForWake(wakeMinutes, 7)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(icon = Icons.Filled.Schedule, tint = colors.primary, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Calculadora de sono",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = colors.onSurface
                    )
                    Text(
                        text = "Escolha o horário de acordar e veja quando dormir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onChangeWake),
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quero acordar às",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = wakeLabel,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = colors.onSurface
                        )
                    }
                    Text(
                        text = "Alterar",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = colors.primary
                    )
                }
            }

            feedback?.let {
                Text(
                    text = it.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (it.isError) colors.error else colors.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BedtimeResultCard(
                    hours = 9,
                    bedtimeMinutes = bedtime9,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                BedtimeResultCard(
                    hours = 8,
                    bedtimeMinutes = bedtime8,
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Mínimo recomendado (7h): durma às ${formatTimeOfDayMinutes(bedtime7)} " +
                    "para acordar às $wakeLabel.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Text(
                text = "Referência: NHS (Reino Unido) — a maioria dos adultos precisa de 7 a 9 horas de sono por noite.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BedtimeResultCard(
    hours: Int,
    bedtimeMinutes: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "DURMA ÀS",
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.75f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatTimeOfDayMinutes(bedtimeMinutes),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = contentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$hours horas de sono",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepHistoryRow(session: SleepSession, now: Long) {
    val colors = MaterialTheme.colorScheme
    val endedAt = session.endedAt ?: return
    val dateLabel = remember(session.targetWakeAt) {
        SimpleDateFormat("EEE, dd/MM", Locale.forLanguageTag("pt-BR"))
            .format(Date(session.targetWakeAt))
            .replaceFirstChar { it.uppercase() }
    }
    val duration = (endedAt - session.startedAt).coerceAtLeast(0L).formatDuration()
    val confirmed = session.confirmed

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TonalIcon(
            icon = if (confirmed == true) Icons.Filled.WbSunny else Icons.Filled.Bedtime,
            tint = if (confirmed == true) colors.primary else colors.onSurfaceVariant,
            size = 40.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface
            )
            Text(
                text = "${session.startedAt.formatTimeOfDay()} → ${endedAt.formatTimeOfDay()} · $duration",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Text(
                text = if (session.autoStarted) "Detectado automaticamente" else "Iniciado manualmente",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        when (confirmed) {
            true -> StatusPill(
                text = "+1 ponto",
                color = colors.primary,
                icon = Icons.Filled.Star
            )
            false -> StatusPill(
                text = "Não acordou",
                color = colors.onSurfaceVariant
            )
            null -> {
                val due = now >= session.confirmDueAt()
                val expired = now - session.confirmDueAt() > 24L * 60 * 60 * 1000
                StatusPill(
                    text = when {
                        expired -> "Sem confirmação"
                        due -> "Pendente"
                        else -> "Aguardando"
                    },
                    color = if (due && !expired) colors.primary else colors.onSurfaceVariant
                )
            }
        }
    }
}

/** Entrada na Home para a tela de Sono. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SleepEntryCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TonalIcon(icon = Icons.Filled.Bedtime, tint = colors.primary, size = 40.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sono",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface
                )
                Text(
                    text = "Calculadora, Estou dormindo e pontos por acordar na hora",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun bedtimeForWake(wakeMinutes: Int, hours: Int): Int =
    (wakeMinutes - hours * 60).mod(1440)

private fun wakeTimeLabel(targetWakeAt: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = targetWakeAt }
    return formatTimeOfDayMinutes(
        cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    )
}
