package com.screentime.feature.blocking.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.screentime.core.ui.theme.ScreenTimeTheme
import kotlinx.coroutines.delay

class LockOverlayActivity : ComponentActivity() {

    companion object {
        /** Permite ao monitor evitar reabrir o overlay enquanto ele ja esta na tela. */
        @Volatile
        var isOverlayVisible: Boolean = false
            private set

        @Volatile
        var visibleSite: String? = null
            private set
    }

    private var lockedPackage by mutableStateOf<String?>(null)
    private var blockedSite by mutableStateOf<String?>(null)
    private var blockReason by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )

        readIntent(intent)
        if (lockedPackage == null && blockedSite == null) {
            finish()
            return
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Bloqueia o botao voltar: o usuario precisa sair para a tela inicial
            }
        })

        setContent {
            ScreenTimeTheme {
                val site = blockedSite
                val pkg = lockedPackage
                if (site != null) {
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

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: android.content.Intent?) {
        val site = intent?.getStringExtra("blocked_site")
        val pkg = intent?.getStringExtra("package_name")
        if (site != null) {
            blockedSite = site
            lockedPackage = null
            blockReason = null
            isOverlayVisible = true
            visibleSite = site
        } else if (pkg != null) {
            lockedPackage = pkg
            blockedSite = null
            blockReason = intent.getStringExtra("block_reason")
            isOverlayVisible = true
            visibleSite = null
        }
    }

    override fun onDestroy() {
        isOverlayVisible = false
        visibleSite = null
        super.onDestroy()
    }

    private fun goHome() {
        val homeIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_HOME)
            addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        }
        startActivity(homeIntent)
        finish()
    }
}

private val Ink = Color(0xFF08111C)
private val InkLift = Color(0xFF13233A)
private val SoftWhite = Color(0xFFEDF3FA)
private val Halo = Color(0xFF9CC6F2)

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
                    isSiteBlock -> "$blockedSite esta na sua lista de sites bloqueados."
                    goalLimited -> "Voce usou todo o limite diário de $label da sua meta."
                    else -> "Voce usou todo o tempo de $label hoje."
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
                    else -> "Amanha o contador recomeca. Descanse um pouco."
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
                            text = "Voltar ao inicio",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}
