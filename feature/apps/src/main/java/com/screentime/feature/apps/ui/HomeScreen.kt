package com.screentime.feature.apps.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.screentime.core.common.formatDuration
import com.screentime.core.ui.component.AppCard
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.LeveHeader
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.component.NoticeCard
import com.screentime.core.ui.component.SectionHeader
import com.screentime.core.ui.component.StatusPill
import com.screentime.feature.apps.repository.AppUsageWithLimit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    navController: NavController,
    isFirstRun: Boolean,
    allPermissionsGranted: Boolean,
    monitoringEnabled: Boolean,
    onOpenApps: () -> Unit,
    onOpenSites: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSleep: () -> Unit = {},
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    val appsWithLimits by homeViewModel.appsWithLimits.collectAsStateWithLifecycle()
    val totalScreenTime by homeViewModel.totalScreenTime.collectAsStateWithLifecycle()
    val isLoading by homeViewModel.isLoading.collectAsStateWithLifecycle()
    val error by homeViewModel.error.collectAsStateWithLifecycle()

    val goalsViewModel: GoalsViewModel = hiltViewModel()
    val goalUis by goalsViewModel.goalUis.collectAsStateWithLifecycle()
    val activeGoal = goalUis.firstOrNull { it.isActive }

    LaunchedEffect(allPermissionsGranted, monitoringEnabled, isFirstRun) {
        if (allPermissionsGranted && monitoringEnabled && !isFirstRun) {
            homeViewModel.refresh()
        }
    }

    val totalLimit = remember(appsWithLimits) {
        appsWithLimits.sumOf { it.effectiveLimitMillis }
    }
    val limitedCount = appsWithLimits.count { it.hasLimit }
    val overLimitCount = appsWithLimits.count { it.isOverLimit }
    val budgetProgress = if (totalLimit > 0) {
        (totalScreenTime.toFloat() / totalLimit).coerceIn(0f, 1f)
    } else 0f

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..11 -> "Bom dia"
            in 12..17 -> "Boa tarde"
            else -> "Boa noite"
        }
    }
    val today = remember {
        SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR")).format(Date())
    }
    // O proprio app nunca aparece no ranking de uso.
    val ownPackage = LocalContext.current.packageName
    val displayApps = remember(appsWithLimits, ownPackage) {
        appsWithLimits.filterNot { it.usage.packageName == ownPackage }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            LeveHeader(
                title = greeting,
                subtitle = today.replaceFirstChar { it.uppercase() },
                trailing = {
                    RefreshAction(
                        enabled = !isLoading,
                        onClick = { homeViewModel.refresh() }
                    )
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    FocusHero(
                        totalScreenTime = totalScreenTime,
                        limitedCount = limitedCount,
                        overLimitCount = overLimitCount,
                        budgetProgress = budgetProgress,
                        hasBudget = totalLimit > 0
                    )
                }

                item {
                    if (activeGoal != null) {
                        ActiveGoalSummaryCard(
                            goalUi = activeGoal,
                            onClick = { navController.navigate("goals") }
                        )
                    } else {
                        GoalsEntryCard(onClick = { navController.navigate("goals") })
                    }
                }

                item {
                    SleepEntryCard(onClick = onOpenSleep)
                }

                if (!allPermissionsGranted) {
                    item {
                        NoticeCard(
                            icon = Icons.Filled.Security,
                            title = "Permissoes pendentes",
                            message = "Algumas permissoes ainda faltam para o monitoramento completo.",
                            actionText = "Ajustar",
                            onAction = onOpenSettings
                        )
                    }
                }

                error?.let { message ->
                    item {
                        NoticeCard(
                            icon = Icons.Filled.TrendingUp,
                            title = "Nao foi possivel atualizar",
                            message = message,
                            tint = MaterialTheme.colorScheme.error,
                            actionText = "Tentar",
                            onAction = { homeViewModel.refresh() }
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = "Mais usados hoje",
                        actionText = if (appsWithLimits.isNotEmpty()) "Ver todos" else null,
                        onActionClick = onOpenApps
                    )
                }

                when {
                    isLoading -> item { LoadingIndicator("Lendo seu dia...") }
                    displayApps.isEmpty() -> item {
                        if (monitoringEnabled && allPermissionsGranted) {
                            EmptyState(
                                icon = Icons.Filled.TimerOff,
                                title = "Nenhum uso registrado ainda",
                                message = "Use alguns apps e volte aqui para ver o seu ritmo."
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Filled.TimerOff,
                                title = "Monitoramento inativo",
                                message = "Ative o monitoramento em Ajustes para acompanhar seu tempo de tela."
                            )
                        }
                    }
                    else -> items(displayApps.take(5), key = { it.usage.packageName }) { appUsage ->
                        HomeAppRow(
                            appUsage = appUsage,
                            onClick = {
                                navController.navigate("app_detail/${appUsage.usage.packageName}")
                            }
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------- */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RefreshAction(enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialShapes.Cookie9Sided.toShape(),
        color = colors.primaryContainer,
        modifier = Modifier
            .size(48.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Atualizar",
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Hero da home: cartao cheio de cor (primary -> tertiary), numero em
 * displayMediumEmphasized, anel de progresso animado com spring e formas
 * organicas do MaterialShapes como decoracao.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FocusHero(
    totalScreenTime: Long,
    limitedCount: Int,
    overLimitCount: Int,
    budgetProgress: Float,
    hasBudget: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = budgetProgress,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "budgetProgress"
    )
    val content = colors.onPrimary
    val trackColor = content.copy(alpha = 0.22f)
    val heroShape = MaterialTheme.shapes.extraLarge

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(colors.primary, colors.tertiary)
                )
            )
    ) {
        // Decoracao: forma organica no canto (sutil, so da textura).
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 22.dp, y = (-18).dp)
                .size(112.dp)
                .clip(MaterialShapes.SoftBurst.toShape())
                .background(content.copy(alpha = 0.10f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TEMPO DE TELA HOJE",
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = content.copy(alpha = 0.85f),
                    letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = totalScreenTime.formatDuration(),
                    style = MaterialTheme.typography.displayMediumEmphasized,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        text = if (limitedCount > 0) "$limitedCount com limite" else "Sem limites",
                        color = content
                    )
                    if (overLimitCount > 0) {
                        StatusPill(
                            text = "$overLimitCount no limite",
                            color = colors.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(96.dp)) {
                    val stroke = 10.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    if (hasBudget) {
                        drawArc(
                            color = content,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (hasBudget) "${(animatedProgress * 100).toInt()}%" else "--",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = content
                    )
                    Text(
                        text = "do limite",
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeAppRow(appUsage: AppUsageWithLimit, onClick: () -> Unit) {
    AppCard(
        packageName = appUsage.usage.packageName,
        label = appUsage.label,
        usageMillis = appUsage.usage.totalForegroundMillis,
        limitMillis = appUsage.effectiveLimitMillis,
        isBlocked = appUsage.isOverLimit,
        onClick = onClick
    )
}
