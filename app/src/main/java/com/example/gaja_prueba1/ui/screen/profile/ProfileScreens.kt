package com.example.gaja_prueba1.ui.screen.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gaja_prueba1.ui.components.ServiceLoading
import com.example.gaja_prueba1.ui.components.SlowServiceNotice
import com.example.gaja_prueba1.model.SUPPORT_CATEGORIES
import com.example.gaja_prueba1.model.SupportRequest
import com.example.gaja_prueba1.model.TicketStatus
import com.example.gaja_prueba1.model.SupportContact
import com.example.gaja_prueba1.ui.components.GajaButton
import com.example.gaja_prueba1.notifications.PushPermissionControl
import com.example.gaja_prueba1.ui.components.GajaCard
import com.example.gaja_prueba1.ui.components.GajaFilterChip
import com.example.gaja_prueba1.ui.components.GajaChipTone
import com.example.gaja_prueba1.ui.components.GajaSelector
import com.example.gaja_prueba1.ui.components.GajaStatusChip
import com.example.gaja_prueba1.ui.components.GajaTextField
import com.example.gaja_prueba1.ui.theme.EspaciosPalette
import com.example.gaja_prueba1.ui.viewmodels.MyProfileUiState
import com.example.gaja_prueba1.ui.viewmodels.SupportUiState
import com.example.gaja_prueba1.validation.ProfileValidator
import com.example.gaja_prueba1.validation.UserValidator

/** Marco común de las pantallas del perfil: fondo, botón "‹ Volver", título y avisos (snackbar). */
@Composable
private fun ProfileScaffold(
    title: String,
    onBack: () -> Unit,
    message: String?,
    onMessageShown: () -> Unit,
    content: @Composable () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            onMessageShown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EspaciosPalette.Cream)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = onBack) { Text("‹ Volver") }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = EspaciosPalette.Navy
            )
            content()
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

/** Mientras carga el perfil muestra un spinner; si falla, el error con "Reintentar". Si no, el contenido. */
@Composable
private fun ProfileLoadState(state: MyProfileUiState, onRetry: () -> Unit, content: @Composable () -> Unit) {
    when {
        state.isLoading -> ServiceLoading("Cargando tu perfil…")

        state.user == null || state.errorMessage != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = state.errorMessage ?: "No pudimos cargar tu perfil.",
                color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = onRetry) { Text("Reintentar") }
        }

        else -> content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------------------------------------------------------------------------------------
// Datos personales
// ---------------------------------------------------------------------------------------------

class PersonalDataActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onMessageShown: () -> Unit,
    val onNameChange: (String) -> Unit,
    val onPhoneChange: (String) -> Unit,
    val onInstitutionChange: (String) -> Unit,
    val onSave: () -> Unit
)

@Composable
fun PersonalDataScreen(state: MyProfileUiState, actions: PersonalDataActions) {
    ProfileScaffold("Datos personales", actions.onBack, state.message, actions.onMessageShown) {
        ProfileLoadState(state, actions.onRetry) {
            val user = state.user!!
            val form = state.personal
            GajaCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoRow("Correo", user.email)
                    InfoRow("Rol", user.rol)
                    Text(
                        "El correo y el rol los define el administrador.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            GajaTextField(
                value = form.nombre,
                onValueChange = actions.onNameChange,
                label = "Nombre completo",
                errorText = form.nombreError,
                modifier = Modifier.fillMaxWidth()
            )
            GajaTextField(
                value = form.telefono,
                onValueChange = actions.onPhoneChange,
                label = "Teléfono (opcional)",
                errorText = form.telefonoError,
                modifier = Modifier.fillMaxWidth()
            )
            if (user.rol == UserValidator.EXTERNAL_ROLE) {
                GajaTextField(
                    value = form.institucion,
                    onValueChange = actions.onInstitutionChange,
                    label = "Institución",
                    errorText = form.institucionError,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SlowServiceNotice(form.isSaving)
            GajaButton(text = "Guardar cambios", onClick = actions.onSave, loading = form.isSaving)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Cambiar contraseña
// ---------------------------------------------------------------------------------------------

class ChangePasswordActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onMessageShown: () -> Unit,
    val onCurrentChange: (String) -> Unit,
    val onNewChange: (String) -> Unit,
    val onConfirmChange: (String) -> Unit,
    val onSave: () -> Unit
)

@Composable
fun ChangePasswordScreen(state: MyProfileUiState, actions: ChangePasswordActions) {
    ProfileScaffold("Cambiar contraseña", actions.onBack, state.message, actions.onMessageShown) {
        ProfileLoadState(state, actions.onRetry) {
            val form = state.password
            Text(
                "Usa al menos ${UserValidator.MIN_PASSWORD_LENGTH} caracteres. La usarás la próxima vez que inicies sesión.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GajaTextField(
                value = form.actual,
                onValueChange = actions.onCurrentChange,
                label = "Contraseña actual",
                leadingIcon = Icons.Outlined.Lock,
                errorText = form.actualError,
                isPassword = true,
                modifier = Modifier.fillMaxWidth()
            )
            GajaTextField(
                value = form.nueva,
                onValueChange = actions.onNewChange,
                label = "Contraseña nueva",
                leadingIcon = Icons.Outlined.Lock,
                errorText = form.nuevaError,
                isPassword = true,
                modifier = Modifier.fillMaxWidth()
            )
            GajaTextField(
                value = form.confirmacion,
                onValueChange = actions.onConfirmChange,
                label = "Confirmar nueva contraseña",
                leadingIcon = Icons.Outlined.Lock,
                errorText = form.confirmacionError,
                isPassword = true,
                modifier = Modifier.fillMaxWidth()
            )
            SlowServiceNotice(form.isSaving)
            GajaButton(text = "Actualizar contraseña", onClick = actions.onSave, loading = form.isSaving)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Notificaciones
// ---------------------------------------------------------------------------------------------

class NotificationsActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onMessageShown: () -> Unit,
    val onReservationAlertsChange: (Boolean) -> Unit,
    val onAlertsChange: (Boolean) -> Unit,
    val onEmailAlertsChange: (Boolean) -> Unit,
    val onReminderAlertsChange: (Boolean) -> Unit,
    val onSave: () -> Unit
)

@Composable
fun NotificationsScreen(state: MyProfileUiState, actions: NotificationsActions) {
    ProfileScaffold("Notificaciones", actions.onBack, state.message, actions.onMessageShown) {
        ProfileLoadState(state, actions.onRetry) {
            val user = state.user!!
            val preferences = state.notifications
            val enabled = !state.isSavingNotifications

            Text("Canales", style = MaterialTheme.typography.titleSmall)
            PushPermissionControl()
            GajaCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    SwitchRow(
                        title = "Correo electrónico",
                        description = user.email,
                        checked = preferences.notifCorreo,
                        enabled = enabled,
                        onCheckedChange = actions.onEmailAlertsChange
                    )
                }
            }

            Text("Avisarme sobre", style = MaterialTheme.typography.titleSmall)
            GajaCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SwitchRow(
                        title = "Estado de mis solicitudes",
                        description = "Aprobaciones, rechazos y cancelaciones.",
                        checked = preferences.notifReservas,
                        enabled = enabled,
                        onCheckedChange = actions.onReservationAlertsChange
                    )
                    SwitchRow(
                        title = "Recordatorio de reserva",
                        description = "Antes de que comience una reserva.",
                        checked = preferences.notifRecordatorios,
                        enabled = enabled,
                        onCheckedChange = actions.onReminderAlertsChange
                    )
                    SwitchRow(
                        title = "Cambios en espacios",
                        description = "Bloqueos y cambios de horario.",
                        checked = preferences.notifAlertas,
                        enabled = enabled,
                        onCheckedChange = actions.onAlertsChange
                    )
                }
            }
            SlowServiceNotice(state.isSavingNotifications)
            GajaButton(
                text = "Guardar preferencias",
                onClick = actions.onSave,
                enabled = state.hasNotificationChanges,
                loading = state.isSavingNotifications
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

// ---------------------------------------------------------------------------------------------
// Ayuda y soporte
// ---------------------------------------------------------------------------------------------

private val faqs = listOf(
    "¿Con cuántos días de anticipación puedo reservar?" to
            "Hasta 7 días hacia adelante. No se pueden reservar fechas pasadas.",
    "¿Cuántas reservas puedo tener por día?" to
            "No hay un límite diario. Cada horario debe estar disponible y no bloqueado.",
    "¿Puedo cancelar una reserva?" to
            "Sí, hasta 2 horas antes del horario reservado, desde Reservas.",
    "¿Por qué me rechazaron una reserva?" to
            "El administrador escribe un motivo. Lo ves en Reservas, tocando la reserva rechazada.",
    "¿Por qué un horario aparece bloqueado?" to
            "El administrador lo bloquea, por ejemplo por mantención. Elige otro horario u otro espacio."
)

class HelpActions(
    val onBack: () -> Unit,
    val onNewRequest: () -> Unit,
    val onTracking: () -> Unit
)

@Composable
fun HelpScreen(actions: HelpActions, contact: SupportContact? = null) {
    ProfileScaffold("Ayuda y soporte", actions.onBack, null, {}) {
        GajaButton(text = "Nueva solicitud", onClick = actions.onNewRequest)
        TextButton(onClick = actions.onTracking) { Text("Seguimiento de solicitudes") }

        contact?.let {
            Text(
                "Contacto",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = EspaciosPalette.Navy
            )
            Text("${it.email} · ${it.phone}")
            Text(it.hours, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Text(
            "Preguntas frecuentes",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = EspaciosPalette.Navy
        )
        faqs.forEach { (question, answer) -> FaqItem(question, answer) }
    }
}

@Composable
fun RequestTrackingScreen(
    state: SupportUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
    onMessageShown: () -> Unit
) {
    ProfileScaffold("Seguimiento de solicitudes", onBack, state.message, onMessageShown) {
        TrackingRefresh(state, onRetry)

        if (!state.isLoading && !state.isLoadingPrevious && !state.previousError && state.errorMessage == null &&
            state.requests.isEmpty() && state.previousRequests.isEmpty()
        ) {
            Text("Aún no has enviado solicitudes.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        state.requests.forEach { request -> RequestCard(request) { onOpen(request.code) } }

        if (state.previousRequests.isNotEmpty()) {
            Text("Solicitudes anteriores", style = MaterialTheme.typography.titleSmall)
            state.previousRequests.forEach { request -> RequestCard(request) { onOpen(request.code) } }
        }
        if (state.isLoadingPrevious && !state.isLoading) {
            ServiceLoading("Cargando solicitudes anteriores…")
        }
        if (state.previousError) {
            Text("No pudimos consultar las solicitudes anteriores.", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun TrackingRefresh(state: SupportUiState, onRefresh: () -> Unit) {
    if (state.isLoading) {
        ServiceLoading("Cargando solicitudes…")
    } else {
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onRefresh) { Text(if (state.errorMessage == null) "Actualizar" else "Reintentar") }
    }
}

@Composable
fun RequestTrackingDetail(
    request: SupportRequest,
    state: SupportUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMessageShown: () -> Unit
) {
    ProfileScaffold("Solicitud ${request.code}", onBack, state.message, onMessageShown) {
        Text(request.subject, style = MaterialTheme.typography.titleMedium)
        RequestStatusChip(request.status)
        Text("${request.category} · ${request.date}", style = MaterialTheme.typography.bodySmall)
        request.reservationId?.let { Text("Reserva relacionada #$it", style = MaterialTheme.typography.bodySmall) }

        GajaCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                InfoRow("Tu mensaje", request.description)
            }
        }

        Text("Seguimiento", style = MaterialTheme.typography.titleSmall)
        GajaCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoRow("Solicitud enviada", request.date)
                if (request.previous) {
                    Text("Esta solicitud se registró en Incidencias.")
                } else {
                    if (request.status != TicketStatus.NUEVA) {
                        Text("En revisión", style = MaterialTheme.typography.titleSmall)
                    }
                    InfoRow("Respuesta del administrador", request.response ?: "Pendiente")
                    if (request.status == TicketStatus.RESUELTA) {
                        Text("Solicitud resuelta", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        TrackingRefresh(state, onRefresh)
    }
}

@Composable
private fun FaqItem(question: String, answer: String) {
    var open by rememberSaveable(question) { mutableStateOf(false) }
    GajaCard(modifier = Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    question,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(if (open) "−" else "+", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (open) {
                Text(answer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RequestCard(request: SupportRequest, onOpen: () -> Unit) {
    GajaCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    request.subject,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                RequestStatusChip(request.status)
            }
            Text(
                "${request.code} · ${request.category} · ${request.date}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RequestStatusChip(status: TicketStatus) {
    val tone = when (status) {
        TicketStatus.NUEVA -> GajaChipTone.Neutral
        TicketStatus.EN_REVISION -> GajaChipTone.Info
        TicketStatus.RESUELTA -> GajaChipTone.Success
    }
    GajaStatusChip(text = status.label, tone = tone)
}

// ---------------------------------------------------------------------------------------------
// Ayuda: nueva solicitud
// ---------------------------------------------------------------------------------------------

class NewRequestActions(
    val onBack: () -> Unit,
    val onMessageShown: () -> Unit,
    val onCategoryChange: (String) -> Unit,
    val onSubjectChange: (String) -> Unit,
    val onReservationChange: (Long?) -> Unit,
    val onRetryReservations: () -> Unit,
    val onDescriptionChange: (String) -> Unit,
    val onSend: () -> Unit
)

@Composable
fun NewRequestScreen(state: SupportUiState, actions: NewRequestActions) {
    val form = state.form
    ProfileScaffold("Nueva solicitud", actions.onBack, state.message, actions.onMessageShown) {
        Text(
            "Cuéntanos qué necesitas. El administrador la revisará.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        GajaTextField(
            value = form.subject,
            onValueChange = actions.onSubjectChange,
            label = "Asunto",
            errorText = form.subjectError,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Categoría", style = MaterialTheme.typography.titleSmall)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SUPPORT_CATEGORIES.forEach { category ->
                GajaFilterChip(
                    text = category,
                    selected = form.category == category,
                    onClick = { if (!form.isSaving) actions.onCategoryChange(category) }
                )
            }
        }
        form.categoryError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        when {
            state.isLoadingReservations -> ServiceLoading("Cargando tus reservas…")
            state.reservationsError -> TextButton(onClick = actions.onRetryReservations) {
                Text("Reintentar cargar reservas")
            }
            state.reservations.isNotEmpty() -> {
                val options = listOf("Sin reserva relacionada") + state.reservations.map {
                    "#${it.id} · ${it.espacio} · ${it.fecha}"
                }
                val selected = state.reservations.indexOfFirst { it.id == form.reservationId } + 1
                GajaSelector(
                    options = options,
                    selectedIndex = selected,
                    onSelect = { index -> if (!form.isSaving) actions.onReservationChange(state.reservations.getOrNull(index - 1)?.id) },
                    label = "Reserva relacionada (opcional)"
                )
            }
        }

        OutlinedTextField(
            value = form.description,
            enabled = !form.isSaving,
            onValueChange = actions.onDescriptionChange,
            label = { Text("Descripción") },
            isError = form.descriptionError != null,
            supportingText = {
                Text(form.descriptionError ?: "${form.description.length}/${ProfileValidator.MAX_REQUEST_LENGTH}")
            },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        SlowServiceNotice(form.isSaving)
        GajaButton(text = "Enviar solicitud", onClick = actions.onSend, loading = form.isSaving)
    }
}
