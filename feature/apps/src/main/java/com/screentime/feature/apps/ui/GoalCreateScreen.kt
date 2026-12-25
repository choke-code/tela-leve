package com.screentime.feature.apps.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.screentime.core.common.formatDuration
import com.screentime.core.domain.model.Goal
import com.screentime.core.ui.component.AppIcon
import com.screentime.core.ui.component.FilterChip
import com.screentime.core.ui.component.SectionHeader

private data class DurationOption(
    val days: Int,
    val title: String,
    val subtitle: String,
    val recommended: Boolean = false
)

private val durationOptions = listOf(
    DurationOption(
        days = Goal.DURATION_ONE_WEEK,
        title = "1 semana",
        subtitle = "7 dias • recomendada para testar",
        recommended = true
    ),
    DurationOption(
        days = Goal.DURATION_THREE_WEEKS,
        title = "3 semanas",
        subtitle = "21 dias • para criar constância"
    ),
    DurationOption(
        days = Goal.DURATION_ONE_MONTH,
        title = "1 mês",
        subtitle = "30 dias • compromisso mais longo"
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GoalCreateScreen(
    navController: NavController,
    viewModel: GoalsViewModel = hiltViewModel()
) {
    val pinLockEnabled by viewModel.pinLockEnabled.collectAsStateWithLifecycle()
    val allApps by viewModel.allApps.collectAsStateWithLifecycle()
    val activeGoalPackages by viewModel.activeGoalPackages.collectAsStateWithLifecycle()

    var durationDays by remember { mutableStateOf(Goal.RECOMMENDED_DURATION_DAYS) }
    var hoursText by remember { mutableStateOf("2") }
    var minutesText by remember { mutableStateOf("0") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var query by remember { mutableStateOf("") }
    var weekUsage by remember { mutableStateOf(0L) }

    val hours = hoursText.toIntOrNull()?.coerceIn(0, 99) ?: 0
    val minutes = minutesText.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val weeklyMinutes = hours * 60 + minutes
    val weeklyMillis = weeklyMinutes * 60_000L

    LaunchedEffect(selected) {
        weekUsage = viewModel.currentWeekUsage(selected.toList())
    }

    val visibleApps = remember(allApps, query) {
        allApps
            .filter {
                query.isBlank() ||
                    it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
            .sortedBy { it.label.lowercase() }
    }

    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("Nova meta", style = MaterialTheme.typography.titleLargeEmphasized)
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
            item {
                Text(
                    text = "Durante a meta, o tempo dos apps escolhidos é somado e bloqueado ao atingir o limite de cada semana. " +
                        "Encerrar antes do prazo ou mexer nos limites desses apps exige PIN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            item { SectionHeader(title = "Duração") }
            items(durationOptions) { option ->
                val isSelected = durationDays == option.days
                SurfaceSelectable(
                    selected = isSelected,
                    onClick = { durationDays = option.days }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                            )
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f)
                                else colors.onSurfaceVariant
                            )
                        }
                        RadioButton(selected = isSelected, onClick = null)
                    }
                }
            }

            item { SectionHeader(title = "Limite semanal", subtitle = "Somando todos os apps da meta. Zera todo domingo.") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = hoursText,
                            onValueChange = { new ->
                                if (new.length <= 2 && new.all { it.isDigit() }) hoursText = new
                            },
                            label = { Text("Horas") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minutesText,
                            onValueChange = { new ->
                                if (new.length <= 2 && new.all { it.isDigit() }) minutesText = new
                            },
                            label = { Text("Minutos") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(60, 120, 180, 300, 600).forEach { preset ->
                            FilterChip(
                                text = if (preset < 60) "${preset}min" else "${preset / 60}h",
                                selected = weeklyMinutes == preset,
                                onClick = {
                                    hoursText = (preset / 60).toString()
                                    minutesText = (preset % 60).toString()
                                }
                            )
                        }
                    }
                    if (weeklyMinutes > 0) {
                        Text(
                            text = "Limite: ${weeklyMillis.formatDuration()} por semana",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = colors.onSurface
                        )
                    } else {
                        Text(
                            text = "Defina pelo menos 1 minuto por semana.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    }
                }
            }

            item { SectionHeader(title = "Apps da meta", subtitle = "Escolha um ou mais apps") }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar app") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(visibleApps, key = { it.packageName }) { app ->
                val inOtherGoal = activeGoalPackages.contains(app.packageName)
                val checked = selected.contains(app.packageName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable(enabled = !inOtherGoal) {
                            selected = if (checked) selected - app.packageName else selected + app.packageName
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(packageName = app.packageName, size = 38.dp, cornerRadius = 12.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = if (inOtherGoal) colors.onSurfaceVariant else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (inOtherGoal) {
                            Text(
                                text = "Já está em uma meta ativa",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    Checkbox(
                        checked = checked,
                        enabled = !inOtherGoal,
                        onCheckedChange = { nowChecked ->
                            if (!inOtherGoal) {
                                selected = if (nowChecked) selected + app.packageName
                                else selected - app.packageName
                            }
                        }
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selected.isNotEmpty()) {
                        Text(
                            text = "${selected.size} app(s) selecionado(s)" +
                                if (weekUsage > 0) {
                                    " • já usaram ${weekUsage.formatDuration()} nesta semana"
                                } else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (selected.isNotEmpty() && weeklyMinutes > 0 && weekUsage >= weeklyMillis) {
                        Text(
                            text = "Nesta semana esses apps já somam ${weekUsage.formatDuration()}: a meta bloqueia na hora.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.error
                        )
                    }
                    if (!pinLockEnabled) {
                        Text(
                            text = "Ative o PIN na tela Metas para criar uma meta.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.error
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            viewModel.createGoal(
                                packages = selected.toList(),
                                weeklyLimitMillis = weeklyMillis,
                                durationDays = durationDays
                            ) { navController.popBackStack() }
                        },
                        enabled = pinLockEnabled && selected.isNotEmpty() && weeklyMinutes > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = MaterialShapes.Pill.toShape()
                    ) {
                        Text("Criar meta", style = MaterialTheme.typography.titleSmallEmphasized)
                    }
                }
            }
        }
    }
}

@Composable
private fun SurfaceSelectable(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primaryContainer else colors.surfaceContainerLowest
        )
    ) {
        content()
    }
}
