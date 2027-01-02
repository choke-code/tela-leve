package com.screentime.feature.sites.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.PrivateDnsSwitcher
import com.screentime.core.common.isAnyVpnActive
import com.screentime.core.common.isPrivateDnsStrict
import com.screentime.core.common.openPrivateDnsSettings
import com.screentime.core.common.openVpnSettings
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.LeveHeader
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.component.NoticeCard
import com.screentime.core.ui.component.PinGuardHost
import com.screentime.core.ui.component.StatusPill
import com.screentime.core.ui.component.TonalIcon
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
    val vpnError by DnsVpnService.lastError.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val existingDomains by viewModel.existingDomains.collectAsStateWithLifecycle()
    val pinRequest by viewModel.pinRequest.collectAsStateWithLifecycle()

    var showAddDialog by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    var presetSearchQuery by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedDomains = remember { mutableStateListOf<String>() }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var pendingBulk by remember { mutableStateOf<BulkPresetAdd?>(null) }
    var showDnsConflict by remember { mutableStateOf(false) }
    var showOtherVpnDialog by remember { mutableStateOf(false) }
    var otherVpnActive by remember { mutableStateOf(context.isAnyVpnActive() && !vpnActive) }
    var banner by remember { mutableStateOf<String?>(null) }
    var lastBanner by remember { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    var privateDnsStrict by remember { mutableStateOf(context.isPrivateDnsStrict()) }
    var canAdjustPrivateDns by remember { mutableStateOf(PrivateDnsSwitcher.canChange(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                privateDnsStrict = context.isPrivateDnsStrict()
                canAdjustPrivateDns = PrivateDnsSwitcher.canChange(context)
                otherVpnActive = context.isAnyVpnActive() && !DnsVpnService.isVpnActive()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Detecta VPNs de outros apps (ex.: SocksLite), que disputam a VPN unica
    // do Android com o filtro por DNS do Tela Leve.
    LaunchedEffect(vpnActive) {
        otherVpnActive = context.isAnyVpnActive() && !DnsVpnService.isVpnActive()
    }
    LaunchedEffect(Unit) {
        while (true) {
            otherVpnActive = context.isAnyVpnActive() && !DnsVpnService.isVpnActive()
            kotlinx.coroutines.delay(2000)
        }
    }

    LaunchedEffect(banner) {
        if (banner != null) {
            lastBanner = banner!!
            kotlinx.coroutines.delay(2600)
            banner = null
        }
    }

    // Mantem a selecao coerente quando o filtro ou a busca mudam.
    LaunchedEffect(sitesWithData, selectionMode) {
        if (selectionMode) {
            selectedDomains.retainAll(sitesWithData.map { it.site.domain }.toSet())
        }
    }

    fun exitSelection() {
        selectionMode = false
        selectedDomains.clear()
    }

    fun toggleSelected(domain: String) {
        if (!selectedDomains.remove(domain)) selectedDomains.add(domain)
    }

    fun setSelectedEnabled(enabled: Boolean) {
        val domains = selectedDomains.toList()
        if (domains.isEmpty()) return
        viewModel.setSitesEnabled(domains, enabled) {
            banner = when {
                domains.size > 1 && enabled -> "${domains.size} sites ativados"
                domains.size > 1 -> "${domains.size} sites desativados"
                enabled -> "Site ativado"
                else -> "Site desativado"
            }
            exitSelection()
        }
    }

    val allSelected = sitesWithData.isNotEmpty() &&
        sitesWithData.all { it.site.domain in selectedDomains }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            if (context.isAnyVpnActive() && !DnsVpnService.isVpnActive()) {
                showOtherVpnDialog = true
            } else {
                DnsVpnService.start(context)
            }
        }
    }

    fun startVpnNow() {
        if (context.isAnyVpnActive() && !DnsVpnService.isVpnActive()) {
            showOtherVpnDialog = true
            return
        }
        val intent = DnsVpnService.prepareIntent(context)
        if (intent != null) {
            vpnPermissionLauncher.launch(intent)
        } else {
            DnsVpnService.start(context)
        }
    }

    /**
     * Com DNS privado fixo, o Android tenta falar com o servidor DoT dele por
     * dentro da rede da VPN e a resolucao pode parar por completo (aparece
     * "nao foi possivel acessar o servidor DNS privado"). Se o app tem
     * WRITE_SECURE_SETTINGS, o servico troca o DNS para Automatico ao ligar o
     * filtro e restaura ao desligar; sem a permissao, avisamos antes.
     */
    fun requestVpn() {
        if (otherVpnActive || (context.isAnyVpnActive() && !DnsVpnService.isVpnActive())) {
            showOtherVpnDialog = true
            return
        }
        if (privateDnsStrict && !canAdjustPrivateDns) {
            showDnsConflict = true
            return
        }
        startVpnNow()
    }

    val statusText = when {
        vpnActive -> "Filtro ligado"
        otherVpnActive -> "Outra VPN ativa"
        else -> "Filtro desligado"
    }
    val statusColor = when {
        vpnActive -> MaterialTheme.colorScheme.primary
        otherVpnActive -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                LeveHeader(
                    title = if (selectionMode) {
                        val n = selectedDomains.size
                        if (n == 0) "Selecionar" else "$n selecionado${if (n == 1) "" else "s"}"
                    } else {
                        "Sites"
                    },
                    subtitle = if (selectionMode) {
                        "Toque nos sites para marcar"
                    } else {
                        "Bloqueio nos navegadores e por DNS local"
                    },
                    trailing = {
                        if (selectionMode) {
                            CircleAction(
                                icon = Icons.Filled.Close,
                                description = "Sair da seleção",
                                onClick = { exitSelection() }
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    text = statusText,
                                    color = statusColor
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                CircleAction(
                                    icon = Icons.Filled.Add,
                                    description = "Adicionar site",
                                    onClick = { showAddDialog = true }
                                )
                            }
                        }
                    }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TonalIcon(
                                icon = Icons.Filled.Security,
                                tint = when {
                                    vpnActive -> MaterialTheme.colorScheme.primary
                                    otherVpnActive -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Filtro de sites por DNS",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = when {
                                        vpnActive -> "Ligado. Bloqueia seus sites por DNS neste aparelho."
                                        otherVpnActive -> "Outra VPN está ativa. O bloqueio por acessibilidade funciona sem o filtro."
                                        else -> "Desligado. O bloqueio por acessibilidade continua funcionando."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = vpnActive,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        requestVpn()
                                    } else {
                                        viewModel.disableDnsFilter {
                                            banner = "Filtro de sites desligado"
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (!vpnActive && vpnError != null) {
                        NoticeCard(
                            icon = Icons.Filled.Security,
                            title = "Não foi possível ativar o filtro",
                            message = vpnError ?: "",
                            tint = MaterialTheme.colorScheme.error,
                            actionText = "Tentar de novo",
                            onAction = { requestVpn() }
                        )
                    }

                    // Quando o app pode alterar o DNS privado, ele e ajustado
                    // automaticamente enquanto o filtro estiver ligado, entao
                    // nao mostramos os avisos de conflito. Sem a permissao, os
                    // avisos manuais continuam iguais.
                    if (privateDnsStrict && !canAdjustPrivateDns && vpnActive) {
                        NoticeCard(
                            icon = Icons.Filled.Dns,
                            title = "Conflito com o DNS privado",
                            message = "Seu DNS privado e o filtro de sites disputam a resolução e o aparelho pode ficar sem internet. Mude o DNS privado para Automático ou desligue o filtro de sites.",
                            tint = MaterialTheme.colorScheme.tertiary,
                            actionText = "Desligar filtro",
                            onAction = {
                                viewModel.disableDnsFilter {
                                    banner = "Filtro de sites desligado"
                                }
                            }
                        )
                    } else if (privateDnsStrict && !canAdjustPrivateDns) {
                        NoticeCard(
                            icon = Icons.Filled.Dns,
                            title = "DNS privado ativo",
                            message = "Ele já filtra os sites por conta própria. O filtro por DNS do app é opcional e pode conflitar; o bloqueio por acessibilidade funciona normalmente.",
                            tint = MaterialTheme.colorScheme.tertiary,
                            actionText = "Ver",
                            onAction = { context.openPrivateDnsSettings() }
                        )
                    }

                    TextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = {
                            Text(
                                text = "Buscar domínio",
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
                        shape = CircleShape,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            StyledChip(
                                text = "Apenas ativos",
                                selected = showOnlyEnabled,
                                icon = if (showOnlyEnabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                onClick = { viewModel.setShowOnlyEnabled(!showOnlyEnabled) }
                            )
                        }
                        item {
                            StyledChip(
                                text = "Sugestões",
                                selected = false,
                                icon = Icons.Filled.Language,
                                onClick = { showPresetPicker = true }
                            )
                        }
                        if (!selectionMode && sitesWithData.isNotEmpty()) {
                            item {
                                StyledChip(
                                    text = "Selecionar",
                                    selected = false,
                                    icon = Icons.Filled.Checklist,
                                    onClick = { selectionMode = true }
                                )
                            }
                        }
                    }

                    if (!selectionMode && searchQuery.isBlank()) {
                        PresetCategoryChips(
                            selectedCategory = selectedCategory,
                            onCategoryClick = { category ->
                                viewModel.setSelectedCategory(
                                    if (selectedCategory == category) null else category
                                )
                            }
                        )
                    }

                    AnimatedVisibility(visible = selectionMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectedDomains.size} de ${sitesWithData.size} selecionados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = {
                                if (allSelected) {
                                    selectedDomains.clear()
                                } else {
                                    selectedDomains.clear()
                                    selectedDomains.addAll(sitesWithData.map { it.site.domain })
                                }
                            }) {
                                Text(
                                    text = if (allSelected) "Limpar seleção" else "Selecionar todos",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(modifier = Modifier.weight(1f)) {
                    when {
                        isLoading -> LoadingIndicator("Carregando sites...")
                        sitesWithData.isEmpty() -> EmptyState(
                            modifier = Modifier.fillMaxSize(),
                            icon = Icons.Filled.Web,
                            title = if (searchQuery.isNotBlank()) "Nenhum site encontrado" else "Nenhum site bloqueado",
                            message = when {
                                searchQuery.isNotBlank() -> "Tente outra busca."
                                selectedCategory != null -> "Nada desta categoria adicionado ainda. Use as sugestões."
                                else -> "Toque em + para adicionar, ou explore as sugestões por categoria."
                            }
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp)
                        ) {
                            items(sitesWithData, key = { it.site.domain }) { siteData ->
                                SiteCard(
                                    siteData = siteData,
                                    selectionMode = selectionMode,
                                    selected = siteData.site.domain in selectedDomains,
                                    onClick = {
                                        if (selectionMode) {
                                            toggleSelected(siteData.site.domain)
                                        } else {
                                            viewModel.selectSite(siteData.site)
                                            navController.navigate("site_detail/${siteData.site.domain}")
                                        }
                                    },
                                    onLongClick = {
                                        if (!selectionMode) {
                                            selectionMode = true
                                            toggleSelected(siteData.site.domain)
                                        }
                                    },
                                    onToggle = { enabled ->
                                        viewModel.toggleSiteEnabled(siteData.site.domain, enabled)
                                    }
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = selectionMode) {
                    SelectionActionBar(
                        count = selectedDomains.size,
                        onEnable = { setSelectedEnabled(true) },
                        onDisable = { setSelectedEnabled(false) },
                        onRemove = { showRemoveConfirm = true }
                    )
                }
            }

            AnimatedVisibility(
                visible = banner != null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (selectionMode) 96.dp else 24.dp),
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 })
            ) {
                banner?.let { Banner(it) }
            }
        }
    }

    if (showAddDialog) {
        AddSiteDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { domain, blockSub ->
                val base = domain.trim().lowercase()
                    .removePrefix("http://")
                    .removePrefix("https://")
                    .removePrefix("www.")
                    .substringBefore('/')
                if (base in existingDomains) {
                    banner = "Esse site já está na lista"
                } else {
                    viewModel.addSite(domain, blockSub)
                    banner = "Site adicionado"
                }
                showAddDialog = false
            }
        )
    }

    if (showPresetPicker) {
        PresetPickerDialog(
            existingDomains = existingDomains,
            onDismiss = { showPresetPicker = false; presetSearchQuery = "" },
            onAdd = { domain, blockSub ->
                viewModel.addSite(domain, blockSub)
            },
            onAddMany = { title, sites ->
                pendingBulk = BulkPresetAdd(title, sites)
            },
            searchQuery = presetSearchQuery,
            onSearchChange = { presetSearchQuery = it }
        )
    }

    if (showDnsConflict) {
        AlertDialog(
            onDismissRequest = { showDnsConflict = false },
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                TonalIcon(
                    icon = Icons.Filled.Dns,
                    tint = MaterialTheme.colorScheme.tertiary,
                    size = 44.dp
                )
            },
            title = {
                Text(
                    "Seu DNS privado já filtra",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    "O Android usa primeiro o DNS privado do aparelho. Com os dois ligados, " +
                        "a internet pode parar de funcionar (\"não foi possível acessar o servidor DNS privado\").\n\n" +
                        "Para usar o filtro de sites por DNS do app, deixe o DNS privado em Automático. " +
                        "Para manter o seu DNS, deixe o filtro por DNS desligado — o bloqueio por " +
                        "acessibilidade, os limites e as estatísticas continuam funcionando."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDnsConflict = false
                        startVpnNow()
                    },
                    shape = CircleShape
                ) { Text("Ativar mesmo assim") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showDnsConflict = false
                        context.openPrivateDnsSettings()
                    },
                    shape = CircleShape
                ) { Text("Ajustar DNS") }
            }
        )
    }

    if (showOtherVpnDialog) {
        AlertDialog(
            onDismissRequest = { showOtherVpnDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                TonalIcon(
                    icon = Icons.Filled.Security,
                    tint = MaterialTheme.colorScheme.tertiary,
                    size = 44.dp
                )
            },
            title = {
                Text(
                    "Outra VPN ativa",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    "O Android permite apenas uma VPN por vez e outro app (como o SocksLite) " +
                        "está usando a VPN agora.\n\nO bloqueio de sites por acessibilidade continua " +
                        "funcionando sem ligar a VPN do app, inclusive com o SocksLite ativo. " +
                        "O filtro por DNS só pode ser ligado quando nenhuma outra VPN estiver ativa."
                )
            },
            confirmButton = {
                Button(
                    onClick = { showOtherVpnDialog = false },
                    shape = CircleShape
                ) { Text("Entendi") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showOtherVpnDialog = false
                        context.openVpnSettings()
                    },
                    shape = CircleShape
                ) { Text("Ajustes de VPN") }
            }
        )
    }

    if (showRemoveConfirm) {
        val count = selectedDomains.size
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                TonalIcon(
                    icon = Icons.Filled.Delete,
                    tint = MaterialTheme.colorScheme.error,
                    size = 44.dp
                )
            },
            title = {
                Text(
                    if (count == 1) "Remover 1 site?" else "Remover $count sites?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text("A lista de bloqueio e os horários desses sites serão apagados.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val domains = selectedDomains.toList()
                        showRemoveConfirm = false
                        viewModel.removeSites(domains) {
                            banner = if (count == 1) "Site removido" else "$count sites removidos"
                            exitSelection()
                        }
                    },
                    shape = CircleShape
                ) { Text("Remover") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRemoveConfirm = false }, shape = CircleShape) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingBulk?.let { bulk ->
        val remaining = bulk.sites.filter { it.domain !in existingDomains }
        AlertDialog(
            onDismissRequest = { pendingBulk = null },
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                TonalIcon(
                    icon = Icons.Filled.Block,
                    tint = MaterialTheme.colorScheme.primary,
                    size = 44.dp
                )
            },
            title = { Text(bulk.title, style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "${remaining.size} ${if (remaining.size == 1) "site será bloqueado" else "sites serão bloqueados"} agora. Dá para ajustar ou remover depois."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addSites(remaining.map { it.domain to it.blockSubdomains })
                        banner = if (remaining.size == 1) {
                            "Site adicionado"
                        } else {
                            "${remaining.size} sites adicionados"
                        }
                        pendingBulk = null
                    },
                    enabled = remaining.isNotEmpty(),
                    shape = CircleShape
                ) { Text("Adicionar") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingBulk = null }, shape = CircleShape) {
                    Text("Cancelar")
                }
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialShapes.Cookie9Sided.toShape(),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .size(48.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun StyledChip(
    text: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    com.screentime.core.ui.component.FilterChip(
        text = text,
        selected = selected,
        onClick = onClick,
        icon = icon
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SiteCard(
    siteData: SitesViewModel.SiteWithData,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggle: (Boolean) -> Unit
) {
    val site = siteData.site
    val isActive = siteData.isActiveToday
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.large,
        color = when {
            selected -> colors.primary.copy(alpha = 0.10f)
            site.isEnabled -> colors.surfaceContainerLowest
            else -> colors.surfaceContainer
        },
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = null
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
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
                        style = MaterialTheme.typography.titleSmallEmphasized,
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
                                .clip(MaterialShapes.Pill.toShape())
                                .background(colors.primary.copy(alpha = 0.1f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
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
            if (!selectionMode) {
                Switch(checked = site.isEnabled, onCheckedChange = onToggle)
            }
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
            text = "Sugestões por categoria",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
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
    existingDomains: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (String, Boolean) -> Unit,
    onAddMany: (String, List<SitePresets.PresetSite>) -> Unit,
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
                Text("Sugestões", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                TextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Buscar sugestão", style = MaterialTheme.typography.bodySmall) },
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
                    .height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchQuery.isNotBlank()) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filteredSites) { site ->
                            PresetSiteRow(
                                site = site,
                                added = site.domain in existingDomains,
                                onAdd = onAdd
                            )
                        }
                        if (filteredSites.isEmpty()) {
                            item {
                                Text(
                                    text = "Nenhuma sugestão encontrada",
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
                        item {
                            val allRemaining = SitePresets.ALL_SITES.count { it.domain !in existingDomains }
                            OutlinedButton(
                                onClick = {
                                    onAddMany("Adicionar todas as categorias?", SitePresets.ALL_SITES)
                                },
                                enabled = allRemaining > 0,
                                modifier = Modifier.fillMaxWidth(),
                                shape = CircleShape
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (allRemaining == 0) {
                                        "Tudo adicionado"
                                    } else {
                                        "Adicionar todas ($allRemaining)"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        items(categories) { cat ->
                            PresetCategorySection(
                                category = cat,
                                existingDomains = existingDomains,
                                onAdd = onAdd,
                                onAddMany = onAddMany
                            )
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
    existingDomains: Set<String>,
    onAdd: (String, Boolean) -> Unit,
    onAddMany: (String, List<SitePresets.PresetSite>) -> Unit
) {
    val color = Color(category.color)
    val remaining = category.sites.filter { it.domain !in existingDomains }
    val addedCount = category.sites.size - remaining.size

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
                    modifier = Modifier.weight(1f),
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
                    Column {
                        Text(category.name, style = MaterialTheme.typography.titleSmall, color = color)
                        Text(
                            text = if (addedCount == 0) {
                                "${category.sites.size} sites"
                            } else {
                                "$addedCount de ${category.sites.size} adicionados"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = { onAddMany("Adicionar ${category.name}?", category.sites) },
                    enabled = remaining.isNotEmpty()
                ) {
                    Text(
                        text = if (remaining.isEmpty()) "Adicionado" else "Adicionar todos",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            category.sites.forEach { site ->
                PresetSiteRow(
                    site = site,
                    added = site.domain in existingDomains,
                    onAdd = onAdd
                )
            }
        }
    }
}

@Composable
fun PresetSiteRow(
    site: SitePresets.PresetSite,
    added: Boolean,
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
        if (added) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Adicionado",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Button(
                onClick = { onAdd(site.domain, site.blockSubdomains) },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text("Adicionar", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Pedido de bloqueio em lote disparado pelas sugestoes. */
data class BulkPresetAdd(
    val title: String,
    val sites: List<SitePresets.PresetSite>
)

@Composable
private fun SelectionActionBar(
    count: Int,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onRemove: () -> Unit
) {
    val enabled = count > 0
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceContainerLowest,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BulkAction(
                icon = Icons.Filled.Check,
                label = "Ativar",
                tint = colors.primary,
                enabled = enabled,
                onClick = onEnable,
                modifier = Modifier.weight(1f)
            )
            BulkAction(
                icon = Icons.Filled.VisibilityOff,
                label = "Desativar",
                tint = colors.secondary,
                enabled = enabled,
                onClick = onDisable,
                modifier = Modifier.weight(1f)
            )
            BulkAction(
                icon = Icons.Filled.Delete,
                label = "Remover",
                tint = colors.error,
                enabled = enabled,
                onClick = onRemove,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BulkAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = tint.copy(alpha = if (enabled) 0.12f else 0.05f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) tint else tint.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) tint else tint.copy(alpha = 0.4f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Banner(text: String) {
    Surface(
        shape = MaterialShapes.Pill.toShape(),
        color = MaterialTheme.colorScheme.inverseSurface,
        shadowElevation = 6.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
        title = { Text("Adicionar site", style = MaterialTheme.typography.titleLargeEmphasized) },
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
                    shape = MaterialTheme.shapes.medium,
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
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Adicionar") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = MaterialShapes.Pill.toShape()) { Text("Cancelar") }
        }
    )
}
