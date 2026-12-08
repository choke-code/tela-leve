package com.screentime.feature.apps.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.screentime.core.ui.theme.BrandColors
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
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    val appsWithLimits by homeViewModel.appsWithLimits.collectAsStateWithLifecycle()
    val totalScreenTime by homeViewModel.totalScreenTime.collectAsStateWithLifecycle()
    val isLoading by homeViewModel.isLoading.collectAsStateWithLifecycle()
    val error by homeViewModel.error.collectAsStateWithLifecycle()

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
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isLoading) { homeViewModel.refresh() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Atualizar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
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

@Composable
private fun FocusHero(
    totalScreenTime: Long,
    limitedCount: Int,
    overLimitCount: Int,
    budgetProgress: Float,
    hasBudget: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val trackColor = colors.onPrimaryContainer.copy(alpha = 0.14f)
    val ringColor = colors.onPrimaryContainer

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colors.primaryContainer,
                        colors.primaryContainer.copy(alpha = 0.75f)
                    )
                )
            )
            .padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tempo de tela hoje",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.75f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = totalScreenTime.formatDuration(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        text = if (limitedCount > 0) "$limitedCount com limite" else "Sem limites",
                        color = colors.primary
                    )
                    if (overLimitCount > 0) {
                        StatusPill(
                            text = "$overLimitCount no limite",
                            color = colors.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(92.dp)) {
                    val stroke = 9.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    if (hasBudget) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * budgetProgress,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (hasBudget) "${(budgetProgress * 100).toInt()}%" else "--",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onPrimaryContainer
                    )
                    Text(
                        text = "do limite",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimaryContainer.copy(alpha = 0.7f)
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
