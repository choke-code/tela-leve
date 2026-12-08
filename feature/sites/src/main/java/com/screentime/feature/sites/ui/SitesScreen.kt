package com.screentime.feature.sites.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.LeveHeader
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.component.NoticeCard
import com.screentime.core.ui.component.StatusPill
import com.screentime.core.ui.component.TonalIcon
import com.screentime.core.ui.theme.BrandColors
import com.screentime.feature.sites.service.DnsVpnService

@Composable
fun SitesScreen(
    navController: androidx.navigation.NavController,
    viewModel: SitesViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val sitesWithData by viewModel.sitesWithData.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val showOnlyEnabled by viewModel.showOnlyEnabled.collectAsStateWithLifecycle()
    val vpnActive by DnsVpnService.vpnStatus.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()

    var showAddDialog by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    var presetSearchQuery by remember { mutableStateOf("") }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            DnsVpnService.start(context)
        }
    }

    fun requestVpn() {
        val intent = DnsVpnService.prepareIntent(context)
        if (intent != null) {
            vpnPermissionLauncher.launch(intent)
        } else {
            DnsVpnService.start(context)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            LeveHeader(
                title = "Sites",
                subtitle = "Bloqueio por DNS local, sem sair do aparelho",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            text = if (vpnActive) "VPN ativa" else "VPN parada",
                            color = if (vpnActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        CircleAction(
                            icon = Icons.Filled.Add,
                            description = "Adicionar site",
                            onClick = { showAddDialog = true }
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!vpnActive) {
                    NoticeCard(
                        icon = Icons.Filled.Security,
                        title = "VPN inativa",
                        message = "O bloqueio de sites precisa da VPN local ligada.",
                        tint = MaterialTheme.colorScheme.secondary,
                        actionText = "Ativar",
                        onAction = { requestVpn() }
                    )
                }

                TextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Buscar dominio",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Limpar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary
                    )
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StyledChip(
                        text = "Apenas ativos",
                        selected = showOnlyEnabled,
                        icon = if (showOnlyEnabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        onClick = { viewModel.setShowOnlyEnabled(!showOnlyEnabled) }
                    )
                    StyledChip(
                        text = "Sugestoes",
                        selected = false,
                        icon = Icons.Filled.Language,
                        onClick = { showPresetPicker = true }
                    )
                }

                if (searchQuery.isBlank() && sitesWithData.isEmpty()) {
                    PresetCategoryChips(
                        selectedCategory = selectedCategory,
                        onCategoryClick = { category ->
                            viewModel.setSelectedCategory(
                                if (selectedCategory == category) null else category
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (isLoading) {
                LoadingIndicator("Carregando sites...")
            } else if (sitesWithData.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Web,
                    title = if (searchQuery.isNotBlank()) "Nenhum site encontrado" else "Nenhum site bloqueado",
                    message = if (searchQuery.isNotBlank()) {
                        "Tente outra busca."
                    } else if (selectedCategory != null) {
                        "Nada desta categoria adicionado ainda. Use as sugestoes."
                    } else {
                        "Toque em + para adicionar, ou explore as sugestoes por categoria."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp)
                ) {
                    items(sitesWithData, key = { it.site.domain }) { siteData ->
                        SiteCard(
                            siteData = siteData,
                            onClick = {
                                viewModel.selectSite(siteData.site)
                                navController.navigate("site_detail/${siteData.site.domain}")
                            },
                            onToggle = { enabled ->
                                viewModel.toggleSiteEnabled(siteData.site.domain, enabled)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSiteDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { domain, blockSub ->
                viewModel.addSite(domain, blockSub)
                showAddDialog = false
            }
        )
    }

    if (showPresetPicker) {
        PresetPickerDialog(
            onDismiss = { showPresetPicker = false; presetSearchQuery = "" },
            onAdd = { domain, blockSub ->
                viewModel.addSite(domain, blockSub)
                showPresetPicker = false
                presetSearchQuery = ""
            },
            searchQuery = presetSearchQuery,
            onSearchChange = { presetSearchQuery = it }
        )
    }
}

@Composable
private fun CircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StyledChip(
    text: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(text, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}

@Composable
fun SiteCard(
    siteData: SitesViewModel.SiteWithData,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val site = siteData.site
    val isActive = siteData.isActiveToday
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        color = if (site.isEnabled) colors.surfaceContainerLowest
        else colors.surfaceContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TonalIcon(
                icon = Icons.Filled.Language,
                tint = if (site.isEnabled) colors.primary else colors.onSurfaceVariant,
                size = 42.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = site.domain,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (site.isEnabled) colors.onSurface
                        else colors.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (site.blockSubdomains) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "sub",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.1f))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                val sched = siteData.todaySchedule
                Text(
                    text = when {
                        !site.isEnabled -> "Desativado"
                        sched != null -> "Ativo hoje: ${sched.formattedTimeRange}"
                        else -> "Sempre ativo"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        !site.isEnabled -> colors.onSurfaceVariant.copy(alpha = 0.7f)
                        sched != null && isActive -> colors.primary
                        else -> colors.onSurfaceVariant
                    }
                )
                if (siteData.blockedToday > 0 || siteData.allowedToday > 0) {
                    Text(
                        text = "Hoje: ${siteData.blockedToday} bloqueados · ${siteData.allowedToday} permitidos",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = site.isEnabled, onCheckedChange = onToggle)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetCategoryChips(
    selectedCategory: String?,
    onCategoryClick: (String) -> Unit
) {
    val categories = SitePresets.CATEGORIES

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Sugestoes por categoria",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat.name,
                    onClick = { onCategoryClick(cat.name) },
                    shape = CircleShape,
                    label = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(Color(cat.color), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cat.name.first().toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Text(cat.name, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(cat.color).copy(alpha = 0.18f),
                        selectedLabelColor = Color(cat.color),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetPickerDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Boolean) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit
) {
    val categories = SitePresets.CATEGORIES
    val filteredSites = remember(searchQuery) { SitePresets.search(searchQuery) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Sugestoes", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                TextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Buscar sugestao", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Limpar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchQuery.isNotBlank()) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filteredSites) { site ->
                            PresetSiteRow(site = site, onAdd = onAdd)
                        }
                        if (filteredSites.isEmpty()) {
                            item {
                                Text(
                                    text = "Nenhuma sugestao encontrada",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(categories) { cat ->
                            PresetCategorySection(category = cat, onAdd = onAdd)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = CircleShape) { Text("Fechar") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetCategorySection(
    category: SitePresets.PresetCategory,
    onAdd: (String, Boolean) -> Unit
) {
    val color = Color(category.color)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = color.copy(alpha = 0.07f)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(color, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category.name.first().toString(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(category.name, style = MaterialTheme.typography.titleSmall, color = color)
                }
                Text(
                    "${category.sites.size} sites",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            category.sites.forEach { site ->
                PresetSiteRow(site = site, onAdd = onAdd)
            }
        }
    }
}

@Composable
fun PresetSiteRow(
    site: SitePresets.PresetSite,
    onAdd: (String, Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(site.label, style = MaterialTheme.typography.titleSmall)
            Text(
                site.domain,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = { onAdd(site.domain, site.blockSubdomains) },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text("Adicionar", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun AddSiteDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Boolean) -> Unit
) {
    var domain by remember { mutableStateOf("") }
    var blockSubdomains by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text("Adicionar site", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TextField(
                    value = domain,
                    onValueChange = { domain = it },
                    placeholder = { Text("youtube.com") },
                    label = { Text("Dominio") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bloquear subdominios", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Inclui m., music. e outros",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(checked = blockSubdomains, onCheckedChange = { blockSubdomains = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(domain, blockSubdomains) },
                enabled = domain.isNotBlank(),
                shape = CircleShape
            ) { Text("Adicionar") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = CircleShape) { Text("Cancelar") }
        }
    )
}
