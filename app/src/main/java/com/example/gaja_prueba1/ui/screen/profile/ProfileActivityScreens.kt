package com.example.gaja_prueba1.ui.screen.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.gaja_prueba1.ui.components.ServiceLoading
import com.example.gaja_prueba1.model.ProfileHistoryEntry
import com.example.gaja_prueba1.model.ProfileHistoryStatus
import com.example.gaja_prueba1.ui.components.GajaCard
import com.example.gaja_prueba1.ui.components.GajaChipTone
import com.example.gaja_prueba1.ui.components.GajaStatusChip
import com.example.gaja_prueba1.ui.theme.EspaciosPalette
import com.example.gaja_prueba1.ui.viewmodels.ProfileActivityUiState

@Composable
fun ProfileActivitySummary(state: ProfileActivityUiState, onRetry: () -> Unit, onHistory: () -> Unit) {
    Text("Mi actividad", color = EspaciosPalette.Navy, style = MaterialTheme.typography.titleSmall)
    GajaCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            when {
                state.isLoading || state.error != null -> ActivityFeedback(state, onRetry)
                state.data != null -> {
                    val data = state.data
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
                        ActivityCount(data.requests, "Solicitudes", Modifier.weight(1f))
                        ActivityCount(data.used, "Usadas", Modifier.weight(1f))
                        ActivityCount(data.cancelled, "Canceladas", Modifier.weight(1f))
                        ActivityCount(data.rejected, "Rechazadas", Modifier.weight(1f))
                    }
                    TextButton(onClick = onHistory, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Ver historial")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityCount(count: Int, label: String, modifier: Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = EspaciosPalette.Navy)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ProfileHistoryScreen(state: ProfileActivityUiState, onBack: () -> Unit, onRetry: () -> Unit) {
    val history = state.data?.history.orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(EspaciosPalette.Cream).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("‹ Volver") }
            Text(
                "Historial de reservas",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = EspaciosPalette.Navy
            )
        }
        when {
            state.isLoading || state.error != null -> item { ActivityFeedback(state, onRetry) }
            history.isEmpty() -> item { Text("Aún no hay reservas usadas, canceladas o rechazadas.") }
            else -> items(history, key = { it.reservation.id }) { HistoryCard(it) }
        }
    }
}

@Composable
private fun ActivityFeedback(state: ProfileActivityUiState, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
        if (state.isLoading) {
            ServiceLoading("Cargando tu actividad…")
        } else if (state.error != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                TextButton(onClick = onRetry) { Text("Reintentar") }
            }
        }
    }
}

@Composable
private fun HistoryCard(entry: ProfileHistoryEntry) {
    val reservation = entry.reservation
    val tone = when (entry.status) {
        ProfileHistoryStatus.Used -> GajaChipTone.Success
        ProfileHistoryStatus.Cancelled -> GajaChipTone.Neutral
        ProfileHistoryStatus.Rejected -> GajaChipTone.Danger
    }
    GajaCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(reservation.espacio, style = MaterialTheme.typography.titleSmall)
                val date = reservation.fecha.split("-").asReversed().joinToString("/")
                Text("$date · ${reservation.horario}", style = MaterialTheme.typography.bodySmall)
            }
            GajaStatusChip(entry.status.label, tone = tone)
        }
    }
}
