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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.screentime.core.ui.component.TonalIcon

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

private data class AreaModeOption(
    val mode: String,
    val title: String,
    val description: String
)

private val areaModeOptions = listOf(
    AreaModeOption(
        mode = Goal.MODE_SHARED,
        title = "Limite total da área",
        description = "Todos os apps da área dividem o mesmo tempo por dia. Ex.: 1h para todas as redes sociais."
    ),
    AreaModeOption(
        mode = Goal.MODE_PER_APP,
        title = "Cotas por app",
        description = "Defina o tempo de cada app dentro de um total. Ex.: 30 min no YouTube, 30 no TikTok."
    )
)

private val GoalArea.icon: ImageVector
    get() = when (this) {
        GoalArea.SOCIAL -> Icons.Filled.Groups
        GoalArea.GAMES -> Icons.Filled.SportsEsports
        GoalArea.VIDEO -> Icons.Filled.PlayCircle
    }

/** Input de limite diario (horas/minutos). */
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
    val appsByUsage by viewModel.appsByUsage.collectAsStateWithLifecycle()
    val activeGoalPackages by viewModel.activeGoalPackages.collectAsStateWithLifecycle()
    val areaApps by viewModel.areaApps.collectAsStateWithLifecycle()

    var durationDays by remember { mutableStateOf(Goal.RECOMMENDED_DURATION_DAYS) }
    var selectedArea by remember { mutableStateOf<GoalArea?>(null) }
    var areaInitializedFor by remember { mutableStateOf<GoalArea?>(null) }
    var areaMode by remember { mutableStateOf(Goal.MODE_SHARED) }
    var areaSelectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var areaLimitInput by remember { mutableStateOf(LimitInput()) }
    var areaQuotaInputs by remember { mutableStateOf<Map<String, LimitInput>>(emptyMap()) }

    var limitInputs by remember { mutableStateOf<Map<String, LimitInput>>(emptyMap()) }
    var query by remember { mutableStateOf("") }
    var todayUsage by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    val chooseArea: (GoalArea?) -> Unit = { area ->
        selectedArea = area
        areaInitializedFor = null
        areaSelectedPackages = emptySet()
        areaQuotaInputs = emptyMap()
        areaLimitInput = LimitInput()
    }

    // Ao escolher uma area, seleciona todos os apps detectados que ainda nao
    // estao em outra meta ativa. Se algum deles entrar em outra meta depois,
    // remove da selecao.
    LaunchedEffect(selectedArea, areaApps, activeGoalPackages) {
        val area = selectedArea ?: return@LaunchedEffect
        if (areaInitializedFor != area) {
            // Espera os apps da area chegarem (estado inicial pode ser vazio).
            val detected = areaApps[area].orEmpty()
            if (detected.isEmpty()) return@LaunchedEffect
            val eligible = detected
                .map { it.packageName }
                .filter { it !in activeGoalPackages }
            areaSelectedPackages = eligible.toSet()
            areaQuotaInputs = eligible.associateWith { LimitInput() }
            areaInitializedFor = area
        } else {
            val blocked = areaSelectedPackages intersect activeGoalPackages
            if (blocked.isNotEmpty()) {
                areaSelectedPackages = areaSelectedPackages - blocked
                areaQuotaInputs = areaQuotaInputs - blocked
            }
        }
    }

    val areaList = selectedArea?.let { areaApps[it] }.orEmpty()
    val areaEligibleCount = areaList.count { it.packageName !in activeGoalPackages }
    val areaSelectedOrdered = areaList
        .map { it.packageName }
        .filter { it in areaSelectedPackages && it !in activeGoalPackages }

    val packagesForUsage = (if (selectedArea == null) limitInputs.keys.toList() else areaSelectedOrdered)
        .sorted()
    LaunchedEffect(selectedArea, packagesForUsage) {
        todayUsage = emptyMap()
        todayUsage = viewModel.currentTodayUsage(packagesForUsage)
    }

    val visibleApps = remember(appsByUsage, query) {
        appsByUsage.filter {
            query.isBlank() ||
                it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    val labelsByPackage = remember(appsByUsage) { appsByUsage.associate { it.packageName to it.label } }
    val manualLimitsValid = limitInputs.isNotEmpty() && limitInputs.values.all { it.millis > 0 }

    val areaLimitMillis = areaLimitInput.millis
    val areaDistributedMillis = areaSelectedOrdered.sumOf { pkg ->
        (areaQuotaInputs[pkg] ?: LimitInput()).millis
    }
    val areaSharedValid = areaSelectedOrdered.isNotEmpty() && areaLimitMillis > 0
    val areaPerAppValid = areaSelectedOrdered.isNotEmpty() &&
        areaLimitMillis > 0 &&
        areaSelectedOrdered.all { (areaQuotaInputs[it] ?: LimitInput()).millis > 0 } &&
        areaDistributedMillis <= areaLimitMillis
    val areaValid = if (areaMode == Goal.MODE_SHARED) areaSharedValid else areaPerAppValid
    val canCreate = pinLockEnabled && if (selectedArea == null) manualLimitsValid else areaValid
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
                    text = "Escolha uma área pronta (Redes sociais, Jogos ou Vídeos e streaming) ou monte sua própria " +
                        "lista de apps. Os limites são diários e zeram todo dia. O limite fica travado pelo período " +
                        "escolhido: encerrar antes do prazo ou mexer nos limites desses apps exige PIN.",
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
                    title = "Tipo de meta",
                    subtitle = "Use uma área pronta ou escolha os apps manualmente"
                )
            }
            items(GoalArea.entries.toList(), key = { "area_${it.id}" }) { area ->
                val isSelected = selectedArea == area
                val detected = areaApps[area].orEmpty().size
                SurfaceSelectable(
                    selected = isSelected,
                    onClick = { chooseArea(area) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TonalIcon(icon = area.icon, tint = colors.tertiary, size = 40.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = area.title,
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                            )
                            Text(
                                text = area.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f)
                                else colors.onSurfaceVariant
                            )
                            if (detected > 0) {
                                Text(
                                    text = "$detected app(s) detectado(s) neste celular",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f)
                                    else colors.onSurfaceVariant
                                )
                            }
                        }
                        RadioButton(selected = isSelected, onClick = null)
                    }
                }
            }
            item {
                val isSelected = selectedArea == null
                SurfaceSelectable(
                    selected = isSelected,
                    onClick = { chooseArea(null) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TonalIcon(icon = Icons.Filled.Apps, tint = colors.tertiary, size = 40.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Escolher apps manualmente",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                            )
                            Text(
                                text = "Monte sua própria lista de apps e defina um limite diário para cada um.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f)
                                else colors.onSurfaceVariant
                            )
                        }
                        RadioButton(selected = isSelected, onClick = null)
                    }
                }
            }

            if (selectedArea == null) {
                item {
                    SectionHeader(
                        title = "Apps da meta",
                        subtitle = "Mais usados primeiro. Escolha um ou mais apps e defina o limite diário de cada um"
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
                    val checked = limitInputs.containsKey(app.packageName)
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
            } else {
                item {
                    SectionHeader(
                        title = "Apps da área",
                        subtitle = "Detectados automaticamente. Desmarque os que não quer incluir."
                    )
                }
                if (areaEligibleCount == 0) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
                        ) {
                            Text(
                                text = if (areaList.isEmpty()) {
                                    "Nenhum app dessa área encontrado neste celular."
                                } else {
                                    "Os apps dessa área já estão em outra meta ativa."
                                },
                                modifier = Modifier.padding(14.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(areaList, key = { "area_app_${it.packageName}" }) { app ->
                        val inOtherGoal = activeGoalPackages.contains(app.packageName)
                        val checked = !inOtherGoal && areaSelectedPackages.contains(app.packageName)
                        val usedToday = todayUsage[app.packageName] ?: 0L
                        val toggle: (Boolean) -> Unit = { nowChecked ->
                            if (!inOtherGoal) {
                                if (nowChecked) {
                                    areaSelectedPackages = areaSelectedPackages + app.packageName
                                    areaQuotaInputs = areaQuotaInputs + (app.packageName to LimitInput())
                                } else {
                                    areaSelectedPackages = areaSelectedPackages - app.packageName
                                    areaQuotaInputs = areaQuotaInputs - app.packageName
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable(enabled = !inOtherGoal) { toggle(!checked) }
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
                                } else if (usedToday > 0) {
                                    Text(
                                        text = "Hoje: ${usedToday.formatDuration()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                            Checkbox(
                                checked = checked,
                                enabled = !inOtherGoal,
                                onCheckedChange = toggle
                            )
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Limite diário",
                        subtitle = "Zera todo dia. Escolha como dividir o tempo da área."
                    )
                }
                items(areaModeOptions, key = { "area_mode_${it.mode}" }) { option ->
                    val isSelected = areaMode == option.mode
                    SurfaceSelectable(
                        selected = isSelected,
                        onClick = { areaMode = option.mode }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                                )
                                Text(
                                    text = option.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.8f)
                                    else colors.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            RadioButton(selected = isSelected, onClick = null)
                        }
                    }
                }
                item {
                    val areaUsedToday = areaSelectedOrdered.sumOf { todayUsage[it] ?: 0L }
                    AreaLimitInputCard(
                        title = if (areaMode == Goal.MODE_SHARED) {
                            "Limite diário da área"
                        } else {
                            "Total por dia na área (teto)"
                        },
                        input = areaLimitInput,
                        usedTodayMillis = areaUsedToday,
                        selectedCount = areaSelectedOrdered.size,
                        onChange = { areaLimitInput = it }
                    )
                }

                if (areaMode == Goal.MODE_PER_APP) {
                    item {
                        SectionHeader(
                            title = "Cotas por app",
                            subtitle = "Tempo diário de cada app selecionado, dentro do total da área."
                        )
                    }
                    if (areaSelectedOrdered.isNotEmpty()) {
                        items(areaSelectedOrdered, key = { "quota_$it" }) { pkg ->
                            val input = areaQuotaInputs[pkg] ?: LimitInput()
                            val label = labelsByPackage[pkg]
                                ?: areaList.firstOrNull { it.packageName == pkg }?.label
                                ?: pkg
                            LimitInputRow(
                                packageName = pkg,
                                label = label,
                                input = input,
                                usedTodayMillis = todayUsage[pkg] ?: 0L,
                                onChange = { newInput ->
                                    areaQuotaInputs = areaQuotaInputs + (pkg to newInput)
                                }
                            )
                        }
                    }
                    item {
                        val budget = areaLimitInput.millis
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (budget <= 0) {
                                Text(
                                    text = "Defina o total por dia da área para distribuir as cotas.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error
                                )
                            } else {
                                val distributed = areaDistributedMillis
                                val overBudget = distributed > budget
                                Text(
                                    text = "Distribuído: ${distributed.formatDuration()} de ${budget.formatDuration()}" +
                                        if (overBudget) "" else " • Restam ${(budget - distributed).formatDuration()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (overBudget) colors.error else colors.onSurfaceVariant
                                )
                                if (overBudget) {
                                    Text(
                                        text = "As cotas passam do total da área. Reduza para caber em ${budget.formatDuration()}.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectedArea == null) {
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
                    } else {
                        if (areaEligibleCount == 0) {
                            Text(
                                text = "Escolha outra área ou use a opção de escolher apps manualmente.",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = if (areaMode == Goal.MODE_SHARED) {
                                    "${areaSelectedOrdered.size} app(s) da área selecionado(s)"
                                } else {
                                    "${areaSelectedOrdered.size} app(s) da área com cota individual"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            if (areaSelectedOrdered.isEmpty()) {
                                Text(
                                    text = "Selecione pelo menos um app da área.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant
                                )
                            } else if (areaMode == Goal.MODE_SHARED && areaLimitMillis <= 0) {
                                Text(
                                    text = "Defina o limite diário total da área.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error
                                )
                            }
                        }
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
                            val area = selectedArea
                            if (area == null) {
                                viewModel.createGoal(
                                    limitsMillis = limitInputs.mapValues { it.value.millis },
                                    durationDays = durationDays
                                ) { navController.popBackStack() }
                            } else if (areaMode == Goal.MODE_SHARED) {
                                viewModel.createGoal(
                                    limitsMillis = emptyMap(),
                                    durationDays = durationDays,
                                    areaId = area.id,
                                    areaName = area.title,
                                    mode = Goal.MODE_SHARED,
                                    areaLimitMillis = areaLimitInput.millis,
                                    areaPackages = areaSelectedOrdered
                                ) { navController.popBackStack() }
                            } else {
                                viewModel.createGoal(
                                    limitsMillis = areaSelectedOrdered.associateWith { pkg ->
                                        (areaQuotaInputs[pkg] ?: LimitInput()).millis
                                    },
                                    durationDays = durationDays,
                                    areaId = area.id,
                                    areaName = area.title,
                                    mode = Goal.MODE_PER_APP,
                                    areaLimitMillis = areaLimitInput.millis,
                                    areaPackages = emptyList()
                                ) { navController.popBackStack() }
                            }
                        },
                        enabled = canCreate,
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
private fun HoursMinutesFields(
    input: LimitInput,
    onChange: (LimitInput) -> Unit
) {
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
}

/** Card do total diario da area (limite compartilhado ou teto das cotas). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AreaLimitInputCard(
    title: String,
    input: LimitInput,
    usedTodayMillis: Long,
    selectedCount: Int,
    onChange: (LimitInput) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val millis = input.millis
    val overToday = millis > 0 && usedTodayMillis >= millis

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface
            )
            Text(
                text = when {
                    selectedCount == 0 -> "Selecione apps da área para ver o uso de hoje."
                    usedTodayMillis > 0 -> "Hoje na área: ${usedTodayMillis.formatDuration()} (apps selecionados)"
                    else -> "Sem uso hoje nos apps selecionados."
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (overToday) colors.error else colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            HoursMinutesFields(input = input, onChange = onChange)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (millis > 0) {
                    "Total da área: ${millis.formatDuration()}/dia"
                } else {
                    "Defina pelo menos 1 minuto por dia."
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (millis > 0) colors.onSurfaceVariant else colors.error
            )
            if (overToday) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "A área já passou desse limite hoje: bloqueia na hora.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.error
                )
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
            HoursMinutesFields(input = input, onChange = onChange)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (millis > 0) {
                    "Limite diário: ${millis.formatDuration()}/dia"
                } else {
                    "Defina pelo menos 1 minuto por dia."
                },
                style = MaterialTheme.typography.labelMedium,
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
