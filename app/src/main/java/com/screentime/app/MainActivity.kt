package com.screentime.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.screentime.core.common.Constants
import com.screentime.core.data.SettingsRepository
import com.screentime.core.ui.theme.ScreenTimeTheme
import com.screentime.feature.apps.ui.AppDetailScreen
import com.screentime.feature.apps.ui.AppsScreen
import com.screentime.feature.apps.ui.HomeScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val themeMode by settingsRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = Constants.ThemeMode.SYSTEM)
            val isFirstRun by mainViewModel.isFirstRun.collectAsStateWithLifecycle()
            val allPermissionsGranted by mainViewModel.allCriticalPermissionsGranted.collectAsStateWithLifecycle()
            val monitoringEnabled by mainViewModel.monitoringEnabled.collectAsStateWithLifecycle()

            val darkTheme = when (themeMode) {
                Constants.ThemeMode.LIGHT -> false
                Constants.ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }

            ScreenTimeTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (isFirstRun) {
                        OnboardingScreen(
                            viewModel = mainViewModel,
                            onComplete = { mainViewModel.completeFirstRun() }
                        )
                    } else {
                        AppNavHost(mainViewModel = mainViewModel)
                    }
                }
            }

            // Inicia o servico de monitoramento assim que o onboarding terminar
            // e as permissoes criticas estiverem concedidas.
            androidx.compose.runtime.LaunchedEffect(isFirstRun, allPermissionsGranted, monitoringEnabled) {
                if (!isFirstRun && allPermissionsGranted && monitoringEnabled) {
                    AppMonitorService.start(this@MainActivity)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mainViewModel.refreshPermissions()
        if (!mainViewModel.isFirstRun.value &&
            mainViewModel.allCriticalPermissionsGranted.value &&
            mainViewModel.monitoringEnabled.value
        ) {
            AppMonitorService.start(this)
        }
    }
}

@Composable
fun AppNavHost(mainViewModel: MainViewModel) {
    val navController = rememberNavController()
    val allPermissionsGranted by mainViewModel.allCriticalPermissionsGranted.collectAsStateWithLifecycle()
    val monitoringEnabled by mainViewModel.monitoringEnabled.collectAsStateWithLifecycle()
    val isFirstRun by mainViewModel.isFirstRun.collectAsStateWithLifecycle()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                navController = navController,
                isFirstRun = isFirstRun,
                allPermissionsGranted = allPermissionsGranted,
                monitoringEnabled = monitoringEnabled,
                onOpenApps = { navController.navigate("apps") },
                onOpenSites = { navController.navigate("sites") },
                onOpenStatistics = { navController.navigate("statistics") },
                onOpenSettings = { navController.navigate("settings") }
            )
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
