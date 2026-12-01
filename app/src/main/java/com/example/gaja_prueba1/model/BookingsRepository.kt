package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.CalendarBookingsApi
import com.example.gaja_prueba1.data.remote.AdminReservasApi
import com.example.gaja_prueba1.data.remote.ApiClient
import com.example.gaja_prueba1.data.remote.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un horario que ya está tomado por una reserva activa. Es lo único que necesita el calendario. */
data class Booking(
    val space: String,
    val date: String,
    val timeSlot: String,
    val reason: String,
    val isMine: Boolean = false,
    val ownerEmail: String? = null,
    val reservationId: Long? = null,
    val affectedByBlock: Boolean = false,
    val blockReason: String? = null
)

interface BookingsRepository {
    suspend fun getActive(): List<Booking>
    suspend fun getAvailability(fromDate: String, untilDate: String): List<Booking> = getActive()
    suspend fun getMine(email: String): List<Booking> = emptyList()
    suspend fun updateBlockImpact(id: Long, affected: Boolean, reason: String?) = Unit
}

/**
 * Reservas que ocupan un horario, leídas del microservicio de reservas (puerto 8083).
 * Solo cuentan las PENDIENTE y APROBADA: una reserva rechazada o cancelada libera el horario,
 * igual que hace el servicio al calcular los horarios ocupados.
 */
class RemoteBookingsRepository(
    private val api: CalendarBookingsApi = ApiClient.create(ApiConfig.RESERVAS_URL, CalendarBookingsApi::class.java)
) : BookingsRepository {

    override suspend fun getActive(): List<Booking> = withContext(Dispatchers.IO) {
        val today = java.time.LocalDate.now()
        val lastDay = today.plusDays(365)
        getAvailability(today.toString(), lastDay.toString())
    }

    override suspend fun getAvailability(fromDate: String, untilDate: String): List<Booking> =
        withContext(Dispatchers.IO) {
            api.agenda(fromDate, untilDate).map {
                Booking(space = it.espacio, date = it.fecha, timeSlot = it.horario.trim(), reason = "")
            }
        }

    override suspend fun getMine(email: String): List<Booking> = withContext(Dispatchers.IO) {
        api.listarPorUsuario(email.trim())
            .filter { it.estado.uppercase() in ACTIVE_STATES }
            .map {
                Booking(
                    space = it.espacio,
                    date = it.fecha,
                    timeSlot = it.horario.trim(),
                    reason = it.motivo,
                    isMine = true,
                    reservationId = it.id,
                    affectedByBlock = it.afectadaPorBloqueo,
                    blockReason = it.motivoBloqueo
                )
            }
    }

    private companion object {
        val ACTIVE_STATES = setOf("PENDIENTE", "APROBADA")
    }
}

/** La agenda del administrador sí puede leer el detalle completo de las reservas. */
class RemoteAdminBookingsRepository(
    private val api: AdminReservasApi = ApiClient.create(ApiConfig.RESERVAS_URL, AdminReservasApi::class.java)
) : BookingsRepository {

    override suspend fun getActive(): List<Booking> = withContext(Dispatchers.IO) {
        api.listar(null)
            .filter { it.estado.uppercase() in ACTIVE_STATES }
            .map { it.toBooking() }
    }

    override suspend fun getAvailability(fromDate: String, untilDate: String): List<Booking> =
        getActive().filter { it.date >= fromDate && it.date <= untilDate }

    private fun com.example.gaja_prueba1.data.remote.ReservaDto.toBooking() = Booking(
        space = espacio,
        date = fecha,
        timeSlot = horario.trim(),
        reason = motivo,
        ownerEmail = usuarioEmail,
        reservationId = id,
        affectedByBlock = afectadaPorBloqueo,
        blockReason = motivoBloqueo
    )

    override suspend fun updateBlockImpact(id: Long, affected: Boolean, reason: String?) =
        withContext(Dispatchers.IO) {
            api.actualizarAfectacionBloqueo(
                id,
                com.example.gaja_prueba1.data.remote.ActualizarAfectacionBloqueoDto(affected, reason)
            )
            Unit
        }

    private companion object {
        val ACTIVE_STATES = setOf("PENDIENTE", "APROBADA")
    }
}
