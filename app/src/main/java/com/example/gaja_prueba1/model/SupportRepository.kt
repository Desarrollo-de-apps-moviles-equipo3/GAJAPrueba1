package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.ApiClient
import com.example.gaja_prueba1.data.remote.ApiConfig
import com.example.gaja_prueba1.data.remote.CrearSolicitudDto
import com.example.gaja_prueba1.data.remote.IncidenciasApi
import com.example.gaja_prueba1.data.remote.ResponderSolicitudDto
import com.example.gaja_prueba1.data.remote.SolicitudDto
import com.example.gaja_prueba1.data.remote.SoporteApi
import com.example.gaja_prueba1.data.remote.ContactoDto
import com.google.gson.JsonParser
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

enum class TicketStatus(val label: String, val plural: String) {
    NUEVA("Nueva", "Nuevas"),
    EN_REVISION("En revisión", "En revisión"),
    RESUELTA("Resuelta", "Resueltas")
}

data class SupportRequest(
    val id: Long,
    val subject: String,
    val category: String,
    val description: String,
    val status: TicketStatus,
    val date: String,
    val email: String = "",
    val response: String? = null,
    val reservationId: Long? = null,
    val previous: Boolean = false
) {
    val code: String get() = if (previous) "INC-$id" else "SOP-${id.toString().padStart(3, '0')}"
}

class SupportException(message: String) : Exception(message)

data class SupportContact(val email: String, val phone: String, val hours: String)
val SUPPORT_CATEGORIES = listOf("Reservas", "Mi cuenta", "Notificaciones", "Una cancha o espacio", "Otro")

private val previousSupportCategories = setOf("Reservas", "Mi cuenta", "Una cancha o espacio", "Otro")

interface SupportRepository {
    suspend fun create(subject: String, category: String, description: String, reservationId: Long?): SupportRequest
    suspend fun mine(): List<SupportRequest>
    suspend fun previous(email: String): List<SupportRequest> = emptyList()

    suspend fun contact(): SupportContact? = null
}

interface AdminSupportRepository {
    suspend fun all(): List<SupportRequest>
    suspend fun reply(id: Long, response: String): SupportRequest
    suspend fun resolve(id: Long): SupportRequest

    suspend fun contact(): SupportContact? = null

    suspend fun saveContact(contact: SupportContact): SupportContact = contact
}

class RemoteSupportRepository(
    private val api: SoporteApi = ApiClient.create(ApiConfig.USUARIOS_URL, SoporteApi::class.java),
    private val incidencias: IncidenciasApi =
        ApiClient.create(ApiConfig.RESERVAS_URL, IncidenciasApi::class.java)
) : SupportRepository, AdminSupportRepository {

    override suspend fun create(
        subject: String,
        category: String,
        description: String,
        reservationId: Long?
    ): SupportRequest = call {
        api.crear(CrearSolicitudDto(subject.trim(), category, description.trim(), reservationId)).toRequest()
    }

    override suspend fun mine(): List<SupportRequest> = call { api.mias().map { it.toRequest() } }

    override suspend fun previous(email: String): List<SupportRequest> = call {
        incidencias.getPorUsuario(email.trim()).filter { it.espacio in previousSupportCategories }.map {
            SupportRequest(
                id = it.id,
                subject = it.espacio,
                category = it.espacio,
                description = it.descripcion,
                status = if (it.estado == "RESUELTA") TicketStatus.RESUELTA else TicketStatus.NUEVA,
                date = it.creadaEn.take(10),
                previous = true
            )
        }
    }

    override suspend fun all(): List<SupportRequest> = call { api.todas().map { it.toRequest() } }

    override suspend fun reply(id: Long, response: String): SupportRequest =
        call { api.responder(id, ResponderSolicitudDto(response.trim())).toRequest() }

    override suspend fun resolve(id: Long): SupportRequest = call { api.resolver(id).toRequest() }

    override suspend fun contact(): SupportContact? =
        call { api.contacto().let { SupportContact(it.correo, it.telefono, it.horario) } }

    override suspend fun saveContact(contact: SupportContact): SupportContact = call {
        api.guardarContacto(ContactoDto(contact.email, contact.phone, contact.hours))
            .let { SupportContact(it.correo, it.telefono, it.horario) }
    }

    private suspend fun <T> call(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: HttpException) {
            throw SupportException(e.serverMessage() ?: "El servicio respondió con error ${e.code()}")
        } catch (e: IOException) {
            throw SupportException("Sin conexión con el servicio. Inténtalo de nuevo.")
        }
    }
}

private fun SolicitudDto.toRequest() = SupportRequest(
    id = id,
    subject = asunto,
    category = categoria,
    description = descripcion,
    status = TicketStatus.valueOf(estado),
    date = creadaEn.take(10),
    email = correo,
    response = respuesta,
    reservationId = reservaId
)

private fun HttpException.serverMessage(): String? = runCatching {
    val raw = response()?.errorBody()?.string() ?: return null
    val json = JsonParser.parseString(raw).asJsonObject
    (json.get("error") ?: json.get("mensaje"))?.asString
}.getOrNull()
