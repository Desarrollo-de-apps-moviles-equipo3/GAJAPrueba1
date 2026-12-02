package com.example.gaja_prueba1

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.example.gaja_prueba1.data.AppDatabase
import com.example.gaja_prueba1.notifications.ReservaPush
import com.example.gaja_prueba1.data.SessionEntity
import com.example.gaja_prueba1.data.remote.AuthSession
import com.example.gaja_prueba1.model.SessionRemote
import com.example.gaja_prueba1.ui.screen.ResetPasswordScreen
import com.example.gaja_prueba1.model.SessionRepository
import com.example.gaja_prueba1.ui.screen.BottomTab
import com.example.gaja_prueba1.ui.screen.ComingSoonScreen
import com.example.gaja_prueba1.ui.screen.LoginScreen
import com.example.gaja_prueba1.ui.screen.MainShellScreen
import com.example.gaja_prueba1.ui.screen.profile.ProfileFlow
import com.example.gaja_prueba1.ui.screen.MyReservationsScreen
import com.example.gaja_prueba1.ui.screen.AlertasScreen
import com.example.gaja_prueba1.ui.screen.ProfileScreen
import com.example.gaja_prueba1.ui.theme.GAJAPrueba1Theme
import com.example.gaja_prueba1.ui.theme.SharedPrefsThemeStorage
import com.example.gaja_prueba1.ui.theme.ThemeSettings
import kotlinx.coroutines.launch
import com.example.gaja_prueba1.ui.screen.RecoverAccessScreen
import com.example.gaja_prueba1.ui.screen.RegisterProfileScreen
import com.example.gaja_prueba1.ui.screen.AdminShell
import com.example.gaja_prueba1.ui.viewmodels.RecoverAccessViewModel

class MainActivity : ComponentActivity() {

    private val recoveryViewModel: RecoverAccessViewModel by viewModels()
    private var pushAlertId by mutableStateOf<Long?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readPushIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        ReservaPush.enqueue(applicationContext)
    }

    private fun readPushIntent(intent: Intent?) {
        if (intent?.action == ReservaPush.OPEN_ALERTS) {
            pushAlertId = intent.getLongExtra(ReservaPush.ALERT_ID, 0L).takeIf { it > 0 }
            intent.removeExtra(ReservaPush.ALERT_ID)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch {
            com.example.gaja_prueba1.data.remote.ConnectionCheck.ping(
                com.example.gaja_prueba1.data.remote.ApiConfig.RESERVAS_URL
            )
        }
        val sessionRepository = SessionRepository(
            AppDatabase.get(applicationContext).sessionDao()
        )

        // El modo claro/oscuro se lee antes de dibujar para que la app no parpadee al abrir.
        ThemeSettings.init(SharedPrefsThemeStorage(applicationContext))

        // Recupera el token guardado del último inicio de sesión.
        AuthSession.init(applicationContext)
        readPushIntent(intent)

        setContent {
            val dark = ThemeSettings.isDark

            // Los íconos de la barra de estado y de navegación se ajustan al modo elegido.
            DisposableEffect(dark) {
                val bars = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose { }
            }

            GAJAPrueba1Theme(darkTheme = dark) {

                var activeSession by remember {
                    mutableStateOf<SessionEntity?>(null)
                }

                var isCheckingSession by remember {
                    mutableStateOf(true)
                }

                var showRecover by rememberSaveable { mutableStateOf(false) }
                var showRegister by rememberSaveable { mutableStateOf(false) }
                var recoveryEmail by rememberSaveable { mutableStateOf<String?>(null) }

                // Comprueba si hay una sesión guardada.
                LaunchedEffect(Unit) {
                    activeSession = try {
                        sessionRepository.currentSession()
                    } catch (exception: Exception) {
                        null
                    }

                    // Una sesión guardada sin token (de antes de la seguridad) ya no sirve: hay que entrar de nuevo.
                    if (activeSession != null && AuthSession.token() == null) {
                        try {
                            sessionRepository.closeSession()
                        } catch (exception: Exception) {
                            android.util.Log.e("GAJA_SESSION", "Error al cerrar la sesión", exception)
                        }
                        activeSession = null
                    }

                    isCheckingSession = false

                    // Con la sesión vigente, se pide un token nuevo para que no venza mientras se usa la app.
                    // Si el servidor dice que la sesión ya no sirve, el interceptor vuelve al login solo.
                    if (activeSession != null) {
                        lifecycleScope.launch { SessionRemote.renew() }
                    }
                }

                // Si un servicio rechaza el token (venció o es inválido), se vuelve al login.
                LaunchedEffect(Unit) {
                    AuthSession.expired.collect {
                        ReservaPush.clear(applicationContext)
                        pushAlertId = null
                        try {
                            sessionRepository.closeSession()
                        } catch (exception: Exception) {
                            android.util.Log.e("GAJA_SESSION", "Error al cerrar la sesión", exception)
                        }
                        activeSession = null
                        Toast.makeText(
                            applicationContext,
                            "Tu sesión venció. Inicia sesión de nuevo.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                LaunchedEffect(isCheckingSession, activeSession?.email) {
                    if (!isCheckingSession) {
                        val session = activeSession
                        if (session != null && session.role != "Administrador") {
                            ReservaPush.bind(applicationContext, session.email)
                        } else {
                            ReservaPush.clear(applicationContext)
                        }
                    }
                }

                if (isCheckingSession) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {

                    AnimatedContent(
                        targetState = activeSession,
                        transitionSpec = {
                            fadeIn(tween(300)) togetherWith
                                    fadeOut(tween(200))
                        },
                        label = "loginToHomeTransition"
                    ) { session ->

                        if (session == null) {

                            Scaffold(
                                modifier = Modifier.fillMaxSize()
                            ) { innerPadding ->

                                Surface(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding),
                                    color = MaterialTheme.colorScheme.background
                                ) {
                                    val emailForReset = recoveryEmail
                                    if (emailForReset != null) {
                                        ResetPasswordScreen(
                                            initialEmail = emailForReset,
                                            onBack = { recoveryEmail = null },
                                            onDone = {
                                                recoveryEmail = null
                                                showRecover = false
                                                recoveryViewModel.reset()
                                                Toast.makeText(
                                                    applicationContext,
                                                    "Listo. Inicia sesión con tu contraseña nueva.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        )
                                    } else if (showRecover) {
                                        RecoverAccessScreen(
                                            onBack = { showRecover = false },
                                            onHaveCode = { recoveryEmail = it },
                                            viewModel = recoveryViewModel
                                        )
                                    } else if (showRegister) {
                                        RegisterProfileScreen(
                                            onBack = { showRegister = false }
                                        )
                                    } else {
                                        LoginScreen(
                                            onLoginSuccess = {
                                                lifecycleScope.launch {
                                                    activeSession =
                                                        sessionRepository.currentSession()
                                                }
                                            },
                                            onForgotPassword = { showRecover = true },
                                            onCreateProfile = { showRegister = true }
                                        )
                                    }
                                }
                            }

                        } else {

                            val userName = session.email
                                .substringBefore("@")
                                .replace("_", " ")
                                .replace(".", " ")
                                .split(" ")
                                .filter { it.isNotBlank() }
                                .joinToString(" ") { part ->
                                    part.replaceFirstChar {
                                        it.uppercase()
                                    }
                                }


                            val onLogout: () -> Unit = {
                                lifecycleScope.launch {
                                    try {
                                        // Primero se le avisa al servidor (con el token aún puesto) y después se borra todo.
                                        ReservaPush.unregister(applicationContext)
                                        pushAlertId = null
                                        SessionRemote.logout()
                                        sessionRepository.closeSession()
                                        AuthSession.clear()
                                        activeSession = null
                                    } catch (exception: Exception) {
                                        android.util.Log.e(
                                            "GAJA_SESSION",
                                            "Error al cerrar la sesión",
                                            exception
                                        )
                                    }
                                }
                            }

                            if (session.role == "Administrador") {

                                AdminShell(
                                    userName = userName,
                                    userEmail = session.email,
                                    onLogout = onLogout
                                )

                            } else {

                                MainShellScreen(
                                    userName = userName,
                                    userEmail = session.email,
                                    pushAlertId = pushAlertId,
                                    onPushHandled = { pushAlertId = null },
                                    otherTabs = { tab, onOpenReservations, onBackHome, _ ->
                                        when (tab) {
                                            BottomTab.Reservas -> {
                                                MyReservationsScreen(
                                                    email = session.email,
                                                    onBack = onBackHome
                                                )
                                            }

                                            BottomTab.Perfil -> {
                                                ProfileFlow(
                                                    fullName = userName,
                                                    email = session.email,
                                                    role = session.role,
                                                    onMyReservations = onOpenReservations,
                                                    onLogout = onLogout
                                                )
                                            }

                                            BottomTab.Alertas -> {
                                                AlertasScreen(
                                                    email = session.email,
                                                    onBack = onBackHome
                                                )
                                            }

                                            else -> {
                                                ComingSoonScreen(sectionName = tab.label)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}