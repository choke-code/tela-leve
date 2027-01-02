package com.screentime.feature.blocking.ui

import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.screentime.core.common.SleepPhase
import com.screentime.core.common.SleepRoutineSchedule
import com.screentime.core.common.SleepTracker
import com.screentime.core.common.createDeviceCredentialIntent
import com.screentime.core.common.formatTimeOfDay
import com.screentime.core.common.isDeviceSecure
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.ui.component.PinGuardHost
import com.screentime.core.ui.theme.ScreenTimeTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import javax.inject.Inject

@AndroidEntryPoint
class LockOverlayActivity : ComponentActivity() {

    @Inject
    lateinit var appLockManager: AppLockManager

    private val pinGuard by lazy { PinGuard(appLockManager) }
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        /** Permite ao monitor evitar reabrir o overlay enquanto ele ja esta na tela. */
        @Volatile
        var isOverlayVisible: Boolean = false
            private set

        @Volatile
        var visibleSite: String? = null
            private set

        @Volatile
        var isSleepOverlayVisible: Boolean = false
            private set

        /** True somente enquanto o overlay de sono esta na frente (retomado). */
        @Volatile
        var isSleepOverlayForeground: Boolean = false
            private set

        @Volatile
        var sleepOverlayPhase: SleepPhase? = null
            private set

        @Volatile
        var sleepOverlayWindowStart: Long = -1L
            private set

        /** True enquanto a tela do sistema de senha/bloqueio de tela estiver aberta. */
        @Volatile
        var isCredentialPromptActive: Boolean = false
            private set

        fun setCredentialPromptActive(active: Boolean) {
            isCredentialPromptActive = active
        }

        /**
         * Ate quando o servico deve evitar reabrir o overlay de sono porque
         * o usuario acabou de pedir para abrir o relogio (transicao de tela).
         */
        @Volatile
        var allowedAppLaunchUntil: Long = 0L
            private set

        fun markAllowedAppLaunch() {
            allowedAppLaunchUntil = System.currentTimeMillis() + 4_000L
        }

        @Volatile
        private var sleepOverlayInstance: WeakReference<LockOverlayActivity>? = null

        /** Fecha o overlay de sono quando um app permitido (relogio/telefone) abre. */
        fun dismissSleepOverlay() {
            val activity = sleepOverlayInstance?.get() ?: return
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    activity.finish()
                }
            }
        }
    }

    private var lockedPackage by mutableStateOf<String?>(null)
    private var blockedSite by mutableStateOf<String?>(null)
    private var blockReason by mutableStateOf<String?>(null)

    private var sleepPhase by mutableStateOf<SleepPhase?>(null)
    private var sleepWindowStart by mutableLongStateOf(-1L)
    private var sleepWindowEnd by mutableLongStateOf(0L)
    private var sleepAtMillis by mutableLongStateOf(0L)
    private var resumed = false

    private val deviceCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            bypassSleepWindow()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        readIntent(intent)
        if (lockedPackage == null && blockedSite == null && sleepPhase == null) {
            finish()
            return
        }

        // O overlay de sono fica aberto a noite toda: nao forcamos a tela a
        // ficar ligada (o usuario pode desligar e o bloqueio volta ao acender).
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (sleepPhase == null) {
            flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        window.addFlags(flags)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Bloqueia o botao voltar: o usuario precisa sair para a tela inicial
            }
        })

        setContent {
            ScreenTimeTheme {
                val site = blockedSite
                val pkg = lockedPackage
                val phase = sleepPhase
                if (phase != null) {
                    val pinRequest by pinGuard.request.collectAsStateWithLifecycle()
                    SleepLockOverlayContent(
                        phase = phase,
                        windowEndMillis = sleepWindowEnd,
                        sleepAtMillis = sleepAtMillis,
                        onOpenClock = { openClockApp() },
                        onRequestBypass = { requestSleepBypass() }
                    )
                    PinGuardHost(
                        title = pinRequest?.title,
                        message = pinRequest?.message,
                        onSubmitPin = { pin -> pinGuard.verifyPin(pin) },
                        onDeviceCredentialConfirmed = { pinGuard.confirmWithDeviceCredential() },
                        onCancel = { pinGuard.cancel() },
                        onBeforeDeviceCredential = {
                            isCredentialPromptActive = true
                        }
                    )
                } else if (site != null) {
                    LockOverlayContent(
                        packageName = null,
                        blockedSite = site,
                        onGoHome = { goHome() }
                    )
                } else if (pkg != null) {
                    LockOverlayContent(
                        packageName = pkg,
                        blockedSite = null,
                        goalLimited = blockReason == "goal",
                        onGoHome = { goHome() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        isCredentialPromptActive = false
        isSleepOverlayForeground = sleepPhase != null
    }

    override fun onPause() {
        resumed = false
        isSleepOverlayForeground = false
        super.onPause()
    }

    private fun readIntent(intent: Intent?) {
        val site = intent?.getStringExtra("blocked_site")
        val pkg = intent?.getStringExtra("package_name")
        val phase = intent?.getStringExtra("sleep_phase")
            ?.let { name -> runCatching { SleepPhase.valueOf(name) }.getOrNull() }

        if (site != null) {
            blockedSite = site
            lockedPackage = null
            blockReason = null
            sleepPhase = null
            clearSleepFlags()
            isOverlayVisible = true
            visibleSite = site
        } else if (phase != null) {
            sleepPhase = phase
            lockedPackage = null
            blockedSite = null
            blockReason = "sleep"
            sleepWindowStart = intent.getLongExtra("sleep_window_start_ms", -1L)
            sleepWindowEnd = intent.getLongExtra(
                "sleep_window_end_ms",
                System.currentTimeMillis()
            )
            sleepAtMillis = intent.getLongExtra("sleep_at_ms", 0L)
            isOverlayVisible = true
            visibleSite = null
            isSleepOverlayVisible = true
            isSleepOverlayForeground = resumed
            sleepOverlayPhase = phase
            sleepOverlayWindowStart = sleepWindowStart
            sleepOverlayInstance = WeakReference(this)
        } else if (pkg != null) {
            lockedPackage = pkg
            blockedSite = null
            blockReason = intent.getStringExtra("block_reason")
            sleepPhase = null
            clearSleepFlags()
            isOverlayVisible = true
            visibleSite = null
        }
    }

    private fun clearSleepFlags() {
        val owner = sleepOverlayInstance?.get()
        if (owner != null && owner !== this) return
        sleepOverlayInstance = null
        isSleepOverlayVisible = false
        isSleepOverlayForeground = false
        sleepOverlayPhase = null
        sleepOverlayWindowStart = -1L
    }

    override fun onDestroy() {
        clearSleepFlags()
        isCredentialPromptActive = false
        isOverlayVisible = false
        visibleSite = null
        pinGuard.cancel()
        uiScope.cancel()
        super.onDestroy()
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        }
        startActivity(homeIntent)
        finish()
    }

    private fun openClockApp() {
        markAllowedAppLaunch()
        val candidates = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { startActivity(intent) }.isSuccess) return
        }
        val clockPackages = listOf(
            "com.sec.android.app.clockpackage",
            "com.samsung.android.app.clockpack",
            "com.google.android.deskclock",
            "com.android.deskclock"
        )
        for (clockPackage in clockPackages) {
            val launch = packageManager.getLaunchIntentForPackage(clockPackage) ?: continue
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { startActivity(launch) }.isSuccess) return
        }
        Toast.makeText(this, "Não foi possível abrir o relógio.", Toast.LENGTH_SHORT).show()
    }

    private fun requestSleepBypass() {
        uiScope.launch {
            val pinEnabled = runCatching { appLockManager.isLockEnabled() }.getOrDefault(false)
            if (pinEnabled) {
                appLockManager.lockNow()
                pinGuard.runOrRequest(
                    title = "Liberar por hoje",
                    message = "Confirme para usar o celular durante esta noite. A rotina volta a bloquear amanhã."
                ) { bypassSleepWindow() }
            } else if (isDeviceSecure()) {
                val intent = createDeviceCredentialIntent(
                    "Liberar por hoje",
                    "Confirme seu bloqueio de tela para usar o celular durante esta noite"
                )
                if (intent == null) {
                    Toast.makeText(
                        this@LockOverlayActivity,
                        "Não foi possível abrir o bloqueio de tela.",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    runCatching {
                        isCredentialPromptActive = true
                        deviceCredentialLauncher.launch(intent)
                    }.onFailure {
                        isCredentialPromptActive = false
                        Toast.makeText(
                            this@LockOverlayActivity,
                            "Não foi possível abrir o bloqueio de tela.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                bypassSleepWindow()
            }
        }
    }

    private fun bypassSleepWindow() {
        if (sleepWindowStart > 0) {
            SleepRoutineSchedule.bypassCurrentWindow(applicationContext, sleepWindowStart)
        }
        finish()
    }
}

private val Ink = Color(0xFF08111C)
private val InkLift = Color(0xFF13233A)
private val SoftWhite = Color(0xFFEDF3FA)
private val Halo = Color(0xFF9CC6F2)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepLockOverlayContent(
    phase: SleepPhase,
    windowEndMillis: Long,
    sleepAtMillis: Long,
    onOpenClock: () -> Unit,
    onRequestBypass: () -> Unit
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showButtons by remember { mutableStateOf(false) }
    var showStartConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var sleepRefresh by remember { mutableStateOf(0) }
    val activeSession = remember(now, sleepRefresh) {
        runCatching { SleepTracker.activeSession(context, now) }.getOrNull()
    }

    val entrance by animateFloatAsState(
        targetValue = if (showButtons) 1f else 0.92f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "sleepEntrance"
    )

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            val wait = 60_000L - (now % 60_000L)
            delay(wait.coerceAtLeast(500L))
        }
    }
    LaunchedEffect(Unit) {
        delay(1200)
        showButtons = true
    }

    val minutesToSleep = (((sleepAtMillis - now).coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
    val minutesToUnlock = (((windowEndMillis - now).coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()

    val title = when (phase) {
        SleepPhase.WIND_DOWN -> "Hora de desacelerar"
        SleepPhase.NIGHT -> "Hora de dormir"
        SleepPhase.MORNING -> "Bom dia"
    }
    val message = when (phase) {
        SleepPhase.WIND_DOWN -> if (minutesToSleep <= 1) {
            "Falta menos de 1 minuto para dormir. Feche as telas, leia um livro e se prepare para deitar."
        } else {
            "Faltam $minutesToSleep min para dormir. Que tal fechar as telas, ler um livro e se preparar para deitar?"
        }
        SleepPhase.NIGHT -> "Seu horário de dormir chegou. Descanse, leia um livro se preferir. " +
            "O celular libera às ${windowEndMillis.formatTimeOfDay()}."
        SleepPhase.MORNING -> if (minutesToUnlock <= 1) {
            "O bloqueio termina em instantes. Aproveite para tomar sol antes de pegar o celular."
        } else {
            "Comece o dia com sol. Fique $minutesToUnlock min longe das telas antes de usar o celular."
        }
    }
    val note = when (phase) {
        SleepPhase.WIND_DOWN, SleepPhase.NIGHT ->
            "Relógio, alarme, ligações de emergência e notificações continuam funcionando. " +
                "Puxe a barra de cima para ver seus avisos."
        SleepPhase.MORNING ->
            "O celular libera às ${windowEndMillis.formatTimeOfDay()}. Relógio e notificações continuam funcionando."
    }
    val phaseIcon = when (phase) {
        SleepPhase.MORNING -> Icons.Filled.WbSunny
        else -> Icons.Filled.Bedtime
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Ink, InkLift))),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Halo.copy(alpha = 0.16f), Color.Transparent),
                        radius = 900f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "ROTINA DE SONO",
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = Halo.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = now.formatTimeOfDay(),
                style = MaterialTheme.typography.displayMediumEmphasized,
                color = SoftWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier.scale(entrance),
                contentAlignment = Alignment.BottomEnd
            ) {
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = phaseIcon,
                        contentDescription = null,
                        tint = Halo,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Halo),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = SoftWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = SoftWhite.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = SoftWhite.copy(alpha = 0.45f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            AnimatedVisibility(
                visible = showButtons,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + scaleIn(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    initialScale = 0.9f
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (phase != SleepPhase.MORNING && activeSession == null) {
                        Button(
                            onClick = { showStartConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = MaterialShapes.Pill.toShape(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Halo,
                                contentColor = Ink
                            )
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bedtime,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Estou dormindo",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    fontSize = 16.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    } else if (phase != SleepPhase.MORNING && activeSession != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = Halo,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sono iniciado às ${activeSession.startedAt.formatTimeOfDay()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Halo
                            )
                        }
                    }
                    Button(
                        onClick = onOpenClock,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = MaterialShapes.Pill.toShape(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (phase == SleepPhase.MORNING) {
                                Halo
                            } else {
                                Color.White.copy(alpha = 0.12f)
                            },
                            contentColor = if (phase == SleepPhase.MORNING) Ink else SoftWhite
                        )
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Abrir relógio",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                fontSize = 16.sp
                            )
                        }
                    }
                    TextButton(onClick = onRequestBypass) {
                        Text(
                            text = "Liberar por hoje",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            color = SoftWhite.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
    }

    if (showStartConfirm) {
        val plannedWakeLabel = SleepTracker.predictWakeAt(context, now).formatTimeOfDay()
        AlertDialog(
            onDismissRequest = { showStartConfirm = false },
            containerColor = InkLift,
            titleContentColor = SoftWhite,
            textContentColor = SoftWhite.copy(alpha = 0.78f),
            shape = MaterialTheme.shapes.extraLarge,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Bedtime,
                    contentDescription = null,
                    tint = Halo,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "Estou dormindo?",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = SoftWhite
                )
            },
            text = {
                Text(
                    text = "Iniciar a contagem de sono agora? O despertador está previsto para " +
                        plannedWakeLabel + ".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftWhite.copy(alpha = 0.78f)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStartConfirm = false
                        val started = SleepTracker.startManual(
                            context,
                            System.currentTimeMillis()
                        )
                        if (started) sleepRefresh++
                    },
                    shape = MaterialShapes.Pill.toShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Halo,
                        contentColor = Ink
                    )
                ) { Text("Sim, estou dormindo") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showStartConfirm = false },
                    shape = MaterialShapes.Pill.toShape(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftWhite)
                ) { Text("Ainda não") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LockOverlayContent(
    packageName: String?,
    blockedSite: String?,
    goalLimited: Boolean = false,
    onGoHome: () -> Unit
) {
    val context = LocalContext.current
    var showButton by remember { mutableStateOf(false) }
    val isSiteBlock = blockedSite != null

    val label = remember(packageName) {
        val pkg = packageName ?: return@remember ""
        runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }
    val iconBmp = remember(packageName) {
        val pkg = packageName ?: return@remember null
        runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            val d = pm.getApplicationIcon(info.packageName)
            val w = d.intrinsicWidth.takeIf { it > 0 } ?: 144
            val h = d.intrinsicHeight.takeIf { it > 0 } ?: 144
            val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            d.setBounds(0, 0, canvas.width, canvas.height)
            d.draw(canvas)
            bitmap
        }.getOrNull()?.asImageBitmap()
    }

    val entrance by animateFloatAsState(
        targetValue = if (showButton) 1f else 0.92f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "lockEntrance"
    )

    LaunchedEffect(Unit) {
        delay(1800)
        showButton = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Ink, InkLift))
            )
    ) {
        // Halo suave de fundo, sem imagem.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Halo.copy(alpha = 0.16f), Color.Transparent),
                        radius = 900f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.scale(entrance),
                contentAlignment = Alignment.BottomEnd
            ) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (iconBmp != null) {
                        Image(
                            bitmap = iconBmp,
                            contentDescription = null,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(20.dp))
                        )
                    } else {
                        Icon(
                            imageVector = if (isSiteBlock) Icons.Filled.Language else Icons.Filled.Apps,
                            contentDescription = null,
                            tint = Halo,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Halo),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = when {
                    isSiteBlock -> "Site bloqueado"
                    goalLimited -> "Meta diária atingida"
                    else -> "Tempo esgotado"
                },
                style = MaterialTheme.typography.headlineLargeEmphasized,
                color = SoftWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = when {
                    isSiteBlock -> "$blockedSite está na sua lista de sites bloqueados."
                    goalLimited -> "Você usou todo o limite diário de $label da sua meta."
                    else -> "Você usou todo o tempo de $label hoje."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = SoftWhite.copy(alpha = 0.66f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    isSiteBlock -> "Para liberar, desative o site na aba Sites do Tela Leve."
                    goalLimited -> "Amanhã o contador recomeça. Para encerrar a meta antes do prazo, use Metas no Tela Leve (pede PIN)."
                    else -> "Amanhã o contador recomeça. Descanse um pouco."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = SoftWhite.copy(alpha = 0.42f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(40.dp))

            AnimatedVisibility(
                visible = showButton,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + scaleIn(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    initialScale = 0.9f
                )
            ) {
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = MaterialShapes.Pill.toShape(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Halo,
                        contentColor = Ink
                    )
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "Voltar ao início",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}
