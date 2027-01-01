package com.screentime.core.ui.component

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.screentime.core.common.createDeviceCredentialIntent
import com.screentime.core.common.isDeviceSecure
import kotlinx.coroutines.launch

private fun sanitizePin(input: String): String =
    input.filter { it.isDigit() }.take(6)

/**
 * Host generico do bloqueio por PIN. Mostra o dialogo quando [title] nao e
 * nulo e cuida da recuperacao pela senha/bloqueio de tela do celular.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PinGuardHost(
    title: String?,
    message: String?,
    onSubmitPin: suspend (String) -> Boolean,
    onDeviceCredentialConfirmed: suspend () -> Unit,
    onCancel: () -> Unit,
    onBeforeDeviceCredential: (() -> Unit)? = null
) {
    if (title == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceSecure = remember { context.isDeviceSecure() }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch { onDeviceCredentialConfirmed() }
        }
    }

    var pin by remember(title) { mutableStateOf("") }
    var error by remember(title) { mutableStateOf<String?>(null) }
    var checking by remember(title) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            TonalIcon(
                icon = Icons.Filled.Lock,
                tint = MaterialTheme.colorScheme.primary,
                size = 44.dp
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = sanitizePin(it)
                        error = null
                    },
                    label = { Text("PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    isError = error != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (deviceSecure) {
                    TextButton(
                        onClick = {
                            val intent = context.createDeviceCredentialIntent(
                                "Confirme seu bloqueio de tela",
                                "Use a senha do celular para autorizar"
                            )
                            if (intent == null) {
                                error = "Não foi possível abrir o bloqueio de tela."
                            } else {
                                runCatching {
                                    onBeforeDeviceCredential?.invoke()
                                    deviceCredentialLauncher.launch(intent)
                                }.onFailure { error = "Não foi possível abrir o bloqueio de tela." }
                            }
                        },
                        enabled = !checking
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Password,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Esqueci o PIN: usar senha do celular")
                    }
                } else {
                    Text(
                        text = "Sem bloqueio de tela no celular, não é possível recuperar o PIN pelo aparelho.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        checking = true
                        val ok = onSubmitPin(pin)
                        checking = false
                        if (!ok) {
                            error = "PIN incorreto. Tente novamente."
                            pin = ""
                        }
                    }
                },
                enabled = pin.length in 4..6 && !checking,
                shape = CircleShape
            ) { Text("Confirmar") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape
            ) { Text("Cancelar") }
        }
    )
}

/** Dialogo para criar ou alterar o PIN (4 a 6 digitos, digitado duas vezes). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PinSetupDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val deviceSecure = remember { context.isDeviceSecure() }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            TonalIcon(
                icon = Icons.Filled.Lock,
                tint = MaterialTheme.colorScheme.primary,
                size = 44.dp
            )
        },
        title = { Text(title, style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Escolha um PIN de 4 a 6 dígitos. Ele será pedido para remover sites, desligar bloqueios ou mudar regras.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = sanitizePin(it)
                        error = null
                    },
                    label = { Text("Novo PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Next
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = sanitizePin(it)
                        error = null
                    },
                    label = { Text("Confirmar PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    isError = error != null,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = if (deviceSecure) {
                        "Se esquecer o PIN, você pode recuperar usando a senha/bloqueio de tela do celular."
                    } else {
                        "Atenção: seu celular não tem bloqueio de tela configurado. Sem ele, não será possível recuperar o PIN (só limpando os dados do app)."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (deviceSecure) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length !in 4..6 -> error = "Use de 4 a 6 dígitos."
                        pin != confirm -> error = "Os PINs não são iguais."
                        else -> onConfirm(pin)
                    }
                },
                enabled = pin.length in 4..6 && confirm.isNotEmpty(),
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Salvar PIN") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Cancelar") }
        }
    )
}
