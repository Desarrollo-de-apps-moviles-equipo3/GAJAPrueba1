package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.ApiClient
import com.example.gaja_prueba1.data.remote.ApiConfig
import com.example.gaja_prueba1.data.remote.ReportesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cantidad de decisiones registradas para una persona o un espacio. */
data class UsageReportRow(
    val label: String,
    val approvedReservations: Int,
    val rejectedReservations: Int
)

/** Agrupa los registros persistidos del microservicio para los informes del panel. */
class AdminReportsRepository(
    private val reservations: AdminReservationsRepository = RemoteAdminReservationsRepository(),
    private val reportesApi: () -> ReportesApi = {
        ApiClient.create(ApiConfig.RESERVAS_URL, ReportesApi::class.java)
    }
) {
    suspend fun reservations(): List<AdminReservation> = reservations.getAll()

    suspend fun rules(): ReservationRules = reservations.getRules()

    suspend fun updateRules(rules: ReservationRules): ReservationRules =
        reservations.updateRules(rules)

    /** PDF del reporte generado por el servidor. [grouping] es USUARIO o ESPACIO. */
    suspend fun reportPdf(period: String, grouping: String): ByteArray = withContext(Dispatchers.IO) {
        reportesApi().pdf(period, grouping).use { it.bytes() }
    }
}