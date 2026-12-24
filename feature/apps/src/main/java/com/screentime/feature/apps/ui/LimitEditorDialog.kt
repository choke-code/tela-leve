package com.screentime.feature.apps.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.screentime.core.ui.component.FilterChip

/**
 * Dialogo para definir/editar o limite diario de um app.
 * Recebe minutos e devolve minutos (0 = sem limite).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LimitEditorDialog(
    title: String = "Limite diário",
    initialMinutes: Int = 60,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val safeInitial = initialMinutes.coerceAtLeast(0)
    var hoursText by remember { mutableStateOf((safeInitial / 60).toString()) }
    var minutesText by remember { mutableStateOf((safeInitial % 60).toString()) }

    val hours = hoursText.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minutes = minutesText.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val totalMinutes = hours * 60 + minutes
    val colors = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title, style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Quanto tempo esse app pode ser usado por dia?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { new ->
                            if (new.length <= 2 && new.all { it.isDigit() }) hoursText = new
                        },
                        label = { Text("Horas") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { new ->
                            if (new.length <= 2 && new.all { it.isDigit() }) minutesText = new
                        },
                        label = { Text("Minutos") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "ATALHOS",
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = colors.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 120, 180).forEach { preset ->
                        FilterChip(
                            text = if (preset < 60) "${preset}min" else "${preset / 60}h",
                            selected = totalMinutes == preset,
                            onClick = {
                                hoursText = (preset / 60).toString()
                                minutesText = (preset % 60).toString()
                            }
                        )
                    }
                }

                if (totalMinutes > 0) {
                    Text(
                        text = "Limite: ${totalMinutes / 60}h ${totalMinutes % 60}min por dia",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = colors.onSurface
                    )
                } else {
                    Text(
                        text = "Defina pelo menos 1 minuto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(totalMinutes) },
                enabled = totalMinutes > 0
            ) { Text("Salvar", style = MaterialTheme.typography.labelLargeEmphasized) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
