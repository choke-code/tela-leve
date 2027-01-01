package com.screentime.app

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentime.core.common.Constants
import com.screentime.core.common.SleepRoutineSchedule
import com.screentime.core.common.formatTimeOfDayMinutes
import com.screentime.core.ui.component.TimeOfDayPickerDialog
import com.screentime.core.ui.component.TonalIcon

/**
 * Perguntas de ativacao da rotina de sono.
 *
 * Aparece depois das permissoes no primeiro uso (e uma unica vez para quem
 * atualizou o app vindo de uma versao sem rotina de sono).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SleepRoutineOnboardingScreen(
    onActivate: (sleepMinutes: Int, wakeMinutes: Int) -> Unit,
    onSkip: () -> Unit
) {
    var sleepMinutes by rememberSaveable { mutableIntStateOf(Constants.DEFAULT_SLEEP_TIME_MINUTES) }
    var wakeMinutes by rememberSaveable { mutableIntStateOf(Constants.DEFAULT_WAKE_TIME_MINUTES) }
    var showSleepPicker by remember { mutableStateOf(false) }
    var showWakePicker by remember { mutableStateOf(false) }

    val timesValid = SleepRoutineSchedule.isValidConfig(
        sleepMinutes,
        wakeMinutes,
        Constants.DEFAULT_WAKE_BLOCK_MINUTES
    )
    val colors = MaterialTheme.colorScheme

    if (showSleepPicker) {
        TimeOfDayPickerDialog(
            title = "Hora de dormir",
            initialMinutes = sleepMinutes,
            onDismiss = { showSleepPicker = false },
            onConfirm = { minutes ->
                sleepMinutes = minutes
                showSleepPicker = false
            }
        )
    }
    if (showWakePicker) {
        TimeOfDayPickerDialog(
            title = "Hora de acordar",
            initialMinutes = wakeMinutes,
            onDismiss = { showWakePicker = false },
            onConfirm = { minutes ->
                wakeMinutes = minutes
                showWakePicker = false
            }
        )
    }

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            Surface(color = colors.background) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!timesValid) {
                        Text(
                            text = "Escolha horários de dormir e acordar que deixem uma noite de descanso válida.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Button(
                        onClick = { onActivate(sleepMinutes, wakeMinutes) },
                        enabled = timesValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        shape = MaterialShapes.Pill.toShape(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            disabledContainerColor = colors.surfaceContainerHigh,
                            disabledContentColor = colors.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = "Ativar rotina de sono",
                            fontSize = 16.sp,
                            style = MaterialTheme.typography.titleMediumEmphasized
                        )
                    }
                    TextButton(onClick = onSkip) {
                        Text(
                            text = "Agora não",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SleepSetupHero() }

            item {
                SleepTimeCard(
                    label = "Quero dormir às",
                    time = formatTimeOfDayMinutes(sleepMinutes),
                    icon = Icons.Filled.Bedtime,
                    onClick = { showSleepPicker = true }
                )
            }

            item {
                SleepTimeCard(
                    label = "Quero acordar às",
                    time = formatTimeOfDayMinutes(wakeMinutes),
                    icon = Icons.Filled.WbSunny,
                    onClick = { showWakePicker = true }
                )
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surfaceContainerLowest
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "COMO FUNCIONA",
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = colors.onSurfaceVariant
                        )
                        SleepInfoRow(
                            icon = Icons.Filled.Bedtime,
                            title = "30 min antes de dormir",
                            description = "O celular bloqueia com uma sugestão calma: leia um livro e se prepare para deitar."
                        )
                        SleepInfoRow(
                            icon = Icons.Filled.WbSunny,
                            title = "Ao acordar, por ${Constants.DEFAULT_WAKE_BLOCK_MINUTES} min",
                            description = "O celular continua bloqueado sugerindo tomar sol antes de começar o dia."
                        )
                        SleepInfoRow(
                            icon = Icons.Filled.Lock,
                            title = "Só relógio e notificações",
                            description = "Relógio, alarme, ligações de emergência e notificações continuam funcionando. O resto fica bloqueado."
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Você pode ajustar ou desativar depois em Ajustes (pede PIN se estiver ativado).",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepSetupHero() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary))),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(MaterialShapes.Cookie4Sided.toShape())
                    .background(colors.primaryFixed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Bedtime,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Sua rotina de sono",
            style = MaterialTheme.typography.headlineLargeEmphasized,
            color = colors.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Duas perguntas rápidas para o celular te ajudar a desacelerar de noite e começar o dia com sol.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepTimeCard(
    label: String,
    time: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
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
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TonalIcon(icon = icon, tint = colors.primary, size = 50.dp)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = time,
                    style = MaterialTheme.typography.displaySmallEmphasized,
                    color = colors.primary
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = "Alterar horário",
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepInfoRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}
