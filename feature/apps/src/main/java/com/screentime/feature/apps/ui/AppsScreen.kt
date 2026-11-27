package com.screentime.feature.apps.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.ui.component.AppCard
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.LoadingIndicator
import com.screentime.core.ui.theme.BrandColors

@Composable
fun AppsScreen(
    navController: androidx.navigation.NavController,
    viewModel: AppsViewModel = hiltViewModel()
) {
    val appsWithLimits by viewModel.appsWithLimits.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterSystemApps by viewModel.filterSystemApps.collectAsStateWithLifecycle()

    val filteredApps = remember(appsWithLimits, searchQuery, filterSystemApps) {
        appsWithLimits.filter { appUsage ->
            val label = appUsage.label
            val matchesSearch = searchQuery.isBlank() ||
                label.contains(searchQuery, ignoreCase = true) ||
                appUsage.usage.packageName.contains(searchQuery, ignoreCase = true)
            // "Ocultar apps do sistema" = mostrar apenas apps do usuario
            val matchesSystemFilter = !filterSystemApps || !appUsage.isSystemApp
            matchesSearch && matchesSystemFilter
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = { Text("Apps") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        label = { Text("Buscar apps...") },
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
                                        contentDescription = "Limpar busca",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        @OptIn(ExperimentalMaterial3Api::class)
                        androidx.compose.material3.FilterChip(
                            selected = filterSystemApps,
                            onClick = { viewModel.setFilterSystemApps(!filterSystemApps) },
                            label = { Text("Ocultar apps do sistema") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (filterSystemApps) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                selectedContainerColor = BrandColors.Green.copy(alpha = 0.2f),
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedLabelColor = BrandColors.Green
                            )
                        )
                    }
                }
            }

            if (isLoading) {
                LoadingIndicator("Carregando apps...")
            } else if (filteredApps.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.SearchOff,
                    title = if (searchQuery.isNotBlank()) "Nenhum app encontrado" else "Nenhum app instalado",
                    message = if (searchQuery.isNotBlank()) {
                        "Tente outra busca"
                    } else {
                        "Apps com launcher aparecerao aqui"
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    items(filteredApps, key = { it.usage.packageName }) { appUsage ->
                        AppCard(
                            packageName = appUsage.usage.packageName,
                            label = appUsage.label,
                            usageMillis = appUsage.usage.totalForegroundMillis,
                            limitMillis = appUsage.effectiveLimitMillis,
                            isBlocked = appUsage.isOverLimit,
                            onClick = {
                                viewModel.selectApp(
                                    appUsage.appInfo ?: AppInfo(
                                        packageName = appUsage.usage.packageName,
                                        label = appUsage.label,
                                        isSystemApp = false
                                    )
                                )
                                navController.navigate("app_detail/${appUsage.usage.packageName}")
                            }
                        )
                    }
                }
            }
        }
    }
}
