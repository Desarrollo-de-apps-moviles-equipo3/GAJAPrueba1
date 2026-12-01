package com.example.gaja_prueba1.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.PUT

data class CrearSolicitudDto(
    val asunto: String,
    val categoria: String,
    val descripcion: String,
    val reservaId: Long? = null
)

data class ResponderSolicitudDto(val respuesta: String)

data class ContactoDto(val correo: String, val telefono: String, val horario: String)

data class SolicitudDto(
    val id: Long,
    val correo: String,
    val asunto: String,
    val categoria: String,
    val descripcion: String,
    val reservaId: Long? = null,
    val estado: String,
    val respuesta: String? = null,
    val creadaEn: String
)

interface SoporteApi {
    @POST("api/soporte")
    suspend fun crear(@Body body: CrearSolicitudDto): SolicitudDto

    @GET("api/soporte/mias")
    suspend fun mias(): List<SolicitudDto>

    @GET("api/soporte")
    suspend fun todas(): List<SolicitudDto>

    @PATCH("api/soporte/{id}/respuesta")
    suspend fun responder(@Path("id") id: Long, @Body body: ResponderSolicitudDto): SolicitudDto

    @PATCH("api/soporte/{id}/resolver")
    suspend fun resolver(@Path("id") id: Long): SolicitudDto

    @GET("api/soporte/contacto")
    suspend fun contacto(): ContactoDto

    @PUT("api/soporte/contacto")
    suspend fun guardarContacto(@Body body: ContactoDto): ContactoDto
}
