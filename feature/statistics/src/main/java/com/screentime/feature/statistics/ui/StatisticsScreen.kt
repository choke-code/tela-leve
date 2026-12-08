package com.screentime.feature.statistics.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.Constants
import com.screentime.core.common.formatDuration
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.ui.component.LeveHeader
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.component.SectionHeader
import com.screentime.core.ui.component.StatCard
import com.screentime.core.ui.component.TonalIcon
import com.screentime.core.ui.theme.LeveMotion
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.SiteAccessAttempt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun StatisticsScreen(
    navController: androidx.navigation.NavController,
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val totalScreenTime by viewModel.totalScreenTime.collectAsStateWithLifecycle()
    val averageDaily by viewModel.averageDaily.collectAsStateWithLifecycle()
    val mostUsedApp by viewModel.mostUsedApp.collectAsStateWithLifecycle()
    val topApps by viewModel.topApps.collectAsStateWithLifecycle()
    val dailyUsage by viewModel.dailyUsage.collectAsStateWithLifecycle()
    val weekdayComparison by viewModel.weekdayComparison.collectAsStateWithLifecycle()
    val blockedSitesCount by viewModel.blockedSitesCount.collectAsStateWithLifecycle()
    val blockedAttempts by viewModel.blockedAttempts.collectAsStateWithLifecycle()
    val recentAttempts by viewModel.recentAttempts.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val selectedRange by viewModel.selectedRange.collectAsStateWithLifecycle()

    val colors = MaterialTheme.colorScheme

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            LeveHeader(
                title = "Estatisticas",
                subtitle = "Seu ritmo digital em numeros"
            )

            RangeSelector(
                selected = selectedRange,
                onSelect = { viewModel.setTimeRange(it) }
            )

            if (isLoading) {
                LoadingIndicator("Lendo seus numeros...")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard(
                                title = "Tempo total",
                                value = totalScreenTime.formatDuration(),
                                icon = Icons.Filled.Timer,
                                iconColor = colors.primary,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                title = "Media diaria",
                                value = averageDaily.formatDuration(),
                                icon = Icons.Filled.TrendingUp,
                                iconColor = colors.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard(
                                title = "App mais usado",
                                value = mostUsedApp?.first?.label ?: "—",
                                subtitle = mostUsedApp?.let { it.second.formatDuration() } ?: "Sem dados",
                                icon = Icons.Filled.Star,
                                iconColor = colors.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                title = "Sites bloqueados",
                                value = blockedAttempts.toString(),
                                subtitle = "de $blockedSitesCount dominios",
                                icon = Icons.Filled.Block,
                                iconColor = colors.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (dailyUsage.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Uso diario")
                        }
                        item {
                            UsageChartCard(dailyUsage = dailyUsage)
                        }
                    }

                    if (weekdayComparison.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Por dia da semana")
                        }
                        item {
                            WeekdayChartCard(weekdayData = weekdayComparison)
                        }
                    }

                    if (topApps.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Apps mais usados")
                        }
                        item {
                            TopAppsCard(topApps = topApps)
                        }
                    }

                    if (recentAttempts.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Tentativas de acesso")
                        }
                        item {
                            BlockedAttemptsCard(attempts = recentAttempts)
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------- */
/* Seletor de periodo (segmentado, pilula deslizante)                         */
/* ------------------------------------------------------------------------- */

@Composable
private fun RangeSelector(
    selected: StatisticsViewModel.TimeRange,
    onSelect: (StatisticsViewModel.TimeRange) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        StatisticsViewModel.TimeRange.TODAY to "Hoje",
        StatisticsViewModel.TimeRange.WEEK to "Semana",
        StatisticsViewModel.TimeRange.MONTH to "Mes"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = CircleShape,
        color = colors.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (range, label) ->
                val isSelected = selected == range
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable { onSelect(range) },
                    shape = CircleShape,
                    color = if (isSelected) colors.surfaceContainerLowest else Color.Transparent
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) colors.onSurface else colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------- */
/* Grafico de barras                                                          */
/* ------------------------------------------------------------------------- */

@Composable
fun UsageChartCard(dailyUsage: List<StatisticsViewModel.DailyUsage>) {
    val colors = MaterialTheme.colorScheme
    val maxValue = dailyUsage.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L
    val labels = dailyUsage.map { usage ->
        val cal = Calendar.getInstance()
        cal.timeInMillis = usage.date
        Constants.DAY_NAMES_SHORT[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tempo por dia",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                Text(
                    text = "pico ${maxValue.formatDuration()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            ) {
                val slot = size.width / dailyUsage.size.coerceAtLeast(1)
                val barWidth = (slot * 0.44f).coerceAtLeast(6.dp.toPx())
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

                dailyUsage.forEachIndexed { index, usage ->
                    val ratio = usage.totalMillis.toFloat() / maxValue
                    val barHeight = (size.height * ratio).coerceAtLeast(barWidth)
                    val left = slot * index + (slot - barWidth) / 2f
                    val top = size.height - barHeight

                    drawRoundRect(
                        color = colors.surfaceContainerHigh,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(colors.primary, colors.primary.copy(alpha = 0.62f)),
                            startY = top,
                            endY = size.height
                        ),
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                labels.take(7).forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun WeekdayChartCard(weekdayData: List<StatisticsViewModel.WeekdayUsage>) {
    val colors = MaterialTheme.colorScheme
    val maxValue = weekdayData.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            weekdayData.forEach { day ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = day.dayName.take(3),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.width(34.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                    ) {
                        val progress by animateFloatAsState(
                            targetValue = day.totalMillis.toFloat() / maxValue,
                            animationSpec = LeveMotion.spatialSlow,
                            label = "weekdayBar"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.primary, colors.primary.copy(alpha = 0.6f))
                                    )
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = day.totalMillis.formatDuration(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurface,
                        modifier = Modifier.width(56.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TopAppsCard(topApps: List<Pair<AppInfo, Long>>) {
    val colors = MaterialTheme.colorScheme
    val maxTime = topApps.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            topApps.take(10).forEachIndexed { index, (app, time) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.width(18.dp)
                    )
                    AppIcon(packageName = app.packageName, size = 38.dp, cornerRadius = 12.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerHigh)
                        ) {
                            val progress by animateFloatAsState(
                                targetValue = time.toFloat() / maxTime,
                                animationSpec = LeveMotion.spatialSlow,
                                label = "topAppBar"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = time.formatDuration(),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@Composable
fun BlockedAttemptsCard(attempts: List<SiteAccessAttempt>) {
    val colors = MaterialTheme.colorScheme
    val formatter = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            attempts.take(10).forEach { attempt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TonalIcon(
                        icon = Icons.Filled.Block,
                        tint = if (attempt.wasBlocked) colors.error else colors.primary,
                        size = 34.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attempt.domain,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatter.format(Date(attempt.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (attempt.wasBlocked) colors.errorContainer
                        else colors.primaryContainer
                    ) {
                        Text(
                            text = if (attempt.wasBlocked) "Bloqueado" else "Permitido",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (attempt.wasBlocked) colors.onErrorContainer
                            else colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
