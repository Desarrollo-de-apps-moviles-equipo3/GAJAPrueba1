package com.example.gaja_prueba1.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.data.remote.BloqueoDto
import com.example.gaja_prueba1.model.BlocksRepository
import com.example.gaja_prueba1.model.Booking
import com.example.gaja_prueba1.model.BookingsRepository
import com.example.gaja_prueba1.model.RemoteBlocksRepository
import com.example.gaja_prueba1.model.RemoteReservationsRepository
import com.example.gaja_prueba1.model.SpaceAvailability
import com.example.gaja_prueba1.model.RemoteSpacesRepository
import com.example.gaja_prueba1.model.Space
import com.example.gaja_prueba1.model.SpacesRepository
import com.example.gaja_prueba1.model.filterSpaces
import com.example.gaja_prueba1.validation.ReservationValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CalendarMode(val label: String) { Semana("Semana"), Mes("Mes") }

/** Edición de un día del admin: [checked] son los horarios que quedarán bloqueados al guardar. */
data class DayEditorState(
    val day: String,
    val checked: Set<String>,
    val reason: String = "",
    val isSaving: Boolean = false
)

data class CalendarUiState(
    val isLoading: Boolean = true,
    /** Recarga hecha al tirar hacia abajo, con datos ya en pantalla. */
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val isLoadingAvailability: Boolean = false,
    val availabilityError: String? = null,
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
    private val bookingsRepository: BookingsRepository? = null,
    private val occupied: suspend (String, String) -> Set<String> =
        RemoteReservationsRepository()::horariosOcupados
) : ViewModel() {

    private var refreshJob: Job? = null
    private var availabilityJob: Job? = null

    protected val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    /** Pide espacios y bloqueos al servicio. La pantalla lo llama cada vez que se abre el Calendario. */
    fun refresh() {
        refreshJob?.cancel()
        availabilityJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.spaces.isEmpty(),
                    isRefreshing = it.spaces.isNotEmpty(),
                    errorMessage = null,
                    availabilityError = null,
                    isLoadingAvailability = bookingsRepository == null,
                    nowMillis = System.currentTimeMillis()
                )
            }
            try {
                // Espacios y bloqueos vienen del servicio de espacios; las reservas, del de reservas.
                val (spaces, blocks, bookings) = coroutineScope {
                    val s = async { spacesRepository.getSpaces() }
                    val b = async { blocksRepository.getAll() }
                    val r = async { bookingsRepository?.getActive().orEmpty() }
                    Triple(s.await(), b.await(), r.await())
                }
                _uiState.update { state ->
                    val stillValid = state.selectedSpaceId
                        ?.takeIf { id -> spaces.any { it.id == id && it.available } }
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        spaces = spaces,
                        blocks = blocks,
                        reservations = bookings,
                        selectedSpaceId = stillValid ?: spaces.firstOrNull { it.available }?.id
                    )
                }
                loadAvailability()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingAvailability = false,
                        errorMessage = "No pudimos cargar la disponibilidad. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun onQueryChange(value: String) = _uiState.update { it.copy(query = value) }

    fun onSelectSpace(id: String) {
        _uiState.update { it.copy(selectedSpaceId = id, selectedDay = null) }
        loadAvailability()
    }

    fun onModeChange(mode: CalendarMode) {
        if (_uiState.value.mode == mode) return
        _uiState.update { it.copy(mode = mode) }
        loadAvailability()
    }

    fun onPrevious() = changePeriod(-1)

    fun onNext() = changePeriod(1)

    private fun changePeriod(step: Int) {
        _uiState.update {
            if (it.mode == CalendarMode.Semana) it.copy(weekOffset = it.weekOffset + step)
            else it.copy(monthOffset = it.monthOffset + step, selectedDay = null)
        }
        loadAvailability()
    }

    private fun loadAvailability() {
        if (bookingsRepository != null) return
        availabilityJob?.cancel()
        val state = _uiState.value
        val space = state.selectedSpace
        if (space == null || state.isLoading || state.isRefreshing || state.errorMessage != null) {
            _uiState.update { it.copy(isLoadingAvailability = false) }
            return
        }

        val days = when (state.mode) {
            CalendarMode.Semana -> SpaceAvailability.weekDays(state.nowMillis, state.weekOffset)
            CalendarMode.Mes -> SpaceAvailability.monthGrid(state.nowMillis, state.monthOffset).cells.filterNotNull()
        }.filter { it >= state.todayIso }

        _uiState.update { it.copy(isLoadingAvailability = true, availabilityError = null, reservations = emptyList()) }
        availabilityJob = viewModelScope.launch {
            try {
                val bookings = days.chunked(4).flatMap { batch ->
                    coroutineScope {
                        batch.map { day ->
                            async { occupied(day, space.name).map { Booking(space.name, day, it, "") } }
                        }.awaitAll().flatten()
                    }
                }
                _uiState.update { it.copy(isLoadingAvailability = false, reservations = bookings) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isLoadingAvailability = false, availabilityError = "No pudimos consultar los horarios ocupados.")
                }
            }
        }
    }

    fun onSelectDay(isoDate: String) = _uiState.update { it.copy(selectedDay = isoDate) }
}
