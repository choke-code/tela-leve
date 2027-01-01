package com.screentime.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.screentime.core.common.formatTimeOfDayMinutes

/**
 * Seletor de horario (hora + minuto em passos de 5 min) em dialogo Material 3.
 * Compacto o suficiente para caber em telas pequenas sem cortar o relogio.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimeOfDayPickerDialog(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val normalized = ((initialMinutes % 1440) + 1440) % 1440
    var hour by remember { mutableStateOf(normalized / 60) }
    var minute by remember { mutableStateOf(((normalized % 60) / 5) * 5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = formatTimeOfDayMinutes(hour * 60 + minute),
                    style = MaterialTheme.typography.displayMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TimeStepperColumn(
                        label = "Hora",
                        value = hour.toString().padStart(2, '0'),
                        modifier = Modifier.weight(1f),
                        onDecrement = { hour = (hour + 23) % 24 },
                        onIncrement = { hour = (hour + 1) % 24 }
                    )
                    TimeStepperColumn(
                        label = "Minuto",
                        value = minute.toString().padStart(2, '0'),
                        modifier = Modifier.weight(1f),
                        onDecrement = { minute = (minute + 55) % 60 },
                        onIncrement = { minute = (minute + 5) % 60 }
                    )
                }
                Text(
                    text = "Os minutos vão de 5 em 5.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(hour * 60 + minute) },
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Salvar") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialShapes.Pill.toShape()
            ) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimeStepperColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMediumEmphasized,
            color = colors.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OutlinedButton(
                onClick = onDecrement,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp)
            ) { Text("-", style = MaterialTheme.typography.titleLargeEmphasized) }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(34.dp)
            )
            OutlinedButton(
                onClick = onIncrement,
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp)
            ) { Text("+", style = MaterialTheme.typography.titleLargeEmphasized) }
        }
    }
}
