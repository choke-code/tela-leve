package com.screentime.app

import androidx.compose.material3.MaterialTheme
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.isScrollable
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.foundation.layout.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentime.core.common.Constants
import com.screentime.core.common.canDrawOverlays
import com.screentime.core.common.isBatteryOptimizationIgnored
import com.screentime.core.common.isUsageStatsPermissionGranted
import com.screentime.core.ui.theme.BrandColors
import com.screentime.core.ui.theme.ScreenTimeTheme
import com.screentime.core.ui.component.SectionHeader
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    viewModel: MainViewModel,
    onComplete: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    // Observe StateFlows properly - collectAsStateWithLifecycle returns State<T> that triggers recomposition
    val usageGranted by viewModel.usageAccessGranted.collectAsStateWithLifecycle(lifecycleOwner)
    val overlayGranted by viewModel.overlayGranted.collectAsStateWithLifecycle(lifecycleOwner)
    val batteryOptimized by viewModel.batteryOptimized.collectAsStateWithLifecycle(lifecycleOwner)
    val notificationsGranted by viewModel.notificationsGranted.collectAsStateWithLifecycle(lifecycleOwner)

    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val allGranted = usageGranted && overlayGranted && !batteryOptimized && notificationsGranted

    // Auto-refresh permissions when this screen becomes visible (e.g., returning from Settings)
    androidx.compose.runtime.LaunchedEffect(true) {
        viewModel.refreshPermissions()
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // VectorDrawable (nao o adaptive-icon do mipmap, que crasha no
            // painterResource do Compose).
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.ic_splash_animated),
                contentDescription = null,
                modifier = Modifier.size(80.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(24.dp))
            Text(
                text = "Configuração Inicial",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(8.dp))
            Text(
                text = "Para funcionar corretamente, o app precisa de algumas permissões. Toque em cada uma para conceder.",
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(32.dp))

        // Permission Cards
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PermissionCard(
                icon = Icons.Filled.Visibility,
                title = "Acesso aos dados de uso",
                description = "Necessário para monitorar tempo de uso dos apps",
                granted = usageGranted,
                onClick = { viewModel.openUsageAccessSettings() }
            )

            PermissionCard(
                icon = Icons.Filled.Layers,
                title = "Exibir sobre outros apps",
                description = "Necessário para mostrar tela de bloqueio quando limite atingido",
                granted = overlayGranted,
                onClick = { viewModel.openOverlaySettings() }
            )

            PermissionCard(
                icon = Icons.Filled.BatteryAlert,
                title = "Ignorar otimização de bateria",
                description = "Necessário para monitorar em segundo plano (Samsung: 'Apps que nunca dormem')",
                granted = !batteryOptimized,
                onClick = { viewModel.openSamsungNeverSleepingSettings() },
                isWarning = true
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionCard(
                    icon = Icons.Filled.Notifications,
                    title = "Notificações",
                    description = "Para alertas quando limites forem atingidos",
                    granted = notificationsGranted,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(
                                android.Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            viewModel.openNotificationSettings()
                        }
                    }
                )
            }
        }

        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(32.dp))

        // Continue button
        Button(
            onClick = {
                if (allGranted) {
                    viewModel.completeFirstRun()
                    onComplete()
                } else {
                    viewModel.refreshPermissions()
                }
            },
            enabled = allGranted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(56.dp)
        ) {
            Text(
                text = if (allGranted) "Continuar" else "Conceda todas as permissões acima",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(16.dp))

        Text(
            text = "Todas as permissões são locais. Seus dados nunca saem do dispositivo.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}

@Composable
fun PermissionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit,
    isWarning: Boolean = false
) {
    val colors = MaterialTheme.colorScheme

    // onClick is only valid when not granted
    val effectiveOnClick: () -> Unit = if (granted) ({}) else onClick

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (granted) MaterialTheme.colorScheme.surface.copy(alpha = 0.1f)
                else if (isWarning) MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                else colors.surfaceVariant
        ),
        onClick = effectiveOnClick
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon container
            Box(
                modifier = Modifier.size(48.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(
                        if (granted) MaterialTheme.colorScheme.surface.copy(alpha = 0.2f)
                            else if (isWarning) MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                            else colors.outlineVariant
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.onSurface
                        else if (isWarning) MaterialTheme.colorScheme.error
                        else colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .align(Alignment.Center)
                )
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(16.dp))

            // Text content
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    fontSize = 14.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 2
                )
            }

            // Status / Action
            if (granted) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Concedido",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (isWarning) "Crítico" else "Toque para conceder",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isWarning) MaterialTheme.colorScheme.error else colors.primary
                    )
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(4.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}