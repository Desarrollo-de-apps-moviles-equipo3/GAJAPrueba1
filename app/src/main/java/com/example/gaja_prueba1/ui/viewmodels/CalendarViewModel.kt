package com.example.gaja_prueba1.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.data.remote.BloqueoDto
import com.example.gaja_prueba1.model.BlocksRepository
import com.example.gaja_prueba1.model.Booking
import com.example.gaja_prueba1.model.BookingsRepository
import com.example.gaja_prueba1.model.RemoteBlocksRepository
import com.example.gaja_prueba1.model.RemoteBookingsRepository
import com.example.gaja_prueba1.model.RemoteSpacesRepository
import com.example.gaja_prueba1.model.Space
import com.example.gaja_prueba1.model.SpaceAvailability
import com.example.gaja_prueba1.model.SpacesRepository
import com.example.gaja_prueba1.model.filterSpaces
import com.example.gaja_prueba1.validation.ReservationValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

private data class CalendarLoadResult(
    val spaces: List<Space>,
    val blocks: List<BloqueoDto>,
    val bookings: List<Booking>,
    val myBookings: List<Booking>
)

enum class CalendarMode(val label: String) { Semana("Semana"), Mes("Mes") }

/** Edición de un día del admin: [checked] son los horarios que quedarán bloqueados al guardar. */
data class DayEditorState(
    val day: String,
    val checked: Set<String>,
    val reason: String = "",
    val isSaving: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null
)

data class CalendarUiState(
    val isLoading: Boolean = true,
    /** Recarga hecha al tirar hacia abajo, con datos ya en pantalla. */
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val spaces: List<Space> = emptyList(),
    val blocks: List<BloqueoDto> = emptyList(),
    val reservations: List<Booking> = emptyList(),
    val query: String = "",
    val selectedSpaceId: String? = null,
    val mode: CalendarMode = CalendarMode.Semana,
    val weekOffset: Int = 0,
    val monthOffset: Int = 0,
    val selectedDay: String? = null,
    val editor: DayEditorState? = null,
    val message: String? = null,
    val nowMillis: Long = System.currentTimeMillis()
) {
    /** Solo los espacios habilitados: los deshabilitados no se pueden reservar. */
    val bookable: List<Space> get() = spaces.filter { it.available }
    val results: List<Space> get() = filterSpaces(bookable, query)
    val selectedSpace: Space? get() = bookable.firstOrNull { it.id == selectedSpaceId }
    val todayIso: String get() = ReservationValidator.toIsoDate(nowMillis)
}

/** Calendario del usuario. [AdminAgendaViewModel] lo extiende para agregar el bloqueo de horarios. */
open class CalendarViewModel(
    private val spacesRepository: SpacesRepository = RemoteSpacesRepository(),
    protected val blocksRepository: BlocksRepository = RemoteBlocksRepository(),
    protected val bookingsRepository: BookingsRepository = RemoteBookingsRepository()
) : ViewModel() {

    protected val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()
    private var userEmail: String? = null
    private var refreshJob: Job? = null

    fun setUserEmail(email: String) {
        userEmail = email.trim().takeIf { it.isNotEmpty() }
    }

    /** Pide espacios y bloqueos al servicio. La pantalla lo llama cada vez que se abre el Calendario. */
    fun refresh() {
        refreshJob?.cancel()
        val nowMillis = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                isLoading = it.spaces.isEmpty(),
                isRefreshing = it.spaces.isNotEmpty(),
                errorMessage = null,
                nowMillis = nowMillis
            )
        }
        val requestState = _uiState.value
        val visibleDates = when (requestState.mode) {
            CalendarMode.Semana -> SpaceAvailability.weekDays(nowMillis, requestState.weekOffset)
            CalendarMode.Mes -> SpaceAvailability.monthGrid(nowMillis, requestState.monthOffset).cells.filterNotNull()
        }
        val fromDate = visibleDates.first()
        val untilDate = visibleDates.last()
        val email = userEmail

        refreshJob = viewModelScope.launch {
            try {
                // Las reservas de agenda no incluyen datos del dueño; las propias se consultan por separado.
                val loaded = coroutineScope {
                    val s = async { spacesRepository.getSpaces() }
                    val b = async { blocksRepository.getAll() }
                    val r = async { bookingsRepository.getAvailability(fromDate, untilDate) }
                    val mine = async { email?.let { bookingsRepository.getMine(it) }.orEmpty() }
                    CalendarLoadResult(s.await(), b.await(), r.await(), mine.await())
                }
                val allBookings = (loaded.bookings + loaded.myBookings)
                    .groupBy { Triple(it.space, it.date, it.timeSlot) }
                    .values
                    .map { entries ->
                        val belongsToUser = email != null && entries.any {
                            it.ownerEmail?.equals(email, ignoreCase = true) == true
                        }
                        entries.first().copy(
                            isMine = belongsToUser || entries.any(Booking::isMine)
                        )
                    }
                _uiState.update { state ->
                    val stillValid = state.selectedSpaceId
                        ?.takeIf { id -> loaded.spaces.any { it.id == id && it.available } }
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        spaces = loaded.spaces,
                        blocks = loaded.blocks,
                        reservations = allBookings,
                        selectedSpaceId = stillValid ?: loaded.spaces.firstOrNull { it.available }?.id
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("GAJA_ESPACIOS", "No se pudo cargar el calendario", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = "No pudimos cargar la disponibilidad. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun onQueryChange(value: String) = _uiState.update { it.copy(query = value) }

    fun onSelectSpace(id: String) = _uiState.update { it.copy(selectedSpaceId = id, selectedDay = null) }

    fun onModeChange(mode: CalendarMode) {
        _uiState.update { it.copy(mode = mode, selectedDay = null) }
        refresh()
    }

    fun onPrevious() {
        _uiState.update {
            if (it.mode == CalendarMode.Semana) it.copy(weekOffset = it.weekOffset - 1, selectedDay = null)
            else it.copy(monthOffset = it.monthOffset - 1, selectedDay = null)
        }
        refresh()
    }

    fun onNext() {
        _uiState.update {
            if (it.mode == CalendarMode.Semana) it.copy(weekOffset = it.weekOffset + 1, selectedDay = null)
            else it.copy(monthOffset = it.monthOffset + 1, selectedDay = null)
        }
        refresh()
    }

    fun onSelectDay(isoDate: String) = _uiState.update { it.copy(selectedDay = isoDate) }
}
