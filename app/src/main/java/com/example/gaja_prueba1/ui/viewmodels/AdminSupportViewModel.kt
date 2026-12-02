package com.example.gaja_prueba1.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.model.AdminSupportRepository
import com.example.gaja_prueba1.model.RemoteSupportRepository
import com.example.gaja_prueba1.model.SupportException
import com.example.gaja_prueba1.model.SupportRequest
import com.example.gaja_prueba1.model.TicketStatus
import com.example.gaja_prueba1.model.SupportContact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SupportTicket(
    val code: String,
    val title: String,
    val author: String,
    val whenText: String,
    val message: String,
    val status: TicketStatus,
    val lastReply: String? = null,
    val id: Long = 0,
    val reservationId: Long? = null
) {
    val summary: String
        get() = when (status) {
            TicketStatus.NUEVA -> "Sin respuesta"
            TicketStatus.EN_REVISION -> message
            TicketStatus.RESUELTA -> "Respondida por el administrador"
        }
}

data class ContactInfo(val email: String, val phone: String, val hours: String)

object ContactValidator {
    fun validate(c: ContactInfo): String? = when {
        !c.email.contains("@") || c.email.trim().length < 5 -> "Ingresa un correo válido"
        c.phone.isBlank() -> "Ingresa un teléfono"
        c.hours.isBlank() -> "Ingresa el horario de atención"
        else -> null
    }
}

data class AdminSupportUiState(
    val filter: TicketStatus = TicketStatus.NUEVA,
    val tickets: List<SupportTicket> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isSaving: Boolean = false,
    val selectedCode: String? = null,
    val reply: String = "",
    val contact: ContactInfo = ContactInfo(
        "reservas@escuelamilitar.cl", "+56 2 2345 6789", "Lunes a viernes · 08:00–18:00"
    ),
    val editingContact: Boolean = false,
    val contactDraft: ContactInfo = contact,
    val contactError: String? = null,
    val message: String? = null
) {
    val visible: List<SupportTicket> get() = tickets.filter { it.status == filter }
    val selected: SupportTicket? get() = tickets.firstOrNull { it.code == selectedCode }
}

private fun SupportRequest.toTicket() = SupportTicket(
    code = code,
    title = subject,
    author = email,
    whenText = date,
    message = description,
    status = status,
    lastReply = response,
    id = id,
    reservationId = reservationId
)

class AdminSupportViewModel(
    private val repository: AdminSupportRepository = RemoteSupportRepository()
) : ViewModel() {

    private var loadJob: Job? = null

    private val _uiState = MutableStateFlow(AdminSupportUiState())
    val uiState: StateFlow<AdminSupportUiState> = _uiState.asStateFlow()

    fun load() {
        if (_uiState.value.isSaving) return
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        loadJob = viewModelScope.launch {
            try {
                val tickets = repository.all().map { it.toTicket() }
                val remote = try {
                    repository.contact()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                _uiState.update {
                    it.copy(
                        tickets = tickets,
                        isLoading = false,
                        contact = remote?.let { c -> ContactInfo(c.email, c.phone, c.hours) } ?: it.contact
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, loadError = (e as? SupportException)?.message
                        ?: "No pudimos cargar las solicitudes.")
                }
            }
        }
    }

    fun onFilter(status: TicketStatus) = _uiState.update { it.copy(filter = status) }

    fun onOpen(code: String) = _uiState.update { it.copy(selectedCode = code, reply = "") }

    fun onBack() = _uiState.update {
        if (it.isSaving) it else it.copy(selectedCode = null, editingContact = false, contactError = null)
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    // ---- Detalle de la solicitud ----
    fun onReplyChange(value: String) = _uiState.update { it.copy(reply = value.take(500)) }

    fun onSendReply() {
        val s = _uiState.value
        val ticket = s.selected ?: return
        val text = s.reply.trim()
        if (text.isEmpty() || ticket.status == TicketStatus.RESUELTA) return
        saveTicket { repository.reply(ticket.id, text) }
    }

    fun onResolve() {
        val ticket = _uiState.value.selected ?: return
        if (ticket.lastReply.isNullOrBlank() || ticket.status == TicketStatus.RESUELTA) return
        saveTicket { repository.resolve(ticket.id) }
    }

    private fun saveTicket(action: suspend () -> SupportRequest) {
        if (_uiState.value.isSaving) return
        loadJob?.cancel()
        _uiState.update { it.copy(isSaving = true, isLoading = false, message = null) }
        viewModelScope.launch {
            try {
                val updated = action().toTicket()
                val resolved = updated.status == TicketStatus.RESUELTA
                _uiState.update {
                    it.copy(
                        tickets = it.tickets.map { ticket -> if (ticket.id == updated.id) updated else ticket },
                        selectedCode = if (resolved) null else it.selectedCode,
                        filter = if (resolved) TicketStatus.RESUELTA else it.filter,
                        reply = "",
                        isSaving = false,
                        message = if (resolved) "Solicitud marcada como resuelta" else "Respuesta enviada"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, message = (e as? SupportException)?.message
                        ?: "No pudimos actualizar la solicitud.")
                }
            }
        }
    }

    // ---- Contacto visible ----
    fun onEditContact() = _uiState.update {
        it.copy(editingContact = true, contactDraft = it.contact, contactError = null)
    }

    fun onContactChange(draft: ContactInfo) = _uiState.update {
        it.copy(contactDraft = draft, contactError = null)
    }

    fun onSaveContact() {
        val draft = _uiState.value.contactDraft
        val error = ContactValidator.validate(draft)
        if (error != null) {
            _uiState.update { it.copy(contactError = error) }
            return
        }
        if (_uiState.value.isSaving) return
        val clean = draft.copy(email = draft.email.trim(), phone = draft.phone.trim(), hours = draft.hours.trim())
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val saved = repository.saveContact(SupportContact(clean.email, clean.phone, clean.hours))
                _uiState.update {
                    it.copy(
                        contact = ContactInfo(saved.email, saved.phone, saved.hours),
                        editingContact = false,
                        isSaving = false,
                        message = "Contacto actualizado"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, contactError = (e as? SupportException)?.message
                        ?: "No pudimos guardar el contacto. Inténtalo de nuevo.")
                }
            }
        }
    }
}