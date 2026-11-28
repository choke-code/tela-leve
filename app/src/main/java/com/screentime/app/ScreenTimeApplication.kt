package com.screentime.app

import android.app.Application
import com.screentime.core.domain.repository.AppRepository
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
    }
}
