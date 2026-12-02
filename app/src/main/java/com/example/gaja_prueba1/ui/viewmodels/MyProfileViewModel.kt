package com.example.gaja_prueba1.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.data.remote.NotificationPreferencesDto
import com.example.gaja_prueba1.data.remote.ReservationResponse
import com.example.gaja_prueba1.model.ProfileActivity
import com.example.gaja_prueba1.model.RemoteReservationsRepository
import com.example.gaja_prueba1.model.RemoteUsuariosRepository
import com.example.gaja_prueba1.model.Usuario
import com.example.gaja_prueba1.model.UsuarioException
import com.example.gaja_prueba1.model.UsuariosRepository
import com.example.gaja_prueba1.validation.ProfileValidator
import com.example.gaja_prueba1.validation.UserValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Campos de "Datos personales". El correo y el rol no se editan: los define el administrador. */
data class PersonalDataForm(
    val nombre: String = "",
    val telefono: String = "",
    val institucion: String = "",
    val nombreError: String? = null,
    val telefonoError: String? = null,
    val institucionError: String? = null,
    val isSaving: Boolean = false
)

data class PasswordForm(
    val actual: String = "",
    val nueva: String = "",
    val confirmacion: String = "",
    val actualError: String? = null,
    val nuevaError: String? = null,
    val confirmacionError: String? = null,
    val isSaving: Boolean = false
)

data class MyProfileUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val user: Usuario? = null,
    val personal: PersonalDataForm = PersonalDataForm(),
    val password: PasswordForm = PasswordForm(),
    val notifications: NotificationPreferencesDto = NotificationPreferencesDto(),
    val isSavingNotifications: Boolean = false,
    val message: String? = null
) {
    val hasNotificationChanges: Boolean
        get() = user != null && notifications != user.toNotificationPreferences()
}

private fun Usuario.toNotificationPreferences() =
    NotificationPreferencesDto(notifReservas, notifAlertas, notifCorreo, notifRecordatorios)

data class ProfileActivityUiState(
    val isLoading: Boolean = true,
    val data: ProfileActivity? = null,
    val error: String? = null
)

/**
 * Perfil de la persona que tiene la sesión abierta: datos personales, contraseña y notificaciones.
 * Todo se guarda en el servicio de usuarios, así que sigue ahí después de cerrar la app.
 */
class MyProfileViewModel(
    private val repository: UsuariosRepository = RemoteUsuariosRepository(),
    private val reservations: suspend (String) -> List<ReservationResponse> =
        RemoteReservationsRepository()::listarPorUsuario
) : ViewModel() {

    private var profileLoad: Job? = null
    private var activityLoad: Job? = null

    private val _activity = MutableStateFlow(ProfileActivityUiState())
    val activity: StateFlow<ProfileActivityUiState> = _activity.asStateFlow()

    private val _uiState = MutableStateFlow(MyProfileUiState())
    val uiState: StateFlow<MyProfileUiState> = _uiState.asStateFlow()

    /** Busca el perfil con el correo de la sesión. La pantalla lo llama cada vez que se abre. */
    fun load(email: String) {
        val current = _uiState.value
        if (current.user?.email.equals(email.trim(), ignoreCase = true) &&
            (current.personal.isSaving || current.password.isSaving || current.isSavingNotifications)
        ) return

        profileLoad?.cancel()
        _uiState.update { state ->
            val fresh = if (state.user?.email.equals(email.trim(), ignoreCase = true)) state else MyProfileUiState()
            fresh.copy(isLoading = true, errorMessage = null)
        }
        profileLoad = viewModelScope.launch {
            try {
                val user = repository.getByEmail(email)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        user = user,
                        personal = user.toPersonalForm(),
                        notifications = user.toNotificationPreferences()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = (e as? UsuarioException)?.message
                            ?: "No pudimos cargar tu perfil. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun loadActivity(email: String) {
        activityLoad?.cancel()
        _activity.value = ProfileActivityUiState()
        activityLoad = viewModelScope.launch {
            try {
                val result = ProfileActivity.from(reservations(email.trim()))
                _activity.value = ProfileActivityUiState(isLoading = false, data = result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _activity.value = ProfileActivityUiState(
                    isLoading = false,
                    error = "No pudimos cargar tu actividad. Inténtalo de nuevo."
                )
            }
        }
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    private fun Usuario.toPersonalForm() =
        PersonalDataForm(nombre = nombre, telefono = telefono, institucion = institucion)

    // ---------- Datos personales ----------

    fun onNameChange(value: String) = updatePersonal { it.copy(nombre = value, nombreError = null) }
    fun onPhoneChange(value: String) = updatePersonal { it.copy(telefono = value, telefonoError = null) }
    fun onInstitutionChange(value: String) = updatePersonal { it.copy(institucion = value, institucionError = null) }

    private fun updatePersonal(change: (PersonalDataForm) -> PersonalDataForm) =
        _uiState.update { it.copy(personal = change(it.personal)) }

    /** Vuelve a mostrar lo guardado (al salir de la pantalla sin guardar). */
    fun onDiscardPersonal() = _uiState.update { state ->
        if (state.personal.isSaving) state
        else state.copy(personal = state.user?.toPersonalForm() ?: PersonalDataForm())
    }

    fun onSavePersonal() {
        val state = _uiState.value
        val user = state.user ?: return
        val form = state.personal
        if (form.isSaving) return

        val checked = form.copy(
            nombreError = UserValidator.validateName(form.nombre),
            telefonoError = UserValidator.validatePhone(form.telefono),
            institucionError = UserValidator.validateInstitution(form.institucion, user.rol)
        )
        if (checked.nombreError != null || checked.telefonoError != null || checked.institucionError != null) {
            _uiState.update { it.copy(personal = checked) }
            return
        }

        updatePersonal { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val updated = repository.update(user.id, form.nombre, form.telefono, form.institucion)
                _uiState.update {
                    it.copy(user = updated, personal = updated.toPersonalForm(), message = "Datos guardados")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updatePersonal { it.copy(isSaving = false) }
                _uiState.update {
                    it.copy(message = (e as? UsuarioException)?.message ?: "No pudimos guardar tus datos")
                }
            }
        }
    }

    // ---------- Cambiar contraseña ----------

    fun onCurrentPasswordChange(value: String) = updatePassword { it.copy(actual = value, actualError = null) }
    fun onNewPasswordChange(value: String) = updatePassword { it.copy(nueva = value, nuevaError = null) }
    fun onConfirmPasswordChange(value: String) =
        updatePassword { it.copy(confirmacion = value, confirmacionError = null) }

    private fun updatePassword(change: (PasswordForm) -> PasswordForm) =
        _uiState.update { it.copy(password = change(it.password)) }

    fun onClearPassword() = updatePassword { PasswordForm(isSaving = it.isSaving) }

    fun onSavePassword() {
        val state = _uiState.value
        val user = state.user ?: return
        val form = state.password
        if (form.isSaving) return

        val checked = form.copy(
            actualError = ProfileValidator.validateCurrentPassword(form.actual),
            nuevaError = ProfileValidator.validateNewPassword(form.nueva, form.actual),
            confirmacionError = ProfileValidator.validateConfirmation(form.nueva, form.confirmacion)
        )
        if (checked.actualError != null || checked.nuevaError != null || checked.confirmacionError != null) {
            _uiState.update { it.copy(password = checked) }
            return
        }

        updatePassword { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                repository.changePassword(user.id, form.actual, form.nueva)
                _uiState.update { it.copy(password = PasswordForm(), message = "Contraseña actualizada") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UsuarioException) {
                if (e.message == "La contraseña actual no es correcta") {
                    updatePassword { it.copy(isSaving = false, actualError = e.message) }
                } else {
                    _uiState.update {
                        it.copy(password = it.password.copy(isSaving = false), message = e.message)
                    }
                }
            } catch (e: Exception) {
                updatePassword { it.copy(isSaving = false) }
                _uiState.update { it.copy(message = "No pudimos cambiar la contraseña") }
            }
        }
    }

    // ---------- Notificaciones ----------

    fun onReservationAlertsChange(enabled: Boolean) = editNotifications { it.copy(notifReservas = enabled) }
    fun onAlertsChange(enabled: Boolean) = editNotifications { it.copy(notifAlertas = enabled) }
    fun onEmailAlertsChange(enabled: Boolean) = editNotifications { it.copy(notifCorreo = enabled) }
    fun onReminderAlertsChange(enabled: Boolean) = editNotifications { it.copy(notifRecordatorios = enabled) }

    private fun editNotifications(edit: (NotificationPreferencesDto) -> NotificationPreferencesDto) {
        _uiState.update { if (it.isSavingNotifications) it else it.copy(notifications = edit(it.notifications)) }
    }

    fun onDiscardNotifications() = _uiState.update { state ->
        if (state.isSavingNotifications || state.user == null) state
        else state.copy(notifications = state.user.toNotificationPreferences())
    }

    fun onSaveNotifications() {
        val state = _uiState.value
        val user = state.user ?: return
        if (state.isSavingNotifications || !state.hasNotificationChanges) return

        _uiState.update { it.copy(isSavingNotifications = true) }
        viewModelScope.launch {
            try {
                val updated = repository.updatePreferences(user.id, state.notifications)
                _uiState.update {
                    it.copy(
                        user = updated,
                        notifications = updated.toNotificationPreferences(),
                        isSavingNotifications = false,
                        message = "Preferencias guardadas"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSavingNotifications = false,
                        message = (e as? UsuarioException)?.message ?: "No pudimos guardar tus preferencias"
                    )
                }
            }
        }
    }
}
