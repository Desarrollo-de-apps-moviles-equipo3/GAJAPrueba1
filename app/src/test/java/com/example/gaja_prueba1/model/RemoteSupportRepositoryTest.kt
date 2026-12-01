package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.CrearIncidenciaDto
import com.example.gaja_prueba1.data.remote.CrearSolicitudDto
import com.example.gaja_prueba1.data.remote.IncidenciaDto
import com.example.gaja_prueba1.data.remote.IncidenciasApi
import com.example.gaja_prueba1.data.remote.ResponderSolicitudDto
import com.example.gaja_prueba1.data.remote.SolicitudDto
import com.example.gaja_prueba1.data.remote.SoporteApi
import com.example.gaja_prueba1.data.remote.ContactoDto
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class RemoteSupportRepositoryTest {

    private class FakeSoporteApi : SoporteApi {
        var lastCreate: CrearSolicitudDto? = null
        var failure: HttpException? = null
        private var ticket: SolicitudDto? = null

        override suspend fun crear(body: CrearSolicitudDto): SolicitudDto {
            failure?.let { throw it }
            lastCreate = body
            return SolicitudDto(
                1, "cadete@gaja.cl", body.asunto, body.categoria, body.descripcion,
                body.reservaId, "NUEVA", creadaEn = "2026-11-24T19:30:00Z"
            ).also { ticket = it }
        }

        override suspend fun mias(): List<SolicitudDto> {
            failure?.let { throw it }
            return listOfNotNull(ticket)
        }

        override suspend fun todas(): List<SolicitudDto> = listOfNotNull(ticket)

        override suspend fun responder(id: Long, body: ResponderSolicitudDto): SolicitudDto {
            assertEquals(ticket?.id, id)
            return checkNotNull(ticket).copy(estado = "EN_REVISION", respuesta = body.respuesta).also { ticket = it }
        }

        override suspend fun resolver(id: Long): SolicitudDto {
            assertEquals(ticket?.id, id)
            return checkNotNull(ticket).copy(estado = "RESUELTA").also { ticket = it }
        }

        private var contact = ContactoDto("reservas@gaja.cl", "+56 2 1111 1111", "Lunes a viernes")

        override suspend fun contacto(): ContactoDto = contact

        override suspend fun guardarContacto(body: ContactoDto): ContactoDto = body.also { contact = it }
    }

    private class FakeIncidenciasApi : IncidenciasApi {
        var lastEmail: String? = null

        override suspend fun getPorUsuario(email: String): List<IncidenciaDto> {
            lastEmail = email
            return listOf(
                IncidenciaDto(1, email, "Reservas", "Solicitud anterior", "RESUELTA", "2026-11-20T10:00:00"),
                IncidenciaDto(2, email, "Cancha 4", "Incidencia del espacio")
            )
        }

        override suspend fun contarPendientes() = error("No se usa en esta prueba")
        override suspend fun crear(body: CrearIncidenciaDto) = error("Las solicitudes nuevas van al servicio de usuarios")
        override suspend fun listarTodas() = error("No se usa en esta prueba")
        override suspend fun resolver(id: Long) = error("No se usa en esta prueba")
    }

    @Test
    fun usuario_envia_solicitud_y_lee_la_respuesta_del_administrador() = runBlocking {
        val api = FakeSoporteApi()
        val repository = RemoteSupportRepository(api, FakeIncidenciasApi())

        val created = repository.create(" Sin acceso ", "Mi cuenta", "  No puedo entrar  ", 18)
        assertEquals(CrearSolicitudDto("Sin acceso", "Mi cuenta", "No puedo entrar", 18), api.lastCreate)
        assertEquals(TicketStatus.NUEVA, created.status)
        assertEquals("SOP-001", created.code)
        assertEquals("2026-11-24", created.date)
        assertEquals(created, repository.all().single())

        repository.reply(created.id, " Revisa tu perfil ")
        assertEquals("Revisa tu perfil", repository.mine().single().response)
        assertEquals(TicketStatus.EN_REVISION, repository.mine().single().status)

        repository.resolve(created.id)
        val closed = repository.mine().single()
        assertEquals(TicketStatus.RESUELTA, closed.status)
        assertEquals("Revisa tu perfil", closed.response)
    }

    @Test
    fun seguimiento_conserva_las_solicitudes_guardadas_como_incidencias() = runBlocking {
        val api = FakeIncidenciasApi()
        val previous = RemoteSupportRepository(FakeSoporteApi(), api).previous(" cadete@gaja.cl ").single()

        assertTrue(previous.previous)
        assertEquals("INC-1", previous.code)
        assertEquals(TicketStatus.RESUELTA, previous.status)
        assertEquals("cadete@gaja.cl", api.lastEmail)
    }

    @Test
    fun muestra_el_error_del_servicio_o_su_codigo_si_falta_el_mensaje() = runBlocking {
        val api = FakeSoporteApi()
        val repository = RemoteSupportRepository(api, FakeIncidenciasApi())

        for ((code, body, expected) in listOf(
            Triple(400, """{"error":"Describe el problema"}""", "Describe el problema"),
            Triple(500, "no es json", "El servicio respondió con error 500")
        )) {
            api.failure = HttpException(Response.error<Any>(code, body.toResponseBody()))
            try {
                repository.mine()
                fail("Debía lanzar SupportException")
            } catch (e: SupportException) {
                assertEquals(expected, e.message)
            }
        }
    }
}
