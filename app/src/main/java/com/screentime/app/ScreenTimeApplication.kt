package com.screentime.app

import android.app.Application
import com.screentime.core.domain.repository.AppRepository
import com.screentime.feature.apps.repository.UsageHistoryImporter
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ScreenTimeApplication : Application() {

    @Inject
    lateinit var appRepository: AppRepository

    @Inject
    lateinit var usageHistoryImporter: UsageHistoryImporter

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Captura qualquer crash para que o usuario possa copiar o erro
        // na proxima abertura do app (sem precisar de adb/USB).
        CrashLogger.install(this)

        // Popula/atualiza a tabela de apps instalados assim que o processo sobe.
        appScope.launch {
            runCatching { appRepository.refreshInstalledApps() }
        }

        // Traz o historico de uso do Android (ate 30 dias) para a home e as
        // estatisticas, mesmo o que foi usado antes de instalar o Tela Leve.
        appScope.launch {
            runCatching { usageHistoryImporter.importIfNeeded() }
        }
    }
}
