package com.example.gaja_prueba1.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

data class AuditoriaDto(
    val id: Long,
    val fecha: String,
    val actor: String,
    val accion: String,
    val detalle: String? = null
)

/** Registro de acciones críticas del microservicio de usuarios. Solo lo puede leer un administrador. */
interface AuditoriaApi {
    @GET("api/auditoria")
    suspend fun listar(@Query("limite") limite: Int): List<AuditoriaDto>
}