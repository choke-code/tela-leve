package com.screentime.feature.statistics.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.Constants
import com.screentime.core.common.formatDuration
import com.screentime.core.common.formatDurationShort
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.component.StatCard
import com.screentime.core.ui.theme.BrandColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Estatisticas", fontWeight = FontWeight.Medium) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RangeChip("Hoje", selectedRange == StatisticsViewModel.TimeRange.TODAY, Modifier.weight(1f)) {
                    viewModel.setTimeRange(StatisticsViewModel.TimeRange.TODAY)
                }
                RangeChip("Semana", selectedRange == StatisticsViewModel.TimeRange.WEEK, Modifier.weight(1f)) {
                    viewModel.setTimeRange(StatisticsViewModel.TimeRange.WEEK)
                }
                RangeChip("Mes", selectedRange == StatisticsViewModel.TimeRange.MONTH, Modifier.weight(1f)) {
                    viewModel.setTimeRange(StatisticsViewModel.TimeRange.MONTH)
                }
            }

            if (isLoading) {
                LoadingIndicator("Carregando estatisticas...")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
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
                                iconColor = BrandColors.Green,
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                title = "Media diaria",
                                value = averageDaily.formatDuration(),
                                icon = Icons.Filled.TrendingUp,
                                iconColor = BrandColors.Accent,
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
                                value = mostUsedApp?.first?.label ?: "-",
                                subtitle = mostUsedApp?.let { it.second.formatDuration() } ?: "-",
                                icon = Icons.Filled.Star,
                                iconColor = Color(0xFFFFD600),
                                modifier = Modifier.weight(1f)
                            )
                            StatCard(
                                title = "Sites bloqueados",
                                value = blockedAttempts.toString(),
                                subtitle = "de $blockedSitesCount dominios",
                                icon = Icons.Filled.Block,
                                iconColor = BrandColors.Accent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (dailyUsage.isNotEmpty()) {
                        item {
                            UsageChartSection(
                                title = "Uso diario",
                                dailyUsage = dailyUsage
                            )
                        }
                    }

                    if (weekdayComparison.isNotEmpty()) {
                        item {
                            WeekdayChartSection(
                                title = "Comparacao por dia da semana",
                                weekdayData = weekdayComparison
                            )
                        }
                    }

                    if (topApps.isNotEmpty()) {
                        item {
                            TopAppsSection(
                                title = "Apps mais usados",
                                topApps = topApps
                            )
                        }
                    }

                    if (recentAttempts.isNotEmpty()) {
                        item {
                            BlockedAttemptsSection(
                                title = "Tentativas de acesso",
                                attempts = recentAttempts
                            )
                        }
                    }

                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, maxLines = 1) },
        modifier = modifier
    )
}

@Composable
fun UsageChartSection(
    title: String,
    dailyUsage: List<StatisticsViewModel.DailyUsage>
) {
    val maxValue = dailyUsage.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L
    val labels = dailyUsage.map { usage ->
        val cal = Calendar.getInstance()
        cal.timeInMillis = usage.date
        Constants.DAY_NAMES_SHORT[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
    }
    val barColor = BrandColors.Green
    val axisColor = MaterialTheme.colorScheme.outlineVariant

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            ) {
                val barSpace = size.width / (dailyUsage.size * 1.6f).coerceAtLeast(1f)
                val barWidth = barSpace * 0.6f
                dailyUsage.forEachIndexed { index, usage ->
                    val ratio = usage.totalMillis.toFloat() / maxValue
                    val barHeight = size.height * ratio
                    val left = barSpace * index + barSpace * 0.3f
                    drawRect(
                        color = barColor,
                        topLeft = Offset(left, size.height - barHeight),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight)
                    )
                }
                drawLine(
                    color = axisColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 2f
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.take(7).forEach { label ->
                    Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun WeekdayChartSection(
    title: String,
    weekdayData: List<StatisticsViewModel.WeekdayUsage>
) {
    val maxValue = weekdayData.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))

            weekdayData.forEach { day ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = day.dayName.take(3),
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 36.dp, height = 18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(day.totalMillis.toFloat() / maxValue)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(BrandColors.Green)
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = day.totalMillis.formatDuration(),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun TopAppsSection(
    title: String,
    topApps: List<Pair<AppInfo, Long>>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            topApps.take(10).forEach { (app, time) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        AppIcon(
                            packageName = app.packageName,
                            size = 36.dp,
                            cornerRadius = 8.dp
                        )
                        Column {
                            Text(
                                text = app.label,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                            Text(
                                text = app.packageName,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = time.formatDuration(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandColors.Green
                    )
                }
            }
        }
    }
}

@Composable
fun BlockedAttemptsSection(
    title: String,
    attempts: List<SiteAccessAttempt>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            attempts.take(10).forEach { attempt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = attempt.domain,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                                .format(Date(attempt.timestamp)),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (attempt.wasBlocked) "Bloqueado" else "Permitido",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (attempt.wasBlocked) BrandColors.Accent else BrandColors.Green
                    )
                }
            }
        }
    }
}
