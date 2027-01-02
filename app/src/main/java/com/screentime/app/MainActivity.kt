package com.screentime.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.screentime.core.common.Constants
import com.screentime.core.common.PrivateDnsSwitcher
import com.screentime.core.common.SleepConfirmationNotifier
import com.screentime.core.common.SleepRoutineScheduler
import com.screentime.core.common.formatDateTime
import com.screentime.core.common.isAnyVpnActive
import com.screentime.core.common.isPrivateDnsStrict
import com.screentime.core.data.SettingsRepository
import com.screentime.core.ui.theme.ScreenTimeTheme
import com.screentime.feature.apps.ui.AppDetailScreen
import com.screentime.feature.apps.ui.AppsScreen
import com.screentime.feature.apps.ui.GoalCreateScreen
import com.screentime.feature.apps.ui.GoalsScreen
import com.screentime.feature.apps.ui.HomeScreen
import com.screentime.feature.apps.ui.SleepScreen
import com.screentime.feature.apps.ui.WeeklyScheduleScreen
import com.screentime.feature.blocking.service.AppMonitorService
import com.screentime.feature.settings.ui.SettingsScreen
import com.screentime.feature.sites.ui.SiteDetailScreen
import com.screentime.feature.sites.ui.SiteScheduleScreen
import com.screentime.feature.sites.ui.SitesScreen
import com.screentime.feature.statistics.ui.StatisticsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val mainViewModel: MainViewModel by viewModels()

    /** Pedido para abrir a tela de Sono (toque na notificacao de confirmacao). */
    private var openSleepRequest by mutableStateOf(false)

    companion object {
        const val TAG = "TelaLeve/Main"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openSleepRequest = intent
            ?.getBooleanExtra(SleepConfirmationNotifier.EXTRA_OPEN_SLEEP, false) == true
        Log.d(TAG, "onCreate - Hilt ok: ${::settingsRepository.isInitialized}")
        setContent { SafeContent() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(SleepConfirmationNotifier.EXTRA_OPEN_SLEEP, false)) {
            openSleepRequest = true
        }
    }

    @Composable
    fun SafeContent() {
        val context = LocalContext.current
        var crashText by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) { crashText = CrashLogger.readLast(context) }

        val themeMode by settingsRepository.themeMode
            .collectAsStateWithLifecycle(initialValue = Constants.ThemeMode.SYSTEM)
        val isFirstRun by mainViewModel.isFirstRun.collectAsStateWithLifecycle()
        val sleepSetupState by mainViewModel.sleepRoutineConfigured.collectAsStateWithLifecycle()
        val sleepSetupDone = sleepSetupState
        val allPermissionsGranted by mainViewModel.allCriticalPermissionsGranted.collectAsStateWithLifecycle()
        val monitoringEnabled by mainViewModel.monitoringEnabled.collectAsStateWithLifecycle()

        val darkTheme = when (themeMode) {
            Constants.ThemeMode.LIGHT -> false
            Constants.ThemeMode.DARK -> true
            else -> isSystemInDarkTheme()
        }

        ScreenTimeTheme(darkTheme = darkTheme) {
            Surface(modifier = Modifier.fillMaxSize()) {
                val report = crashText
                if (report != null) {
                    CrashReportScreen(
                        report = report,
                        onDismiss = {
                            CrashLogger.clear(context)
                            crashText = null
                        }
                    )
                } else if (isFirstRun) {
                    OnboardingScreen(
                        viewModel = mainViewModel,
                        onComplete = {}
                    )
                } else if (sleepSetupDone == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                } else if (!sleepSetupDone) {
                    SleepRoutineOnboardingScreen(
                        onActivate = { sleepMinutes, wakeMinutes ->
                            mainViewModel.completeSleepSetup(
                                sleepEnabled = true,
                                sleepMinutes = sleepMinutes,
                                wakeMinutes = wakeMinutes
                            )
                        },
                        onSkip = { mainViewModel.completeSleepSetup(sleepEnabled = false) }
                    )
                } else {
                    AppNavHost(
                        mainViewModel = mainViewModel,
                        openSleepRequest = openSleepRequest,
                        onOpenSleepHandled = { openSleepRequest = false }
                    )
                }
            }
        }

        // O monitor e um servico de acessibilidade: o sistema o mantem vivo
        // enquanto estiver habilitado em Configuracoes > Acessibilidade.
        LaunchedEffect(isFirstRun, allPermissionsGranted, monitoringEnabled) {
            if (!isFirstRun && allPermissionsGranted && monitoringEnabled) {
                runCatching { AppMonitorService.start(this@MainActivity) }
                    .onFailure { Log.e(TAG, "Falha ao verificar monitor", it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        runCatching {
            mainViewModel.refreshPermissions()
            ensureVpnRunning()
            SleepRoutineScheduler.reschedule(this)
        }.onFailure { Log.e(TAG, "onResume", it) }
    }

    /**
     * Se o usuario ja ligou o filtro DNS uma vez, a VPN local volta sozinha
     * ao abrir o app (e no boot, via BootReceiver). Assim o bloqueio de sites
     * fica "configura e esquece": nao precisa religar a cada uso.
     */
    private fun ensureVpnRunning() {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
        if (!prefs.getBoolean("vpn_enabled", false)) return
        // DNS privado fixo + VPN local deixam o aparelho sem internet.
        // Se o app pode alterar o DNS (WRITE_SECURE_SETTINGS), ele troca para
        // Automatico ao ligar o filtro e restaura ao desligar. Sem a permissao,
        // nao religamos sozinhos: o usuario decide (e pode desligar).
        if (isPrivateDnsStrict() && !PrivateDnsSwitcher.canChange(this)) return
        // Outra VPN ativa (ex.: SocksLite) ou a nossa ja rodando: nao mexemos.
        if (isAnyVpnActive()) return
        // Permissao de VPN concedida? (prepare() == null significa sim)
        if (android.net.VpnService.prepare(this) != null) return
        runCatching {
            startService(
                Intent().setClassName(
                    this,
                    "com.screentime.feature.sites.service.DnsVpnService"
                )
            )
        }.onFailure { Log.e(TAG, "Falha ao reiniciar VPN", it) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CrashReportScreen(report: String, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "O app fechou na ultima vez",
            style = MaterialTheme.typography.headlineSmallEmphasized
        )
        Text(
            text = "Copie o texto abaixo e envie para o desenvolvedor:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = report,
                fontSize = 11.sp,
                modifier = Modifier.verticalScroll(scroll)
            )
        }
        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = MaterialShapes.Pill.toShape()
        ) {
            Text(
                text = "Limpar erro e continuar",
                style = MaterialTheme.typography.titleMediumEmphasized
            )
        }
    }
}

private data class NavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val mainNavItems = listOf(
    NavItem("home", "Inicio", Icons.Rounded.Home),
    NavItem("apps", "Apps", Icons.Rounded.GridView),
    NavItem("sites", "Sites", Icons.Rounded.Language),
    NavItem("statistics", "Estatisticas", Icons.Rounded.Insights),
    NavItem("settings", "Ajustes", Icons.Rounded.Settings)
)

private val topLevelRoutes = mainNavItems.map { it.route }.toSet()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppNavHost(
    mainViewModel: MainViewModel,
    openSleepRequest: Boolean = false,
    onOpenSleepHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val allPermissionsGranted by mainViewModel.allCriticalPermissionsGranted.collectAsStateWithLifecycle()
    val monitoringEnabled by mainViewModel.monitoringEnabled.collectAsStateWithLifecycle()
    val isFirstRun by mainViewModel.isFirstRun.collectAsStateWithLifecycle()

    LaunchedEffect(openSleepRequest) {
        if (openSleepRequest) {
            navController.navigate("sleep") { launchSingleTop = true }
            onOpenSleepHandled()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute in topLevelRoutes) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp
                ) {
                    mainNavItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    if (item.route == "home") {
                                        // Inicio sempre volta para a Home limpa: nao
                                        // salva nem restaura estado salvo da navegacao,
                                        // evitando reabrir Ajustes (ou outra tela) ao
                                        // tocar em Inicio.
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = false
                                            }
                                            launchSingleTop = true
                                            restoreState = false
                                        }
                                    } else {
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.labelSmallEmphasized
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.secondary,
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("home") {
                HomeScreen(
                    navController = navController,
                    isFirstRun = isFirstRun,
                    allPermissionsGranted = allPermissionsGranted,
                    monitoringEnabled = monitoringEnabled,
                    onOpenApps = { navController.navigate("apps") },
                    onOpenSites = { navController.navigate("sites") },
                    onOpenStatistics = { navController.navigate("statistics") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenSleep = { navController.navigate("sleep") }
                )
            }
            composable("sleep") {
                SleepScreen(navController = navController)
            }
            composable("apps") {
                AppsScreen(navController = navController)
            }
            composable("sites") {
                SitesScreen(navController = navController)
            }
            composable("statistics") {
                StatisticsScreen(navController = navController)
            }
            composable("settings") {
                SettingsScreen(navController = navController)
            }
            composable("app_detail/{packageName}") {
                val packageName = it.arguments?.getString("packageName") ?: ""
                AppDetailScreen(navController = navController, packageName = packageName)
            }
            composable("weekly_schedule/{packageName}") {
                val packageName = it.arguments?.getString("packageName") ?: ""
                WeeklyScheduleScreen(navController = navController, packageName = packageName)
            }
            composable("goals") {
                GoalsScreen(navController = navController)
            }
            composable("goal_create") {
                GoalCreateScreen(navController = navController)
            }
            composable("site_detail/{domain}") {
                val domain = it.arguments?.getString("domain") ?: ""
                SiteDetailScreen(navController = navController, domain = domain)
            }
            composable("site_schedule/{domain}") {
                val domain = it.arguments?.getString("domain") ?: ""
                SiteScheduleScreen(navController = navController, domain = domain)
            }
        }
    }
}
