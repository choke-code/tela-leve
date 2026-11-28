package com.screentime.feature.sites.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SportsEsports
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.theme.BrandColors
import com.screentime.feature.sites.service.DnsVpnService
import java.util.Locale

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

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = { Text("Sites bloqueados", fontWeight = FontWeight.Medium) },
                actions = {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Indicador de status da VPN
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (vpnActive) BrandColors.Green else BrandColors.Accent)
                        )
                        Text(
                            text = if (vpnActive) "VPN ativa" else "VPN inativa",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )

            if (!vpnActive) {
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
                            Text("VPN inativa", fontWeight = FontWeight.Medium, color = BrandColors.Accent)
                            Text(
                                "O bloqueio de sites requer a VPN local ativa",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = { requestVpn() }) {
                            Text("Ativar")
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    label = { Text("Buscar dominio...") },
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
                    singleLine = true
                )

                // Chips de categoria para presets
                if (searchQuery.isBlank() && sitesWithData.isEmpty()) {
                    PresetCategoryChips(
                        selectedCategory = selectedCategory,
                        onCategoryClick = { category ->
                            if (selectedCategory == category) {
                                viewModel.setSelectedCategory(null)
                            } else {
                                viewModel.setSelectedCategory(category)
                            }
                        }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = showOnlyEnabled,
                        onClick = { viewModel.setShowOnlyEnabled(!showOnlyEnabled) },
                        label = { Text("Apenas ativos") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (showOnlyEnabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = null
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandColors.Green.copy(alpha = 0.2f)
                        )
                    )

                    Button(onClick = { showAddDialog = true }) {
                        Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Adicionar site")
                    }

                    if (sitesWithData.isEmpty() && searchQuery.isBlank()) {
                        OutlinedButton(onClick = { showPresetPicker = true }) {
                            Icon(Icons.Filled.Language, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sugestões")
                        }
                    }
                }
            }

            if (isLoading) {
                LoadingIndicator("Carregando...")
            } else if (sitesWithData.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Web,
                    title = if (searchQuery.isNotBlank()) "Nenhum site encontrado" else "Nenhum site bloqueado",
                    message = if (searchQuery.isNotBlank()) {
                        "Tente outra busca"
                    } else if (selectedCategory != null) {
                        "Nenhum site desta categoria adicionado ainda"
                    } else {
                        "Toque em 'Adicionar site' ou 'Sugestões' para começar"
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(16.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteCard(
    siteData: SitesViewModel.SiteWithData,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val site = siteData.site
    val isActive = siteData.isActiveToday
    val colors = MaterialTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (site.isEnabled) {
                if (isActive) BrandColors.Green.copy(alpha = 0.05f) else colors.surface
            } else {
                colors.surfaceVariant.copy(alpha = 0.5f)
            }
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = site.domain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (site.isEnabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.7f)
                    )

                    if (site.blockSubdomains) {
                        Text(
                            text = "subdomínios",
                            fontSize = 10.sp,
                            color = BrandColors.Green,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(BrandColors.Green.copy(alpha = 0.1f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                val sched = siteData.todaySchedule
                if (sched != null) {
                    Text(
                        text = "Ativo hoje: ${sched.formattedTimeRange}",
                        fontSize = 12.sp,
                        color = BrandColors.Green
                    )
                } else if (site.isEnabled) {
                    Text(
                        text = "Sempre ativo",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Desativado",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }

                if (siteData.blockedToday > 0 || siteData.allowedToday > 0) {
                    Text(
                        text = "Hoje: ${siteData.blockedToday} bloqueados, ${siteData.allowedToday} permitidos",
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }

            Switch(
                checked = site.isEnabled,
                onCheckedChange = onToggle
            )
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Categorias rápidas",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)
        ) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat.name,
                    onClick = { onCategoryClick(cat.name) },
                    label = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .background(Color(cat.color), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                // Ícone simples usando primeira letra
                                Text(
                                    text = cat.name.first().toString(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Text(cat.name, fontSize = 13.sp)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(cat.color).copy(alpha = 0.2f),
                        selectedLabelColor = Color(cat.color),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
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
    val filteredSites = remember(searchQuery) {
        SitePresets.search(searchQuery)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Adicionar site sugerido", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    label = { Text("Buscar sugestão...") },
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
                    singleLine = true
                )
            }
        },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchQuery.isNotBlank()) {
                    // Resultado da busca
                    androidx.compose.foundation.lazy.LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredSites) { site ->
                            PresetSiteRow(site = site, onAdd = onAdd)
                        }
                        if (filteredSites.isEmpty()) {
                            item {
                                Text(
                                    text = "Nenhuma sugestão encontrada",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Lista por categorias
                    androidx.compose.foundation.lazy.LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(categories) { cat ->
                            PresetCategorySection(category = cat, onAdd = onAdd)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Fechar") }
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.05f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                            .size(28.dp)
                            .background(color, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category.name.first().toString(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(category.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
                }
                Text("${category.sites.size} sites", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(category.sites) { site ->
                    PresetSiteRow(site = site, onAdd = onAdd)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetSiteRow(
    site: SitePresets.PresetSite,
    onAdd: (String, Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(site.label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(site.domain, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = { onAdd(site.domain, site.blockSubdomains) }) {
                Text("Adicionar")
            }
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
        title = { Text("Adicionar site", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Dominio (ex: youtube.com)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Bloquear subdomínios", modifier = Modifier.weight(1f))
                    Checkbox(checked = blockSubdomains, onCheckedChange = { blockSubdomains = it })
                }

                Text(
                    text = "Bloquear subdomínios inclui m.youtube.com, music.youtube.com e outros.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(domain, blockSubdomains) },
                enabled = domain.isNotBlank()
            ) { Text("Adicionar") }
        },
        dismissButton = {
            Button(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}