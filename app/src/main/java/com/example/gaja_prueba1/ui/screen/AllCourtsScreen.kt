package com.example.gaja_prueba1.ui.screen

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gaja_prueba1.model.AvailabilityPeriod
import com.example.gaja_prueba1.model.BookingSeason
import com.example.gaja_prueba1.model.RemoteBlocksRepository
import com.example.gaja_prueba1.model.RemoteReservationsRepository
import com.example.gaja_prueba1.model.Space
import com.example.gaja_prueba1.model.SpaceSearchAvailability
import com.example.gaja_prueba1.model.filterSpaces
import com.example.gaja_prueba1.model.normalizeText
import com.example.gaja_prueba1.ui.components.GajaFilterChip
import kotlinx.coroutines.CancellationException
import com.example.gaja_prueba1.ui.theme.EspaciosPalette

@Composable
fun AllCourtsScreen(
    spaces: List<Space>,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    onBack: () -> Unit,
    onReserveClick: (Space, String) -> Unit,
    categories: List<String> = emptyList(),
    initialCategory: String? = null,
    initialQuery: String = ""
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var category by rememberSaveable { mutableStateOf(initialCategory) }
    var period by rememberSaveable { mutableStateOf(AvailabilityPeriod.Today) }
    var season by rememberSaveable { mutableStateOf(BookingSeason.All) }
    var selectedSpaceId by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }

    val availableCategories = remember(categories, spaces) {
        (categories + spaces.map { it.category }).filter { it.isNotBlank() }.distinctBy(::normalizeText)
    }
    val activeCategory = category?.takeIf { name ->
        availableCategories.any { normalizeText(it) == normalizeText(name) }
    }
    val availability = remember {
        val reservations = RemoteReservationsRepository()
        val blocks = RemoteBlocksRepository()
        SpaceSearchAvailability(reservations::reglas, blocks::getAll, reservations::horariosOcupados)
    }
    var freeDays by remember(spaces, period, season, retry, isLoading, errorMessage) {
        mutableStateOf<Map<String, String>?>(null)
    }
    var availabilityError by remember(spaces, period, season, retry, isLoading, errorMessage) {
        mutableStateOf(false)
    }
    LaunchedEffect(spaces, period, season, retry, isLoading, errorMessage) {
        if (!isLoading && errorMessage == null) {
            try {
                freeDays = availability.firstAvailableDays(spaces, period, season)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                availabilityError = true
            }
        }
    }
    val days = freeDays.orEmpty()
    val matches = filterSpaces(spaces, query, activeCategory).filter { it.id in days }
    val selectedSpace = matches.firstOrNull { it.id == selectedSpaceId }
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EspaciosPalette.Cream)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 18.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = EspaciosPalette.Steel
                )
            }
            Text(
                text = "Buscar espacio",
                color = EspaciosPalette.Navy,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar por nombre") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Borrar búsqueda")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
        )
        SearchFilterRow("Actividad", listOf("Todas") + availableCategories,
            activeCategory?.let { selected ->
                availableCategories.indexOfFirst { normalizeText(it) == normalizeText(selected) } + 1
            } ?: 0
        ) { index -> category = availableCategories.getOrNull(index - 1) }
        SearchFilterRow("Disponibilidad", AvailabilityPeriod.entries.map { it.label }, period.ordinal) {
            period = AvailabilityPeriod.entries[it]
        }
        SearchFilterRow("Época del año", BookingSeason.entries.map { it.label }, season.ordinal) {
            season = BookingSeason.entries[it]
        }

        if (isLoading || (errorMessage == null && !availabilityError && freeDays == null)) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = EspaciosPalette.Navy)
            }
        } else if (errorMessage != null) {
            OfflineErrorScreen(
                message = errorMessage,
                onRetry = onRetry,
                modifier = Modifier.weight(1f)
            )
        } else if (availabilityError) {
            OfflineErrorScreen(
                message = "No pudimos consultar los horarios disponibles.",
                onRetry = { retry++ },
                modifier = Modifier.weight(1f)
            )
        } else if (matches.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (spaces.isEmpty()) "Aún no hay espacios registrados."
                    else "No hay espacios disponibles con estos filtros.",
                    color = EspaciosPalette.Slate,
                    fontSize = 13.sp
                )
            }
        } else {
            Text(
                text = if (matches.size == 1) "1 espacio disponible" else "${matches.size} espacios disponibles",
                style = MaterialTheme.typography.bodySmall,
                color = EspaciosPalette.Slate,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(matches, key = { it.id }) { space ->
                    CourtSelectionCard(
                        space = space,
                        selected = selectedSpaceId == space.id,
                        onClick = { if (space.available) selectedSpaceId = space.id }
                    )
                }
            }
        }

        Button(
            onClick = { selectedSpace?.let { onReserveClick(it, days.getValue(it.id)) } },
            enabled = selectedSpace != null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .height(48.dp),
            shape = RoundedCornerShape(9.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = EspaciosPalette.Navy,
                contentColor = EspaciosPalette.White,
                disabledContainerColor = EspaciosPalette.Navy.copy(alpha = 0.45f),
                disabledContentColor = EspaciosPalette.White
            )
        ) {
            Text("Ver horarios", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun SearchFilterRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)) {
        Text(label, color = EspaciosPalette.Slate, style = MaterialTheme.typography.bodySmall)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEachIndexed { index, option ->
                GajaFilterChip(text = option, selected = selected == index, onClick = { onSelect(index) })
            }
        }
    }
}

@Composable
private fun CourtSelectionCard(
    space: Space,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EspaciosPalette.White)
            .border(
                width = if (selected) 1.dp else 0.6.dp,
                color = if (selected) EspaciosPalette.Steel else EspaciosPalette.Beige,
                shape = shape
            )
            .clickable(enabled = space.available, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CourtThumbnail(colorHex = space.colorHex, modifier = Modifier.size(width = 40.dp, height = 32.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = space.name,
                color = EspaciosPalette.Navy,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (space.available) space.category else "${space.category} · No disponible",
                color = EspaciosPalette.Slate,
                fontSize = 10.sp
            )
        }
        RadioButton(
            selected = selected,
            onClick = onClick,
            enabled = space.available,
            modifier = Modifier.size(32.dp),
            colors = RadioButtonDefaults.colors(
                selectedColor = EspaciosPalette.Navy,
                unselectedColor = EspaciosPalette.Steel,
                disabledUnselectedColor = EspaciosPalette.Beige
            )
        )
    }
}

@Composable
private fun CourtThumbnail(colorHex: String, modifier: Modifier = Modifier) {
    val courtColor = runCatching { Color(AndroidColor.parseColor(colorHex)) }
        .getOrDefault(EspaciosPalette.Steel)
    Canvas(modifier = modifier.clip(RoundedCornerShape(5.dp))) {
        drawRect(courtColor)
        val inset = 4.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.72f)
        drawRect(
            color = lineColor,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(width = 1.dp.toPx())
        )
        drawLine(
            color = lineColor,
            start = Offset(size.width / 2, inset),
            end = Offset(size.width / 2, size.height - inset),
            strokeWidth = 1.dp.toPx()
        )
        drawCircle(
            color = lineColor,
            radius = 4.dp.toPx(),
            center = Offset(size.width / 2, size.height / 2),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}
