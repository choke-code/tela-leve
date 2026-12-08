package com.screentime.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.ui.component.TonalIcon
import com.screentime.core.ui.theme.LeveMotion

/**
 * Configuracao inicial.
 *
 * Layout: conteudo rolavel (LazyColumn) + CTA fixo no rodape (Scaffold
 * bottomBar). Isso garante que o botao "Comecar" fique sempre visivel e
 * clicavel em telas pequenas (ex.: Galaxy A17), mesmo com notch e barra
 * de navegacao -- o conteudo rola por tras do rodape.
 */
@Composable
fun OnboardingScreen(
    viewModel: MainViewModel,
    onComplete: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val usageGranted by viewModel.usageAccessGranted.collectAsStateWithLifecycle(lifecycleOwner)
    val overlayGranted by viewModel.overlayGranted.collectAsStateWithLifecycle(lifecycleOwner)
    val batteryOptimized by viewModel.batteryOptimized.collectAsStateWithLifecycle(lifecycleOwner)
    val notificationsGranted by viewModel.notificationsGranted.collectAsStateWithLifecycle(lifecycleOwner)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    val permissionItems = buildList {
        add(
            PermissionSpec(
                icon = Icons.Filled.Visibility,
                title = "Acesso aos dados de uso",
                description = "Para medir quanto tempo cada app fica aberto.",
                granted = usageGranted
            ) {
                viewModel.openUsageAccessSettings()
            }
        )
        add(
            PermissionSpec(
                icon = Icons.Filled.Layers,
                title = "Exibir sobre outros apps",
                description = "Para mostrar a tela de bloqueio quando o limite termina.",
                granted = overlayGranted
            ) {
                viewModel.openOverlaySettings()
            }
        )
        add(
            PermissionSpec(
                icon = Icons.Filled.BatteryAlert,
                title = "Funcionar em segundo plano",
                description = "Samsung: permita em \"Apps que nunca dormem\".",
                granted = !batteryOptimized,
                critical = true
            ) {
                viewModel.openSamsungNeverSleepingSettings()
            }
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(
                PermissionSpec(
                    icon = Icons.Filled.Notifications,
                    title = "Notificacoes",
                    description = "Avisos discretos quando um limite esta perto do fim.",
                    granted = notificationsGranted
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            )
        }
    }

    val total = permissionItems.size
    val grantedCount = permissionItems.count { it.granted }
    val allGranted = grantedCount == total
    val progress by animateFloatAsState(
        targetValue = grantedCount.toFloat() / total,
        animationSpec = LeveMotion.spatial,
        label = "onboardingProgress"
    )

    LaunchedEffect(Unit) { viewModel.refreshPermissions() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            OnboardingFooter(
                allGranted = allGranted,
                remaining = total - grantedCount,
                onContinue = {
                    if (allGranted) {
                        viewModel.completeFirstRun()
                        onComplete()
                    } else {
                        viewModel.refreshPermissions()
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { OnboardingHero() }

            item {
                ProgressBlock(granted = grantedCount, total = total, progress = progress)
            }

            items(permissionItems.size) { index ->
                val item = permissionItems[index]
                PermissionCard(item = item)
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tudo fica no seu aparelho. Nada e enviado para fora.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private data class PermissionSpec(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val granted: Boolean,
    val critical: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun OnboardingHero() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_splash_animated),
                contentDescription = null,
                modifier = Modifier.size(64.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Bem-vindo ao ${stringResource(R.string.app_name)}",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Um jeito calmo de cuidar do seu tempo de tela. Conceda as permissoes abaixo para comecar.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun ProgressBlock(granted: Int, total: Int, progress: Float) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Configuracao",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$granted de $total",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }
    }
}

@Composable
private fun PermissionCard(item: PermissionSpec) {
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        targetValue = if (item.granted) 1f else 0.6f,
        animationSpec = LeveMotion.spatialFast,
        label = "checkScale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = !item.granted) { item.onClick() },
        color = colors.surfaceContainerLowest
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TonalIcon(
                icon = item.icon,
                tint = if (item.granted) colors.primary
                else if (item.critical) colors.secondary else colors.primary,
                size = 46.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            if (item.granted) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .scale(scale)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Concedido",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                TextButton(onClick = item.onClick) {
                    Text(
                        text = if (item.critical) "Ajustar" else "Conceder",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingFooter(
    allGranted: Boolean,
    remaining: Int,
    onContinue: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp)
        ) {
            if (!allGranted) {
                Text(
                    text = if (remaining == 1) "Falta 1 permissao para comecar"
                    else "Faltam $remaining permissoes para comecar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onContinue,
                enabled = allGranted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text(
                    text = if (allGranted) "Comecar" else "Conceda as permissoes",
                    fontSize = 16.sp,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}
