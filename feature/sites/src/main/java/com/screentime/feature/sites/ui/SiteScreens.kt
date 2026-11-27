package com.screentime.feature.sites.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.screentime.core.common.Constants
import com.screentime.core.common.getTodayEndMillis
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
import com.screentime.core.domain.repository.SiteRepository
import com.screentime.core.ui.theme.BrandColors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SiteDetailViewModel @Inject constructor(
    private val siteRepository: SiteRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _site = MutableStateFlow<BlockedSite?>(null)
    val site: StateFlow<BlockedSite?> = _site

    private val _schedules = MutableStateFlow<List<SiteSchedule>>(emptyList())
    val schedules: StateFlow<List<SiteSchedule>> = _schedules

    private val _todayAttempts = MutableStateFlow<List<SiteAccessAttempt>>(emptyList())
    val todayAttempts: StateFlow<List<SiteAccessAttempt>> = _todayAttempts

    private var observed: String? = null

    fun observe(domain: String) {
        if (observed == domain) return
        observed = domain
        viewModelScope.launch {
            siteRepository.getSite(domain).collect { _site.value = it }
        }
        viewModelScope.launch {
            siteRepository.getSchedulesForSite(domain).collect { _schedules.value = it }
        }
        viewModelScope.launch {
            siteRepository.getAttemptsForSite(domain, getTodayStartMillis(), getTodayEndMillis())
                .collect { _todayAttempts.value = it }
        }
    }

    fun setEnabled(domain: String, enabled: Boolean) {
        viewModelScope.launch {
            _site.value?.let {
                siteRepository.upsertSite(
                    it.copy(isEnabled = enabled, updatedAt = System.currentTimeMillis())
                )
                refreshDns()
            }
        }
    }

    fun setDayBlocked(domain: String, dayOfWeek: Int, blocked: Boolean) {
        viewModelScope.launch {
            val current = _schedules.value.firstOrNull { it.dayOfWeek == dayOfWeek }
                ?: SiteSchedule(domain = domain, dayOfWeek = dayOfWeek)
            siteRepository.upsertSchedule(current.copy(isBlocked = blocked))
            refreshDns()
        }
    }

    fun setDayTime(domain: String, dayOfWeek: Int, startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch {
            val current = _schedules.value.firstOrNull { it.dayOfWeek == dayOfWeek }
                ?: SiteSchedule(domain = domain, dayOfWeek = dayOfWeek)
            siteRepository.upsertSchedule(
                current.copy(
                    isBlocked = true,
                    startTimeMinutes = startMinutes.coerceIn(0, 1439),
                    endTimeMinutes = endMinutes.coerceIn(0, 1439)
                )
            )
            refreshDns()
        }
    }

    fun deleteSite(domain: String) {
        viewModelScope.launch {
            siteRepository.deleteSite(domain)
            refreshDns()
        }
    }

    private fun refreshDns() {
        context.sendBroadcast(
            Intent(Constants.ACTION_REFRESH_DOMAIN_TRIE).setPackage(context.packageName)
        )
    }
}

private fun formatMinutes(minutes: Int): String {
    val safe = minutes.coerceIn(0, 1439)
    return String.format(Locale.getDefault(), "%02d:%02d", safe / 60, safe % 60)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteDetailScreen(
    navController: NavController,
    domain: String,
    viewModel: SiteDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(domain) { viewModel.observe(domain) }

    val site by viewModel.site.collectAsStateWithLifecycle()
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val attempts by viewModel.todayAttempts.collectAsStateWithLifecycle()

    var showDeleteConfirm by remember { mutableStateOf(false) }
    val blockedToday = attempts.count { it.wasBlocked }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(domain, fontWeight = FontWeight.Medium) },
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
            contentPadding = PaddingValues(16.dp),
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
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = BrandColors.Green
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(domain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (site?.blockSubdomains != false) {
                                    "Bloqueia subdomínios também"
                                } else {
                                    "Apenas este domínio"
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (blockedToday > 0) {
                                    "$blockedToday acesso(s) bloqueado(s) hoje"
                                } else {
                                    "Nenhum acesso bloqueado hoje"
                                },
                                fontSize = 12.sp,
                                color = BrandColors.Green
                            )
                        }
                        Switch(
                            checked = site?.isEnabled ?: false,
                            onCheckedChange = { viewModel.setEnabled(domain, it) }
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Horários de bloqueio",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Desligue um dia para liberar o site naquele dia. Toque no horário para mudar o período.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SiteScheduleRows(
                            schedules = schedules,
                            onToggle = { day, blocked -> viewModel.setDayBlocked(domain, day, blocked) },
                            onEditTime = { day, start, end -> viewModel.setDayTime(domain, day, start, end) }
                        )
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Excluir site")
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Excluir $domain?") },
            text = { Text("O site deixará de ser bloqueado e todo o histórico dele será removido.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteSite(domain)
                    navController.popBackStack()
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteScheduleScreen(
    navController: NavController,
    domain: String,
    viewModel: SiteDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(domain) { viewModel.observe(domain) }
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Programação: $domain", fontWeight = FontWeight.Medium) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                text = "Toque no horário para mudar o período de bloqueio.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            SiteScheduleRows(
                schedules = schedules,
                onToggle = { day, blocked -> viewModel.setDayBlocked(domain, day, blocked) },
                onEditTime = { day, start, end -> viewModel.setDayTime(domain, day, start, end) }
            )
        }
    }
}

@Composable
private fun SiteScheduleRows(
    schedules: List<SiteSchedule>,
    onToggle: (dayOfWeek: Int, blocked: Boolean) -> Unit,
    onEditTime: (dayOfWeek: Int, startMinutes: Int, endMinutes: Int) -> Unit
) {
    val context = LocalContext.current

    Column {
        Constants.DAYS_OF_WEEK.forEachIndexed { index, day ->
            val schedule = schedules.firstOrNull { it.dayOfWeek == day }
            val blocked = schedule?.isBlocked ?: true

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Constants.DAY_NAMES[day] ?: "",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        pickTime(context, schedule?.startTimeMinutes ?: 0) { start ->
                            pickTime(context, schedule?.endTimeMinutes ?: 1439) { end ->
                                onEditTime(day, start, end)
                            }
                        }
                    },
                    enabled = blocked
                ) {
                    Text(
                        text = when {
                            !blocked -> "Liberado"
                            schedule == null || schedule.isAllDay -> "Todo o dia"
                            else -> "${formatMinutes(schedule.startTimeMinutes)} - ${formatMinutes(schedule.endTimeMinutes)}"
                        },
                        fontSize = 13.sp
                    )
                }
                Switch(
                    checked = blocked,
                    onCheckedChange = { onToggle(day, it) }
                )
            }
            if (index < Constants.DAYS_OF_WEEK.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
    }
}

private fun pickTime(context: Context, initialMinutes: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onPicked(hour * 60 + minute) },
        initialMinutes / 60,
        initialMinutes % 60,
        true
    ).show()
}
