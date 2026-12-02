package com.example.gaja_prueba1.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gaja_prueba1.model.AdminReportsRepository
import com.example.gaja_prueba1.model.AdminReservation
import com.example.gaja_prueba1.model.EstadoReserva
import com.example.gaja_prueba1.model.ReportFileSaver
import com.example.gaja_prueba1.model.ReportPeriod
import com.example.gaja_prueba1.model.UsageReportRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class UsageReportType(val label: String, val groupByUser: Boolean) {
    USUARIOS("Por usuario", true),
    ESPACIOS("Por espacio", false)
}

data class AdminReportsUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val type: UsageReportType = UsageReportType.USUARIOS,
    val period: ReportPeriod = ReportPeriod.TODOS,
    val rows: List<UsageReportRow> = emptyList(),
    val reservations: List<AdminReservation> = emptyList(),
    val isDownloading: Boolean = false,
    val message: String? = null
) {
    val totalApproved: Int get() = rows.sumOf { it.approvedReservations }
    val totalRejected: Int get() = rows.sumOf { it.rejectedReservations }
    val visibleReservations: List<AdminReservation>
        get() = reservations.filter { period.contains(it.date) }
    val downloadLabel: String
        get() = if (period == ReportPeriod.TODOS) "Descargar PDF del mes actual"
        else "Descargar PDF · ${period.label}"
}

class AdminReportsViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: AdminReportsRepository = AdminReportsRepository()
) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(AdminReportsUiState())
    val uiState: StateFlow<AdminReportsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val reservations = repository.reservations()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = null,
                        reservations = reservations,
                        rows = buildRows(reservations, it.type, it.period)
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "No pudimos cargar los reportes. Comprueba la conexión e inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun selectType(type: UsageReportType) = _uiState.update {
        it.copy(type = type, message = null, rows = buildRows(it.reservations, type, it.period))
    }

    fun selectPeriod(period: ReportPeriod) = _uiState.update {
        it.copy(period = period, message = null, rows = buildRows(it.reservations, it.type, period))
    }

    /** Pide el PDF al servidor y lo guarda en Descargas. Con "Todo" descarga el del mes actual. */
    fun downloadPdf() {
        val state = _uiState.value
        if (state.isDownloading) return
        val period = if (state.period == ReportPeriod.TODOS) ReportPeriod.MENSUAL else state.period
        val grouping = if (state.type.groupByUser) "USUARIO" else "ESPACIO"
        _uiState.update { it.copy(isDownloading = true, message = null) }
        viewModelScope.launch {
            try {
                val bytes = repository.reportPdf(period.apiName, grouping)
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                    .apply { timeZone = TimeZone.getTimeZone("America/Santiago") }
                    .format(Date())
                val name = "gaja-reporte-${grouping.lowercase()}-${period.apiName.lowercase()}-$today.pdf"
                val where = withContext(Dispatchers.IO) {
                    ReportFileSaver.savePdf(getApplication(), name, bytes)
                }
                _uiState.update {
                    it.copy(isDownloading = false, message = "Reporte guardado en $where: $name")
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        message = "No pudimos descargar el reporte. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    private fun buildRows(
        reservations: List<AdminReservation>,
        type: UsageReportType,
        period: ReportPeriod
    ): List<UsageReportRow> {
        val decidedReservations = reservations.filter {
            period.contains(it.date) &&
                    (it.status == EstadoReserva.APROBADA || it.status == EstadoReserva.RECHAZADA)
        }
        val grouped = decidedReservations.groupBy {
            if (type.groupByUser) it.userEmail else it.space
        }
        return grouped.map { (label, records) ->
            UsageReportRow(
                label = label,
                approvedReservations = records.count { it.status == EstadoReserva.APROBADA },
                rejectedReservations = records.count { it.status == EstadoReserva.RECHAZADA }
            )
        }.sortedWith(
            compareByDescending<UsageReportRow> { it.approvedReservations + it.rejectedReservations }
                .thenBy { it.label.lowercase() }
        )
    }
}