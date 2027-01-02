package com.screentime.feature.apps.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.screentime.core.common.formatDate
import com.screentime.core.common.formatDuration
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.NoticeCard
import com.screentime.core.ui.component.PinGuardHost
import com.screentime.core.ui.component.PinSetupDialog
import com.screentime.core.ui.component.SectionHeader
import com.screentime.core.ui.component.StatusPill
import com.screentime.core.ui.component.TonalIcon

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GoalsScreen(
    navController: NavController,
    viewModel: GoalsViewModel = hiltViewModel()
) {
    val pinLockEnabled by viewModel.pinLockEnabled.collectAsStateWithLifecycle()
    val goalUis by viewModel.goalUis.collectAsStateWithLifecycle()
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()

    var showPinSetup by remember { mutableStateOf(false) }

    val activeGoals = goalUis.filter { it.isActive }
    val finishedGoals = goalUis.filter { !it.isActive }
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("Metas", style = MaterialTheme.typography.titleLargeEmphasized)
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
            if (!pinLockEnabled) {
                item {
                    NoticeCard(
                        icon = Icons.Filled.Lock,
                        title = "Proteja suas metas com PIN",
                        message = "Criar e encerrar metas exige PIN (ou a senha do celular). Crie um PIN para começar.",
                        actionText = "Criar PIN",
                        onAction = { showPinSetup = true }
                    )
                }
            }

            item {
                Button(
                    onClick = { navController.navigate("goal_create") },
                    enabled = pinLockEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = MaterialShapes.Pill.toShape()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Nova meta", style = MaterialTheme.typography.titleSmallEmphasized)
                }
            }

            if (activeGoals.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Flag,
                        title = "Nenhuma meta ativa",
                        message = "Escolha uma área pronta (Redes sociais, Jogos, Vídeos e streaming) ou apps específicos, " +
                            "defina o limite diário e por quanto tempo (1 semana, 3 semanas ou 1 mês)."
                    )
                }
            } else {
                item { SectionHeader(title = "Metas ativas") }
                items(activeGoals, key = { it.goal.id }) { goalUi ->
                    GoalCard(
                        goalUi = goalUi,
                        onEnd = { viewModel.requestEndGoalEarly(goalUi.goal) }
                    )
                }
            }

            if (finishedGoals.isNotEmpty()) {
                item { SectionHeader(title = "Concluídas") }
                items(finishedGoals, key = { it.goal.id }) { goalUi ->
                    GoalHistoryCard(goalUi = goalUi)
                }
            }
        }
    }

    if (showPinSetup) {
        PinSetupDialog(
            title = "Criar PIN",
            onDismiss = { showPinSetup = false },
            onConfirm = { pin ->
                viewModel.savePin(pin)
                showPinSetup = false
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
fun GoalCard(
    goalUi: GoalUi,
    onEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val goal = goalUi.goal
    val hasArea = goalUi.areaLabel.isNotEmpty()
    val title = if (hasArea) "Meta de ${goalUi.areaLabel}" else "Meta de ${goal.durationLabel}"
    val subtitle = if (hasArea) {
        "${goal.durationLabel} • Até ${goal.endAt.formatDate()} • ${goal.daysRemaining()} dia(s) restante(s)"
    } else {
        "Até ${goal.endAt.formatDate()} • ${goal.daysRemaining()} dia(s) restante(s)"
    }
    val description = when {
        goalUi.isSharedPool ->
            "Limite diário compartilhado da área (zera todo dia). Travado até o fim da meta."
        hasArea ->
            "Limite diário por app dentro da área (zera todo dia). Travado até o fim da meta."
        else ->
            "Limite diário por app (zera todo dia). Travado até o fim da meta."
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(
                    icon = Icons.Filled.Flag,
                    tint = colors.tertiary,
                    size = 42.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (goalUi.isSharedPool) {
                SharedAreaSummary(goalUi = goalUi)
                Spacer(modifier = Modifier.height(12.dp))
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                goalUi.apps.forEach { appUi ->
                    GoalAppRow(
                        appUi = appUi,
                        sharedPool = goalUi.isSharedPool,
                        areaLimitReached = goalUi.isSharedPool && goalUi.isOverLimit
                    )
                }
            }

            if (onEnd != null) {
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onEnd,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialShapes.Pill.toShape()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Encerrar meta (pede PIN)")
                }
            }
        }
    }
}

/** Resumo do limite compartilhado da area (modo SHARED). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SharedAreaSummary(goalUi: GoalUi) {
    val colors = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = goalUi.progress,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "goalAreaProgress"
    )
    val accent = if (goalUi.isOverLimit) colors.error else colors.primary

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = goalUi.areaLabel.ifEmpty { "Área" },
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface
                )
                Text(
                    text = if (goalUi.isOverLimit) {
                        "Hoje: ${goalUi.totalUsedMillis.formatDuration()} de ${goalUi.sharedLimitMillis.formatDuration()}/dia • limite atingido"
                    } else {
                        "Hoje: ${goalUi.totalUsedMillis.formatDuration()} de ${goalUi.sharedLimitMillis.formatDuration()}/dia"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (goalUi.isOverLimit) colors.error else colors.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        LinearWavyProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            color = accent,
            trackColor = colors.surfaceContainerHigh
        )
        if (goalUi.isOverLimit) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Limite da área atingido: os apps dela ficam bloqueados hoje.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.error
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GoalAppRow(
    appUi: GoalAppUi,
    sharedPool: Boolean = false,
    areaLimitReached: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = appUi.progress,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "goalAppProgress"
    )
    val isOver = if (sharedPool) areaLimitReached else appUi.isOverLimit
    val accent = if (isOver) colors.error else colors.primary

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(
                packageName = appUi.app.packageName,
                size = 32.dp,
                cornerRadius = 10.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appUi.app.label,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        sharedPool && areaLimitReached ->
                            "Hoje: ${appUi.usedTodayMillis.formatDuration()} • limite da área atingido"
                        sharedPool ->
                            "Hoje: ${appUi.usedTodayMillis.formatDuration()}"
                        appUi.isOverLimit ->
                            "Hoje: ${appUi.usedTodayMillis.formatDuration()} de ${appUi.limitMillis.formatDuration()}/dia • atingido"
                        else ->
                            "Hoje: ${appUi.usedTodayMillis.formatDuration()} de ${appUi.limitMillis.formatDuration()}/dia"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOver) colors.error else colors.onSurfaceVariant
                )
            }
        }
        if (!sharedPool) {
            Spacer(modifier = Modifier.height(5.dp))
            LinearWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                color = accent,
                trackColor = colors.surfaceContainerHigh
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GoalHistoryCard(goalUi: GoalUi) {
    val colors = MaterialTheme.colorScheme
    val goal = goalUi.goal
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (goalUi.areaLabel.isNotEmpty()) {
                            "Meta de ${goalUi.areaLabel}"
                        } else {
                            "Meta de ${goal.durationLabel}"
                        },
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = colors.onSurface
                    )
                    Text(
                        text = if (goalUi.areaLabel.isNotEmpty()) {
                            "${goal.durationLabel} • ${goal.startAt.formatDate()} a ${goal.endAt.formatDate()}"
                        } else {
                            "${goal.startAt.formatDate()} a ${goal.endAt.formatDate()}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = goalUi.limitsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (goal.wasEndedEarly) {
                    StatusPill(text = "Encerrada antes", color = colors.onSurfaceVariant)
                } else {
                    StatusPill(text = "Concluída", color = colors.primary, icon = Icons.Filled.WorkspacePremium)
                }
            }
        }
    }
}

/** Resumo da meta ativa na Home (toque abre a tela de Metas). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActiveGoalSummaryCard(goalUi: GoalUi, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val goal = goalUi.goal
    val hasArea = goalUi.areaLabel.isNotEmpty()
    val title = if (hasArea) "Meta de ${goalUi.areaLabel}" else "Meta de ${goal.durationLabel}"
    val subtitle = if (hasArea) {
        "Restam ${goal.daysRemaining()} dia(s) • ${goal.durationLabel} • ${goalUi.limitsSummary}"
    } else {
        "Restam ${goal.daysRemaining()} dia(s) • ${goalUi.limitsSummary}"
    }
    val footer = when {
        goalUi.isSharedPool && goalUi.isOverLimit ->
            "Limite diário da área atingido"
        goalUi.isSharedPool ->
            "Hoje: ${goalUi.totalUsedMillis.formatDuration()} de ${goalUi.totalLimitMillis.formatDuration()} " +
                "(área ${goalUi.areaLabel.ifEmpty { "selecionada" }})"
        goalUi.isOverLimit ->
            "Limite diário atingido em algum app da meta"
        hasArea ->
            "Hoje: ${goalUi.totalUsedMillis.formatDuration()} de ${goalUi.totalLimitMillis.formatDuration()} (soma das cotas da área)"
        else ->
            "Hoje: ${goalUi.totalUsedMillis.formatDuration()} de ${goalUi.totalLimitMillis.formatDuration()} (soma dos apps)"
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(icon = Icons.Filled.Flag, tint = colors.tertiary, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = colors.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearWavyProgressIndicator(
                progress = { goalUi.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                color = if (goalUi.isOverLimit) colors.error else colors.primary,
                trackColor = colors.surfaceContainerHigh
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = footer,
                style = MaterialTheme.typography.labelSmall,
                color = if (goalUi.isOverLimit) colors.error else colors.onSurfaceVariant
            )
        }
    }
}

/** Entrada para a tela de Metas quando ainda nao existe meta ativa. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GoalsEntryCard(onClick: () -> Unit) {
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
            TonalIcon(icon = Icons.Filled.Flag, tint = colors.tertiary, size = 40.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Metas",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface
                )
                Text(
                    text = "Trave um limite diário em uma área (Redes sociais, Jogos, Vídeos) ou em apps específicos por 1 semana, 3 semanas ou 1 mês",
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

/** Botao compacto de atalho para Metas (cabecalho da tela Apps). */
@Composable
fun GoalsShortcutButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.tertiaryContainer,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Flag,
                contentDescription = "Metas",
                tint = colors.onTertiaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
