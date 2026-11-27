package com.screentime.feature.apps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.screentime.core.common.formatDuration
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.component.SectionHeader
import com.screentime.core.ui.component.StatCard
import com.screentime.core.ui.theme.BrandColors
import com.screentime.feature.apps.repository.AppUsageWithLimit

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

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = {
                    Text(text = "Bem-estar Digital", fontWeight = FontWeight.Medium)
                },
                actions = {
                    IconButton(onClick = { homeViewModel.refresh() }, enabled = !isLoading) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Atualizar",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Configuracoes",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )

            if (!allPermissionsGranted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = BrandColors.Accent.copy(alpha = 0.1f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Permissoes necessarias",
                                fontWeight = FontWeight.Medium,
                                color = BrandColors.Accent
                            )
                            Text(
                                "Configure as permissoes para o app funcionar corretamente",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = onOpenSettings) {
                            Text("Configurar")
                        }
                    }
                }
            }

            error?.let { errorMessage ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = BrandColors.Accent.copy(alpha = 0.1f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            errorMessage,
                            color = BrandColors.Accent,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { homeViewModel.refresh() }) {
                            Text("Tentar novamente")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    title = "Tempo de tela hoje",
                    value = totalScreenTime.formatDuration(),
                    icon = Icons.Filled.Timer,
                    iconColor = BrandColors.Green,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Apps com limite",
                    value = appsWithLimits.count { it.hasLimit }.toString(),
                    icon = Icons.Filled.Schedule,
                    iconColor = BrandColors.Accent,
                    modifier = Modifier.weight(1f)
                )
            }

            when {
                isLoading -> LoadingIndicator("Carregando...")
                appsWithLimits.isNotEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionHeader(
                            title = "Mais usados hoje",
                            actionText = "Ver todos",
                            onActionClick = onOpenApps
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(appsWithLimits.take(5)) { appUsage ->
                                HomeAppCard(
                                    appUsage = appUsage,
                                    onClick = {
                                        navController.navigate("app_detail/${appUsage.usage.packageName}")
                                    }
                                )
                            }
                        }
                    }
                }
                monitoringEnabled && allPermissionsGranted -> EmptyState(
                    icon = Icons.Filled.TimerOff,
                    title = "Nenhum uso registrado ainda",
                    message = "Use alguns apps para ver os dados aqui"
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(title = "Acoes rapidas")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionCard(
                        icon = Icons.Filled.Apps,
                        title = "Apps",
                        subtitle = "Gerenciar limites",
                        color = BrandColors.Green,
                        onClick = onOpenApps,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        icon = Icons.Filled.Language,
                        title = "Sites",
                        subtitle = "Bloquear dominios",
                        color = BrandColors.Accent,
                        onClick = onOpenSites,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        icon = Icons.Filled.BarChart,
                        title = "Estatisticas",
                        subtitle = "Ver relatorios",
                        color = Color(0xFF673AB7),
                        onClick = onOpenStatistics,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun HomeAppCard(
    appUsage: AppUsageWithLimit,
    onClick: () -> Unit
) {
    val hasLimit = appUsage.hasLimit
    val progress = appUsage.progress
    val isOverLimit = appUsage.isOverLimit

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickableCard(onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isOverLimit) BrandColors.Accent.copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(
                packageName = appUsage.usage.packageName,
                size = 44.dp,
                cornerRadius = 12.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appUsage.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                if (hasLimit) {
                    Text(
                        text = "Limite: ${appUsage.effectiveLimitMillis.formatDuration()}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = appUsage.usage.totalForegroundMillis.formatDuration(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isOverLimit) BrandColors.Accent else BrandColors.Green
                )
                if (hasLimit) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (isOverLimit) BrandColors.Accent else BrandColors.Green,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .width(72.dp)
                                .height(6.dp)
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.clickableCard(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

@Composable
fun QuickActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(100.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickableCard(onClick),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.2f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.Center)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = color.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
