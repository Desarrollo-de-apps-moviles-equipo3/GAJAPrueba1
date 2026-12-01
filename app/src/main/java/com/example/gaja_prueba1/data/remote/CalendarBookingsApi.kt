package com.example.gaja_prueba1.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

/** Respuesta mínima del calendario: informa ocupación sin exponer los datos personales de la reserva. */
data class AgendaReservaDto(
    val espacio: String,
    val fecha: String,
    val horario: String
)

interface CalendarBookingsApi {
    @GET("api/reservas/agenda")
    suspend fun agenda(
        @Query("desde") desde: String,
        @Query("hasta") hasta: String
    ): List<AgendaReservaDto>

    @GET("api/reservas/usuario")
    suspend fun listarPorUsuario(@Query("email") email: String): List<ReservaDto>
}
