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

/** Input de limite diario de um app da meta. */
private data class LimitInput(
    val hours: String = "1",
    val minutes: String = "0"
) {
    val totalMinutes: Int
        get() = (hours.toIntOrNull()?.coerceIn(0, 99) ?: 0) * 60 +
            (minutes.toIntOrNull()?.coerceIn(0, 59) ?: 0)

    val millis: Long
        get() = totalMinutes * 60_000L
}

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
    var limitInputs by remember { mutableStateOf<Map<String, LimitInput>>(emptyMap()) }
    var query by remember { mutableStateOf("") }
    var todayUsage by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    val selected = limitInputs.keys
    LaunchedEffect(selected.toList()) {
        todayUsage = viewModel.currentTodayUsage(selected.toList())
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

    val labelsByPackage = remember(allApps) { allApps.associate { it.packageName to it.label } }
    val limitsValid = limitInputs.isNotEmpty() && limitInputs.values.all { it.millis > 0 }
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
                    text = "Durante a meta, cada app escolhido tem o seu próprio limite diário, que zera todo dia. " +
                        "O limite fica travado pelo período escolhido: encerrar antes do prazo ou mexer nos limites desses apps exige PIN.",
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

            item {
                SectionHeader(
                    title = "Apps da meta",
                    subtitle = "Escolha um ou mais apps e defina o limite diário de cada um"
                )
            }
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
                            limitInputs = if (checked) {
                                limitInputs - app.packageName
                            } else {
                                limitInputs + (app.packageName to LimitInput())
                            }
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
                                limitInputs = if (nowChecked) {
                                    limitInputs + (app.packageName to LimitInput())
                                } else {
                                    limitInputs - app.packageName
                                }
                            }
                        }
                    )
                }
            }

            if (limitInputs.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Limite diário por app",
                        subtitle = "Zera todo dia. Cada app tem o seu próprio limite."
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        limitInputs.forEach { (pkg, input) ->
                            val label = labelsByPackage[pkg] ?: pkg
                            val usedToday = todayUsage[pkg] ?: 0L
                            LimitInputRow(
                                packageName = pkg,
                                label = label,
                                input = input,
                                usedTodayMillis = usedToday,
                                onChange = { newInput ->
                                    limitInputs = limitInputs + (pkg to newInput)
                                }
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (limitInputs.isNotEmpty()) {
                        Text(
                            text = "${limitInputs.size} app(s) selecionado(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    val overNow = limitInputs.any { (pkg, input) ->
                        input.millis > 0 && (todayUsage[pkg] ?: 0L) >= input.millis
                    }
                    if (overNow) {
                        Text(
                            text = "Algum app selecionado já passou desse limite hoje: a meta bloqueia na hora.",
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
                                limitsMillis = limitInputs.mapValues { it.value.millis },
                                durationDays = durationDays
                            ) { navController.popBackStack() }
                        },
                        enabled = pinLockEnabled && limitsValid,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LimitInputRow(
    packageName: String,
    label: String,
    input: LimitInput,
    usedTodayMillis: Long,
    onChange: (LimitInput) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val millis = input.millis
    val blockedNow = millis > 0 && usedTodayMillis >= millis

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(packageName = packageName, size = 36.dp, cornerRadius = 11.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (blockedNow) {
                            "Hoje já usou ${usedTodayMillis.formatDuration()}: bloqueia na hora"
                        } else if (usedTodayMillis > 0) {
                            "Hoje já usou ${usedTodayMillis.formatDuration()}"
                        } else {
                            "Sem uso hoje"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (blockedNow) colors.error else colors.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = input.hours,
                    onValueChange = { new ->
                        if (new.length <= 2 && new.all { it.isDigit() }) {
                            onChange(input.copy(hours = new))
                        }
                    },
                    label = { Text("Horas") },
                    suffix = { Text("h") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = input.minutes,
                    onValueChange = { new ->
                        if (new.length <= 2 && new.all { it.isDigit() }) {
                            onChange(input.copy(minutes = new))
                        }
                    },
                    label = { Text("Minutos") },
                    suffix = { Text("min") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (millis > 0) {
                    "Limite diário: ${millis.formatDuration()}/dia"
                } else {
                    "Defina pelo menos 1 minuto por dia."
                },
                style = if (millis > 0) MaterialTheme.typography.labelMedium
                else MaterialTheme.typography.labelMedium,
                color = if (millis > 0) colors.onSurfaceVariant else colors.error
            )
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
