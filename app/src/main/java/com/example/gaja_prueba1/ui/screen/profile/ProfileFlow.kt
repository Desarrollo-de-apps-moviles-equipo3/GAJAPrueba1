package com.example.gaja_prueba1.ui.screen.profile

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalContext
import com.example.gaja_prueba1.notifications.ReservaPush
import com.example.gaja_prueba1.ui.screen.ProfileScreen
import com.example.gaja_prueba1.ui.viewmodels.MyProfileViewModel
import com.example.gaja_prueba1.ui.viewmodels.SupportViewModel

/** Las pantallas a las que se llega desde la pestaña Perfil. */
enum class ProfileDestination { Main, PersonalData, ChangePassword, Notifications, History, Help, NewRequest, Tracking }

/**
 * Pestaña Perfil completa: el menú y las pantallas que cuelgan de él.
 * El botón "atrás" del teléfono vuelve un paso: de "Nueva solicitud" a "Ayuda" y de ahí al menú.
 */
@Composable
fun ProfileFlow(
    fullName: String,
    email: String,
    onMyReservations: () -> Unit,
    onLogout: () -> Unit,
    profileViewModel: MyProfileViewModel = viewModel(key = "perfil:$email"),
    supportViewModel: SupportViewModel = viewModel(key = "soporte:$email"),
    role: String = ""
) {
    var destination by rememberSaveable { mutableStateOf(ProfileDestination.Main) }
    var trackingCode by rememberSaveable(email) { mutableStateOf<String?>(null) }

    val backToMenu = {
        profileViewModel.onDiscardPersonal()
        profileViewModel.onClearPassword()
        profileViewModel.onDiscardNotifications()
        destination = ProfileDestination.Main
    }
    val backToHelp = {
        trackingCode = null
        destination = ProfileDestination.Help
    }
    val backFromTracking = {
        if (trackingCode != null) trackingCode = null else backToHelp()
    }
    BackHandler(enabled = destination != ProfileDestination.Main) {
        when (destination) {
            ProfileDestination.NewRequest -> {
                if (!supportViewModel.uiState.value.form.isSaving) backToHelp()
            }
            ProfileDestination.Tracking -> backFromTracking()
            else -> backToMenu()
        }
    }

    // Cada vez que se abre una pantalla se pide lo último al servicio.
    LaunchedEffect(destination, email) {
        when (destination) {
            ProfileDestination.Main -> {
                profileViewModel.load(email)
                profileViewModel.loadActivity(email)
            }

            ProfileDestination.History -> {
                if (profileViewModel.activity.value.data == null) profileViewModel.loadActivity(email)
            }
            ProfileDestination.PersonalData,
            ProfileDestination.ChangePassword,
            ProfileDestination.Notifications -> profileViewModel.load(email)

            ProfileDestination.Help -> supportViewModel.loadContact()
            ProfileDestination.Tracking -> supportViewModel.load(email)
            ProfileDestination.NewRequest -> supportViewModel.loadReservations(email)
            else -> Unit
        }
    }

    val profileState by profileViewModel.uiState.collectAsState()
    val activityState by profileViewModel.activity.collectAsState()
    val supportState by supportViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val profile = profileState.user
    LaunchedEffect(profile) {
        if (profile != null) ReservaPush.updatePreferences(context, profile)
    }

    // Al enviarse una solicitud, abrimos el seguimiento.
    LaunchedEffect(supportState.sentCode) {
        val code = supportState.sentCode
        if (code != null && destination == ProfileDestination.NewRequest) {
            trackingCode = code
            destination = ProfileDestination.Tracking
            supportViewModel.onSentHandled()
        }
    }

    val retryProfile = { profileViewModel.load(email) }

    when (destination) {
        ProfileDestination.Main -> ProfileScreen(
            fullName = profileState.user?.takeIf { it.email.equals(email, ignoreCase = true) }?.nombre ?: fullName,
            email = email,
            role = role,
            onMyReservations = onMyReservations,
            onPersonalData = { destination = ProfileDestination.PersonalData },
            onChangePassword = { destination = ProfileDestination.ChangePassword },
            onNotifications = { destination = ProfileDestination.Notifications },
            onHelp = { destination = ProfileDestination.Help },
            onLogout = onLogout,
            activity = activityState,
            onRetryActivity = { profileViewModel.loadActivity(email) },
            onHistory = { destination = ProfileDestination.History },
            isLoadingProfile = profileState.isLoading && profileState.user == null,
            profileError = profileState.errorMessage,
            onRetryProfile = retryProfile
        )

        ProfileDestination.History -> ProfileHistoryScreen(
            state = activityState,
            onBack = backToMenu,
            onRetry = { profileViewModel.loadActivity(email) }
        )

        ProfileDestination.PersonalData -> PersonalDataScreen(
            state = profileState,
            actions = PersonalDataActions(
                onBack = backToMenu,
                onRetry = retryProfile,
                onMessageShown = profileViewModel::onMessageShown,
                onNameChange = profileViewModel::onNameChange,
                onPhoneChange = profileViewModel::onPhoneChange,
                onInstitutionChange = profileViewModel::onInstitutionChange,
                onSave = profileViewModel::onSavePersonal
            )
        )

        ProfileDestination.ChangePassword -> ChangePasswordScreen(
            state = profileState,
            actions = ChangePasswordActions(
                onBack = backToMenu,
                onRetry = retryProfile,
                onMessageShown = profileViewModel::onMessageShown,
                onCurrentChange = profileViewModel::onCurrentPasswordChange,
                onNewChange = profileViewModel::onNewPasswordChange,
                onConfirmChange = profileViewModel::onConfirmPasswordChange,
                onSave = profileViewModel::onSavePassword
            )
        )

        ProfileDestination.Notifications -> NotificationsScreen(
            state = profileState,
            actions = NotificationsActions(
                onBack = backToMenu,
                onRetry = retryProfile,
                onMessageShown = profileViewModel::onMessageShown,
                onReservationAlertsChange = profileViewModel::onReservationAlertsChange,
                onAlertsChange = profileViewModel::onAlertsChange,
                onEmailAlertsChange = profileViewModel::onEmailAlertsChange,
                onReminderAlertsChange = profileViewModel::onReminderAlertsChange,
                onSave = profileViewModel::onSaveNotifications
            )
        )

        ProfileDestination.Help -> HelpScreen(
            contact = supportState.contact,
            actions = HelpActions(
                onBack = backToMenu,
                onTracking = { destination = ProfileDestination.Tracking },
                onNewRequest = {
                    supportViewModel.onNewRequest()
                    destination = ProfileDestination.NewRequest
                }
            )
        )

        ProfileDestination.Tracking -> {
            val request = (supportState.requests + supportState.previousRequests).firstOrNull { it.code == trackingCode }
            if (request == null) {
                RequestTrackingScreen(
                    state = supportState,
                    onBack = backToHelp,
                    onRetry = { supportViewModel.load(email) },
                    onOpen = { trackingCode = it },
                    onMessageShown = supportViewModel::onMessageShown
                )
            } else {
                RequestTrackingDetail(
                    request = request,
                    state = supportState,
                    onBack = backFromTracking,
                    onRefresh = { supportViewModel.load(email) },
                    onMessageShown = supportViewModel::onMessageShown
                )
            }
        }

        ProfileDestination.NewRequest -> NewRequestScreen(
            state = supportState,
            actions = NewRequestActions(
                onBack = { if (!supportState.form.isSaving) backToHelp() },
                onMessageShown = supportViewModel::onMessageShown,
                onSubjectChange = supportViewModel::onSubjectChange,
                onReservationChange = supportViewModel::onReservationChange,
                onRetryReservations = { supportViewModel.loadReservations(email) },
                onCategoryChange = supportViewModel::onCategoryChange,
                onDescriptionChange = supportViewModel::onDescriptionChange,
                onSend = { supportViewModel.onSend(email) }
            )
        )
    }
}
