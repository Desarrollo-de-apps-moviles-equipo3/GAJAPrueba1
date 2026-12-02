package com.example.gaja_prueba1.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.gaja_prueba1.MainActivity
import com.example.gaja_prueba1.R
import com.example.gaja_prueba1.data.remote.ApiClient
import com.example.gaja_prueba1.data.remote.ApiConfig
import com.example.gaja_prueba1.data.remote.AuthSession
import com.example.gaja_prueba1.model.RemoteUsuariosRepository
import com.example.gaja_prueba1.model.Usuario
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.UUID

internal enum class ReservaPushTipo(val title: String) {
    APROBADA("Tu reserva fue aprobada"),
    RECHAZADA("Tu solicitud fue rechazada"),
    CANCELADA("Tu reserva fue cancelada"),
    RECORDATORIO("Tu reserva es pronto"),
    BLOQUEO("Un bloqueo afecta tu reserva");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.name == value }
    }
}

internal data class ReservaPushEvent(val id: Long, val type: ReservaPushTipo, val until: Long) {
    companion object {
        fun forBinding(data: Map<String, String>, binding: String, now: Long): ReservaPushEvent? {
            if (data["vinculo"] != binding) return null
            val id = data["alertaId"]?.toLongOrNull()?.takeIf { it > 0 } ?: return null
            val type = ReservaPushTipo.from(data["tipo"]) ?: return null
            val until = data["vigenteHasta"]?.toLongOrNull()?.takeIf { it > now } ?: return null
            return ReservaPushEvent(id, type, until)
        }
    }
}

internal interface DispositivosPushApi {
    @PUT("api/alertas/dispositivos/{vinculo}")
    suspend fun register(@Path("vinculo") binding: String, @Body device: DispositivoPushBody)

    @DELETE("api/alertas/dispositivos/{vinculo}")
    suspend fun unregister(@Path("vinculo") binding: String)
}

internal data class DispositivoPushBody(val token: String)

internal object ReservaPush {
    private const val CHANNEL = "gaja_reservas"
    private const val WORK = "gaja_registrar_push"
    private const val BINDING = "vinculo"
    private const val EMAIL = "correo"
    private const val STATUS = "estado"
    private const val REMINDERS = "recordatorios"
    private const val BLOCKS = "bloqueos"
    const val OPEN_ALERTS = "com.example.gaja_prueba1.OPEN_ALERTS"
    const val ALERT_ID = "gaja.alerta.id"

    private fun prefs(context: Context) =
        context.getSharedPreferences("gaja_reserva_push", Context.MODE_PRIVATE)

    val api by lazy { ApiClient.create(ApiConfig.RESERVAS_URL, DispositivosPushApi::class.java) }

    fun configured(context: Context) = FirebaseApp.getApps(context).isNotEmpty()

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Reservas GAJA", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    @Synchronized
    fun bind(context: Context, email: String) {
        if (!configured(context)) return
        val storage = prefs(context)
        if (!email.equals(storage.getString(EMAIL, null), ignoreCase = true)) {
            storage.edit().clear().putString(EMAIL, email)
                .putString(BINDING, UUID.randomUUID().toString()).apply()
            NotificationManagerCompat.from(context).cancelAll()
        }
        enqueue(context)
    }

    fun enqueue(context: Context) {
        if (!configured(context) || binding(context) == null) return
        val request = OneTimeWorkRequestBuilder<ReservaPushWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun binding(context: Context): String? = prefs(context).getString(BINDING, null)
    fun email(context: Context): String? = prefs(context).getString(EMAIL, null)

    @Synchronized
    fun updatePreferences(context: Context, user: Usuario) {
        if (!user.email.equals(email(context), ignoreCase = true)) return
        prefs(context).edit().putBoolean(STATUS, user.notifReservas)
            .putBoolean(REMINDERS, user.notifRecordatorios)
            .putBoolean(BLOCKS, user.notifAlertas).apply()
    }

    @Synchronized
    fun clear(context: Context): String? {
        val binding = binding(context) ?: return null
        prefs(context).edit().clear().apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        NotificationManagerCompat.from(context).cancelAll()
        return binding
    }

    suspend fun unregister(context: Context) {
        val previous = clear(context) ?: return
        withTimeoutOrNull(4_000) {
            try {
                api.unregister(previous)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // El vínculo local ya se invalidó. El registro remoto vence por inactividad.
            }
        }
    }

    @Synchronized
    fun show(context: Context, data: Map<String, String>) {
        val localBinding = binding(context) ?: return
        if (AuthSession.token() == null || !canNotify(context)) return
        val (id, type, until) = ReservaPushEvent.forBinding(data, localBinding, System.currentTimeMillis()) ?: return
        val storage = prefs(context)
        val shown = storage.getString("mostradas", "").orEmpty().split(',').filter(String::isNotEmpty)
        if (id.toString() in shown) return

        val key = when (type) {
            ReservaPushTipo.RECORDATORIO -> REMINDERS
            ReservaPushTipo.BLOQUEO -> BLOCKS
            else -> STATUS
        }
        if (!storage.getBoolean(key, false)) return

        createChannel(context)
        val intent = Intent(context, MainActivity::class.java)
            .setAction(OPEN_ALERTS)
            .putExtra(ALERT_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reserva_notification)
            .setContentTitle(type.title)
            .setContentText("Abre Alertas para ver el detalle.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter((until - System.currentTimeMillis()).coerceAtLeast(1))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id.toString(), 0, notification)
            storage.edit().putString("mostradas", (shown + id.toString()).takeLast(100).joinToString(",")).apply()
        } catch (_: SecurityException) {
            // Android puede revocar el permiso entre la comprobación y el envío.
        }
    }
}

class ReservaPushWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val binding = ReservaPush.binding(context) ?: return Result.success()
        val email = ReservaPush.email(context) ?: return Result.success()
        AuthSession.init(context)
        if (!ReservaPush.configured(context) || AuthSession.token() == null) return Result.success()

        return try {
            if (!ReservaPush.canNotify(context)) {
                ReservaPush.api.unregister(binding)
                return Result.success()
            }

            val token = FirebaseMessaging.getInstance().token.await()
            val user = RemoteUsuariosRepository().getByEmail(email)
            if (ReservaPush.binding(context) != binding) return Result.success()
            ReservaPush.updatePreferences(context, user)
            ReservaPush.api.register(binding, DispositivoPushBody(token))
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 429 || e.code() >= 500) Result.retry() else Result.failure()
        } catch (_: Exception) {
            if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    }
}

class ReservaFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        ReservaPush.enqueue(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        AuthSession.init(applicationContext)
        ReservaPush.show(applicationContext, message.data)
    }
}
