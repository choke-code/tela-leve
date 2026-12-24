package com.screentime.feature.apps.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.screentime.core.common.formatDuration
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.WeeklySchedule
import com.screentime.core.domain.repository.AppRepository
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.ui.component.TonalIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppDetailViewModel @Inject constructor(
    private val appRepository: AppRepository
) : ViewModel() {

    private val _app = MutableStateFlow<AppInfo?>(null)
    val app: StateFlow<AppInfo?> = _app

    private val _limit = MutableStateFlow<AppLimit?>(null)
    val limit: StateFlow<AppLimit?> = _limit

    private val _todayUsage = MutableStateFlow(0L)
    val todayUsage: StateFlow<Long> = _todayUsage

    private val _schedules = MutableStateFlow<List<WeeklySchedule>>(emptyList())
    val schedules: StateFlow<List<WeeklySchedule>> = _schedules

    private var observed: String? = null

    fun observe(packageName: String) {
        if (observed == packageName) return
        observed = packageName
        viewModelScope.launch {
            appRepository.getApp(packageName).collect { _app.value = it }
        }
        viewModelScope.launch {
            appRepository.getLimit(packageName).collect { _limit.value = it }
        }
        viewModelScope.launch {
            appRepository.getUsageHistory(packageName, getTodayStartMillis()).collect {
                _todayUsage.value = it?.totalForegroundMillis ?: 0L
            }
        }
        viewModelScope.launch {
            appRepository.getSchedulesForApp(packageName).collect { _schedules.value = it }
        }
    }

    fun setLimit(packageName: String, minutes: Int) {
        if (minutes <= 0) return
        viewModelScope.launch {
            val current = _limit.value
            appRepository.upsertLimit(
                (current ?: AppLimit(packageName = packageName)).copy(
                    packageName = packageName,
                    dailyLimitMillis = minutes * 60_000L,
                    isEnabled = true,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun setLimitEnabled(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            val current = _limit.value
            if (current == null) {
                if (!enabled) return@launch
                appRepository.upsertLimit(
                    AppLimit(
                        packageName = packageName,
                        dailyLimitMillis = 60 * 60_000L,
                        isEnabled = true
                    )
                )
            } else {
                appRepository.upsertLimit(current.copy(isEnabled = enabled))
            }
        }
    }

    fun removeLimit(packageName: String) {
        viewModelScope.launch { appRepository.deleteLimit(packageName) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDetailScreen(
    navController: NavController,
    packageName: String,
    viewModel: AppDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(packageName) { viewModel.observe(packageName) }

    val app by viewModel.app.collectAsStateWithLifecycle()
    val limit by viewModel.limit.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()

    var showEditor by remember { mutableStateOf(false) }

    val label = app?.label ?: packageName
    val limitMillis = limit?.dailyLimitMillis ?: 0L
    val limitActive = limit?.isEnabled == true && limitMillis > 0
    val progress = if (limitMillis > 0) {
        (todayUsage.toFloat() / limitMillis).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "detailProgress"
    )
    val weeklyDays = schedules.count { it.isEnabled && it.limitMillis > 0 }
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero: cartao de marca com icone do app e o uso de hoje.
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary)))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 18.dp, y = (-16).dp)
                            .size(104.dp)
                            .clip(MaterialShapes.SoftBurst.toShape())
                            .background(colors.onPrimary.copy(alpha = 0.10f))
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(MaterialShapes.Cookie9Sided.toShape())
                                .background(colors.primaryFixed),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIcon(packageName = packageName, size = 52.dp, cornerRadius = 14.dp)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = colors.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimary.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "USO HOJE",
                                style = MaterialTheme.typography.labelSmallEmphasized,
                                color = colors.onPrimary.copy(alpha = 0.85f)
                            )
                            Text(
                                text = todayUsage.formatDuration(),
                                style = MaterialTheme.typography.headlineMediumEmphasized,
                                color = colors.onPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Limite diário",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = colors.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        limitMillis <= 0 -> "Sem limite definido"
                                        limitActive -> "Ativo • ${limitMillis.formatDuration()} por dia"
                                        else -> "Desativado • ${limitMillis.formatDuration()} por dia"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = limitActive,
                                onCheckedChange = { viewModel.setLimitEnabled(packageName, it) }
                            )
                        }

                        if (limitMillis > 0) {
                            Spacer(modifier = Modifier.height(14.dp))
                            val barColor = if (progress >= 1f) colors.error else colors.primary
                            LinearWavyProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(16.dp),
                                color = barColor,
                                trackColor = colors.surfaceContainerHigh
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (todayUsage >= limitMillis) {
                                    "Limite atingido hoje"
                                } else {
                                    "Restam ${(limitMillis - todayUsage).formatDuration()} hoje"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (todayUsage >= limitMillis) {
                                    colors.error
                                } else {
                                    colors.onSurfaceVariant
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showEditor = true },
                                modifier = Modifier.weight(1f),
                                shape = MaterialShapes.Pill.toShape()
                            ) {
                                Text(if (limitMillis > 0) "Editar limite" else "Definir limite")
                            }
                            if (limit != null) {
                                OutlinedButton(
                                    onClick = { viewModel.removeLimit(packageName) },
                                    modifier = Modifier.weight(1f),
                                    shape = MaterialShapes.Pill.toShape()
                                ) {
                                    Text("Remover")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TonalIcon(
                                icon = Icons.Filled.DateRange,
                                tint = colors.tertiary,
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Programação semanal",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = colors.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (weeklyDays > 0) {
                                "Limites diferentes em $weeklyDays dia(s) da semana."
                            } else {
                                "Defina um limite diferente para cada dia da semana. Nos dias sem programação vale o limite diário."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { navController.navigate("weekly_schedule/$packageName") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialShapes.Pill.toShape()
                        ) {
                            Text("Abrir programação semanal")
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        LimitEditorDialog(
            initialMinutes = ((limitMillis / 60_000L).toInt()).takeIf { it > 0 } ?: 60,
            onDismiss = { showEditor = false },
            onConfirm = { minutes ->
                viewModel.setLimit(packageName, minutes)
                showEditor = false
            }
        )
    }
}
