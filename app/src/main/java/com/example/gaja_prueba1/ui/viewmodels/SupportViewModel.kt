package com.example.gaja_prueba1.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.data.remote.ReservationResponse
import com.example.gaja_prueba1.model.RemoteReservationsRepository
import com.example.gaja_prueba1.model.RemoteSupportRepository
import com.example.gaja_prueba1.model.SupportException
import com.example.gaja_prueba1.model.SupportRepository
import com.example.gaja_prueba1.model.SupportRequest
import com.example.gaja_prueba1.model.SupportContact
import com.example.gaja_prueba1.validation.ProfileValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val MAX_SUPPORT_SUBJECT = 100

data class NewRequestForm(
    val subject: String = "",
    val subjectError: String? = null,
    val reservationId: Long? = null,
    val category: String = "",
    val description: String = "",
    val categoryError: String? = null,
    val descriptionError: String? = null,
    val isSaving: Boolean = false
)

data class SupportUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val requests: List<SupportRequest> = emptyList(),
    val previousRequests: List<SupportRequest> = emptyList(),
    val previousError: Boolean = false,
    val isLoadingPrevious: Boolean = false,
    val reservations: List<ReservationResponse> = emptyList(),
    val isLoadingReservations: Boolean = false,
    val reservationsError: Boolean = false,
    val form: NewRequestForm = NewRequestForm(),
    val sentCode: String? = null,
    val contact: SupportContact? = null,
    val message: String? = null
) {
    val sent: Boolean get() = sentCode != null
}

/** "Ayuda y soporte": las solicitudes que la persona envió y el formulario para crear una nueva. */
class SupportViewModel(
    private val repository: SupportRepository = RemoteSupportRepository(),
    private val listReservations: suspend (String) -> List<ReservationResponse> =
        RemoteReservationsRepository()::listarPorUsuario
) : ViewModel() {

    private val _uiState = MutableStateFlow(SupportUiState())
    val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

    private var loadedFor: String? = null
    private var trackingLoad: Job? = null
    private var reservationLoad: Job? = null
    private var submission: Job? = null

    private fun useAccount(email: String) {
        if (loadedFor != null && !loadedFor.equals(email, ignoreCase = true)) {
            trackingLoad?.cancel()
            reservationLoad?.cancel()
            submission?.cancel()
            _uiState.value = SupportUiState()
        }
        loadedFor = email
    }

    fun loadContact() {
        viewModelScope.launch {
            try {
                val contact = repository.contact()
                _uiState.update { it.copy(contact = contact) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Si falla, simplemente no se muestra el contacto.
            }
        }
    }

    fun load(email: String) {
        useAccount(email)
        trackingLoad?.cancel()
        _uiState.update { it.copy(isLoading = true, errorMessage = null, previousError = false, isLoadingPrevious = true) }
        trackingLoad = viewModelScope.launch {
            launch {
                try {
                    val requests = repository.previous(email)
                    _uiState.update { it.copy(previousRequests = requests, isLoadingPrevious = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _uiState.update { it.copy(previousError = true, isLoadingPrevious = false) }
                }
            }
            try {
                val requests = repository.mine()
                _uiState.update { it.copy(isLoading = false, requests = requests) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = (e as? SupportException)?.message
                        ?: "No pudimos cargar tus solicitudes. Inténtalo de nuevo.")
                }
            }
        }
    }

    fun loadReservations(email: String) {
        useAccount(email)
        reservationLoad?.cancel()
        _uiState.update { it.copy(isLoadingReservations = true, reservationsError = false) }
        reservationLoad = viewModelScope.launch {
            try {
                val reservations = listReservations(email.trim())
                _uiState.update { it.copy(reservations = reservations, isLoadingReservations = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingReservations = false, reservationsError = true) }
            }
        }
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    fun onSentHandled() = _uiState.update { it.copy(sentCode = null) }

    // ---------- Nueva solicitud ----------

    fun onNewRequest() = _uiState.update {
        if (it.form.isSaving) it else it.copy(form = NewRequestForm(), sentCode = null, message = null)
    }

    fun onSubjectChange(value: String) =
        updateForm { it.copy(subject = value.take(MAX_SUPPORT_SUBJECT), subjectError = null) }

    fun onReservationChange(id: Long?) = updateForm { it.copy(reservationId = id) }

    fun onCategoryChange(value: String) = updateForm { it.copy(category = value, categoryError = null) }

    fun onDescriptionChange(value: String) = updateForm {
        it.copy(description = value.take(ProfileValidator.MAX_REQUEST_LENGTH), descriptionError = null)
    }

    private fun updateForm(change: (NewRequestForm) -> NewRequestForm) =
        _uiState.update { it.copy(form = change(it.form)) }

    fun onSend(email: String) {
        useAccount(email)
        val form = _uiState.value.form
        if (form.isSaving || _uiState.value.sent) return

        val checked = form.copy(
            subjectError = if (form.subject.isBlank()) "Escribe un asunto" else null,
            categoryError = ProfileValidator.validateRequestCategory(form.category),
            descriptionError = ProfileValidator.validateRequestDescription(form.description)
        )
        if (checked.subjectError != null || checked.categoryError != null || checked.descriptionError != null) {
            _uiState.update { it.copy(form = checked) }
            return
        }

        trackingLoad?.cancel()
        _uiState.update { it.copy(form = form.copy(isSaving = true), isLoading = false, message = null) }
        submission = viewModelScope.launch {
            try {
                val request = repository.create(form.subject, form.category, form.description, form.reservationId)
                _uiState.update {
                    it.copy(
                        requests = listOf(request) + it.requests.filterNot { prior -> prior.id == request.id },
                        form = NewRequestForm(),
                        sentCode = request.code,
                        message = "Solicitud enviada"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateForm { it.copy(isSaving = false) }
                _uiState.update {
                    it.copy(message = (e as? SupportException)?.message ?: "No pudimos enviar la solicitud")
                }
            }
        }
    }
}
