package com.screentime.feature.sites.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.core.domain.model.SiteSchedule
import com.screentime.core.domain.repository.SiteRepository
import com.screentime.core.ui.component.PinGuardHost
import com.screentime.core.ui.component.StatusPill
import com.screentime.core.ui.component.TonalIcon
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
    private val appLockManager: AppLockManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val pinGuard = PinGuard(appLockManager)
    val pinRequest: StateFlow<PinRequest?> = pinGuard.request

    suspend fun submitPin(pin: String): Boolean = pinGuard.verifyPin(pin)
    suspend fun submitDeviceCredential() = pinGuard.confirmWithDeviceCredential()
    fun cancelPinRequest() = pinGuard.cancel()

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
        if (enabled) {
            applyEnabled(domain, true)
        } else {
            viewModelScope.launch {
                pinGuard.runOrRequest(
                    title = "Desativar site",
                    message = "Confirme para desativar o bloqueio de $domain."
                ) { applyEnabled(domain, false) }
            }
        }
    }

    private fun applyEnabled(domain: String, enabled: Boolean) {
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
        if (blocked) {
            applyDayBlocked(domain, dayOfWeek, true)
        } else {
            viewModelScope.launch {
                pinGuard.runOrRequest(
                    title = "Liberar dia",
                    message = "Confirme para liberar $domain nesse dia da semana."
                ) { applyDayBlocked(domain, dayOfWeek, false) }
            }
        }
    }

    private fun applyDayBlocked(domain: String, dayOfWeek: Int, blocked: Boolean) {
        viewModelScope.launch {
            val current = _schedules.value.firstOrNull { it.dayOfWeek == dayOfWeek }
                ?: SiteSchedule(domain = domain, dayOfWeek = dayOfWeek)
            siteRepository.upsertSchedule(current.copy(isBlocked = blocked))
            refreshDns()
        }
    }

    fun setDayTime(domain: String, dayOfWeek: Int, startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Alterar horário",
                message = "Confirme para alterar o horário de bloqueio de $domain."
            ) { applyDayTime(domain, dayOfWeek, startMinutes, endMinutes) }
        }
    }

    private fun applyDayTime(domain: String, dayOfWeek: Int, startMinutes: Int, endMinutes: Int) {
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

    fun deleteSite(domain: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Excluir site",
                message = "Confirme para excluir $domain da lista de bloqueio."
            ) {
                viewModelScope.launch {
                    siteRepository.deleteSite(domain)
                    refreshDns()
                    onDone()
                }
            }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    var showDeleteConfirm by remember { mutableStateOf(false) }
    val blockedToday = attempts.count { it.wasBlocked }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1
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
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary)))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(MaterialShapes.Cookie9Sided.toShape())
                                .background(colors.primaryFixed),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = colors.onPrimaryFixed,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = domain,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = colors.onPrimary,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    text = if (site?.blockSubdomains != false) {
                                        "Com subdomínios"
                                    } else {
                                        "Só este domínio"
                                    },
                                    color = colors.onPrimary
                                )
                                StatusPill(
                                    text = if (blockedToday > 0) {
                                        "$blockedToday bloqueio(s) hoje"
                                    } else {
                                        "Sem bloqueios hoje"
                                    },
                                    color = colors.onPrimary
                                )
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TonalIcon(
                            icon = Icons.Filled.Language,
                            tint = colors.primary,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bloquear este site",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = colors.onSurface
                            )
                            Text(
                                text = if (site?.isEnabled == true) "Ativo agora" else "Desativado",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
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
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Horários de bloqueio",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = colors.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Desligue um dia para liberar o site naquele dia. Toque no horário para mudar o período.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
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
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialShapes.Pill.toShape()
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
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text("Excluir $domain?", style = MaterialTheme.typography.titleLargeEmphasized) },
            text = { Text("O site deixará de ser bloqueado e todo o histórico dele será removido.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteSite(domain) { navController.popBackStack() }
                }) { Text("Excluir", style = MaterialTheme.typography.labelLargeEmphasized) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SiteScheduleScreen(
    navController: NavController,
    domain: String,
    viewModel: SiteDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(domain) { viewModel.observe(domain) }
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Programação: $domain",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
        ) {
            Text(
                text = "Toque no horário para mudar o período de bloqueio.",
                style = MaterialTheme.typography.bodySmall,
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
private fun SiteScheduleRows(
    schedules: List<SiteSchedule>,
    onToggle: (dayOfWeek: Int, blocked: Boolean) -> Unit,
    onEditTime: (dayOfWeek: Int, startMinutes: Int, endMinutes: Int) -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    Column {
        Constants.DAYS_OF_WEEK.forEachIndexed { index, day ->
            val schedule = schedules.firstOrNull { it.dayOfWeek == day }
            val blocked = schedule?.isBlocked ?: true

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Constants.DAY_NAMES[day] ?: "",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = if (blocked) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = MaterialShapes.Pill.toShape(),
                    color = if (blocked) colors.primaryContainer else colors.surfaceContainerHigh,
                    modifier = Modifier.clip(MaterialShapes.Pill.toShape())
                ) {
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
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = if (blocked) colors.onPrimaryContainer else colors.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = blocked,
                    onCheckedChange = { onToggle(day, it) }
                )
            }
            if (index < Constants.DAYS_OF_WEEK.lastIndex) {
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))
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
