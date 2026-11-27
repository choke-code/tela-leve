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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Language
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

    var showAddDialog by remember { mutableStateOf(false) }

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
                    Box(
                        modifier = Modifier
                            .padding(16.dp)
                            .size(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (vpnActive) BrandColors.Green else BrandColors.Accent)
                    )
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
                }
            }

            if (isLoading) {
                LoadingIndicator("Carregando...")
            } else if (sitesWithData.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Web,
                    title = if (searchQuery.isNotBlank()) "Nenhum site encontrado" else "Nenhum site bloqueado",
                    message = if (searchQuery.isNotBlank()) "Tente outra busca" else "Toque em 'Adicionar site' para comecar"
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
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
                            text = "subdominios",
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
                    Text("Bloquear subdominios", modifier = Modifier.weight(1f))
                    Checkbox(checked = blockSubdomains, onCheckedChange = { blockSubdomains = it })
                }

                Text(
                    text = "Bloquear subdominios inclui m.youtube.com, music.youtube.com e outros.",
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
