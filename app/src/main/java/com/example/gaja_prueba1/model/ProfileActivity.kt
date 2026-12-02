package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.ReservationResponse
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class ProfileHistoryStatus(val label: String) {
    Used("Usada"),
    Cancelled("Cancelada"),
    Rejected("Rechazada")
}

data class ProfileHistoryEntry(val reservation: ReservationResponse, val status: ProfileHistoryStatus)

data class ProfileActivity(
    val requests: Int,
    val used: Int,
    val cancelled: Int,
    val rejected: Int,
    val history: List<ProfileHistoryEntry>
) {
    companion object {
        fun from(reservations: List<ReservationResponse>, nowMillis: Long = System.currentTimeMillis()): ProfileActivity {
            val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("America/Santiago")
            }
            val visible = reservations.filterNot { it.ocultaParaUsuario }
            val history = visible.mapNotNull { reservation ->
                val status = when (reservation.estado.uppercase(Locale.ROOT)) {
                    "CANCELADA" -> ProfileHistoryStatus.Cancelled
                    "RECHAZADA" -> ProfileHistoryStatus.Rejected
                    "PASADA" -> ProfileHistoryStatus.Used
                    "APROBADA" -> {
                        val end = reservation.horario.substringAfter('-', "").trim()
                        val timestamp = "${reservation.fecha} $end"
                        val position = ParsePosition(0)
                        val parsedEnd = timeFormat.parse(timestamp, position)
                        if (parsedEnd != null && position.index == timestamp.length && parsedEnd.time <= nowMillis) {
                            ProfileHistoryStatus.Used
                        } else null
                    }
                    else -> null
                }
                status?.let { ProfileHistoryEntry(reservation, it) }
            }.sortedWith(compareByDescending<ProfileHistoryEntry> { it.reservation.fecha }
                .thenByDescending { it.reservation.horario }
                .thenByDescending { it.reservation.id })

            return ProfileActivity(
                requests = visible.size,
                used = history.count { it.status == ProfileHistoryStatus.Used },
                cancelled = history.count { it.status == ProfileHistoryStatus.Cancelled },
                rejected = history.count { it.status == ProfileHistoryStatus.Rejected },
                history = history
            )
        }
    }
}
