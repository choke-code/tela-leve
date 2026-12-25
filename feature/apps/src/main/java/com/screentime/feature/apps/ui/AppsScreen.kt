package com.screentime.feature.apps.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.domain.model.AppInfo
import com.screentime.core.ui.component.AppCard
import com.screentime.core.ui.component.EmptyState
import com.screentime.core.ui.component.FilterChip
import com.screentime.core.ui.component.LeveHeader
import com.screentime.core.ui.component.LoadingIndicator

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
            val matchesSystemFilter = !filterSystemApps || !appUsage.isSystemApp
            matchesSearch && matchesSystemFilter
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            LeveHeader(
                title = "Apps",
                subtitle = if (isLoading) "Carregando apps..." else "${filteredApps.size} apps encontrados",
                trailing = {
                    GoalsShortcutButton(onClick = { navController.navigate("goals") })
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Buscar apps",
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
                                    contentDescription = "Limpar busca",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        text = "Ocultar apps do sistema",
                        selected = filterSystemApps,
                        onClick = { viewModel.setFilterSystemApps(!filterSystemApps) },
                        icon = if (filterSystemApps) Icons.Filled.VisibilityOff else Icons.Filled.Visibility
                    )
                }
            }

            if (isLoading) {
                LoadingIndicator("Carregando apps...")
            } else if (filteredApps.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.SearchOff,
                    title = if (searchQuery.isNotBlank()) "Nenhum app encontrado" else "Nenhum app instalado",
                    message = if (searchQuery.isNotBlank()) {
                        "Tente outra busca ou limpe o filtro."
                    } else {
                        "Apps com launcher aparecerao aqui."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)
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
