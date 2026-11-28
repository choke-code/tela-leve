package com.screentime.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screentime.core.ui.theme.BrandColors
import com.screentime.core.ui.theme.ScreenTimeTheme
import kotlinx.coroutines.delay

private const val TAG = "TelaLeve/Splash"

class SplashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate")

        try {
            setContent {
                ScreenTimeTheme {
                    SplashContent(onComplete = {
                        Log.d(TAG, "Abrindo MainActivity")
                        startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                        finish()
                    })
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao montar o splash, abrindo MainActivity direto", e)
            runCatching {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
    }
}

@Composable
fun SplashContent(onComplete: () -> Unit) {
    var showContent by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(600)
        showContent = true
        delay(700)
        onComplete()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showContent) {
            // Nao usar R.mipmap.ic_launcher: e um <adaptive-icon>, que o
            // painterResource do Compose nao consegue inflar (crashava aqui).
            Image(
                painter = painterResource(R.drawable.ic_splash_animated),
                contentDescription = null,
                modifier = Modifier.size(96.dp)
            )
            Spacer(modifier = Modifier.padding(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = BrandColors.Green
            )
            Spacer(modifier = Modifier.padding(12.dp))
            CircularProgressIndicator(
                color = BrandColors.Green,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
