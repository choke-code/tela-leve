package com.screentime.feature.apps.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.screentime.core.common.formatDuration
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.domain.model.AppLimit
import com.screentime.core.domain.model.WeeklySchedule
import com.screentime.core.domain.repository.AppRepository
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.ui.theme.BrandColors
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

@OptIn(ExperimentalMaterial3Api::class)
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
    val weeklyDays = schedules.count { it.isEnabled && it.limitMillis > 0 }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(label, fontWeight = FontWeight.Medium) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(packageName = packageName, size = 64.dp, cornerRadius = 14.dp)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = label,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = packageName,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Uso hoje: ${todayUsage.formatDuration()}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = BrandColors.Green
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Limite diário",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        limitMillis <= 0 -> "Sem limite definido"
                                        limitActive -> "Ativo • ${limitMillis.formatDuration()} por dia"
                                        else -> "Desativado • ${limitMillis.formatDuration()} por dia"
                                    },
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = limitActive,
                                onCheckedChange = { viewModel.setLimitEnabled(packageName, it) }
                            )
                        }

                        if (limitMillis > 0) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (progress >= 1f) MaterialTheme.colorScheme.error else BrandColors.Green
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (todayUsage >= limitMillis) {
                                    "Limite atingido hoje"
                                } else {
                                    "Restam ${(limitMillis - todayUsage).formatDuration()} hoje"
                                },
                                fontSize = 12.sp,
                                color = if (todayUsage >= limitMillis) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showEditor = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (limitMillis > 0) "Editar limite" else "Definir limite")
                            }
                            if (limit != null) {
                                OutlinedButton(
                                    onClick = { viewModel.removeLimit(packageName) },
                                    modifier = Modifier.weight(1f)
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = null,
                                tint = BrandColors.Green
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Programação semanal",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (weeklyDays > 0) {
                                "Limites diferentes em $weeklyDays dia(s) da semana."
                            } else {
                                "Defina um limite diferente para cada dia da semana. Nos dias sem programação vale o limite diário."
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { navController.navigate("weekly_schedule/$packageName") },
                            modifier = Modifier.fillMaxWidth()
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
