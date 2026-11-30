package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.BloqueoDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class AvailabilityPeriod(val label: String) {
    Today("Hoy"),
    ThisWeek("Esta semana"),
    AnyDay("Cualquier día")
}

enum class BookingSeason(val label: String) {
    All("Todas"),
    SpringSummer("Primavera–Verano"),
    AutumnWinter("Otoño–Invierno")
}

class SpaceSearchAvailability(
    private val rules: suspend () -> ReservationRules,
    private val blocks: suspend () -> List<BloqueoDto>,
    private val occupied: suspend (date: String, space: String) -> Set<String>
) {
    suspend fun firstAvailableDays(
        spaces: List<Space>,
        period: AvailabilityPeriod,
        season: BookingSeason,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, String> = coroutineScope {
        val enabled = spaces.filter { it.available }
        if (enabled.isEmpty()) return@coroutineScope emptyMap()
        val reservationRules = rules()
        val days = bookingDays(period, season, reservationRules.maxDaysAhead, nowMillis)
        if (days.isEmpty()) return@coroutineScope emptyMap()

        val blocksBySpace = blocks().groupBy { it.spaceId to it.date }
        val now = Calendar.getInstance(chileTimeZone).apply { timeInMillis = nowMillis }
        val today = iso(now)
        val minutesNow = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        enabled.chunked(4).flatMap { batch ->
            batch.map { space ->
                async {
                    val firstDay = days.firstOrNull { day ->
                        val blocked = blocksBySpace[space.id to day].orEmpty().mapNotNull { interval(it.timeSlot) }
                        val possibleStarts = (reservationRules.openingHour until reservationRules.closingHour)
                            .map { it * 60 }
                            .filter { start ->
                                (day != today || start > minutesNow) && blocked.none { it.overlapsHour(start) }
                            }
                        possibleStarts.isNotEmpty() && run {
                            val reservations = occupied(day, space.name).mapNotNull(::interval)
                            possibleStarts.any { start -> reservations.none { it.overlapsHour(start) } }
                        }
                    }
                    firstDay?.let { space.id to it }
                }
            }.awaitAll().filterNotNull()
        }.toMap()
    }
}

private val chileTimeZone = TimeZone.getTimeZone("America/Santiago")

internal fun bookingDays(
    period: AvailabilityPeriod,
    season: BookingSeason,
    maxDaysAhead: Int,
    nowMillis: Long
): List<String> {
    val day = Calendar.getInstance(chileTimeZone).apply { timeInMillis = nowMillis }
    val daysUntilSunday = (Calendar.SUNDAY - day.get(Calendar.DAY_OF_WEEK) + 7) % 7
    val lastOffset = when (period) {
        AvailabilityPeriod.Today -> 0
        AvailabilityPeriod.ThisWeek -> minOf(daysUntilSunday, maxDaysAhead)
        AvailabilityPeriod.AnyDay -> maxDaysAhead
    }

    return (0..lastOffset).mapNotNull {
        val month = day.get(Calendar.MONTH)
        val isWarm = month < Calendar.MARCH || month >= Calendar.SEPTEMBER
        val include = season == BookingSeason.All || (season == BookingSeason.SpringSummer) == isWarm
        val date = iso(day)
        day.add(Calendar.DAY_OF_YEAR, 1)
        date.takeIf { include }
    }
}

private fun iso(day: Calendar): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = chileTimeZone }.format(day.time)

private data class TimeInterval(val start: Int, val end: Int) {
    fun overlapsHour(hour: Int) = start < hour + 60 && hour < end
}

private fun interval(slot: String): TimeInterval? {
    val parts = slot.split('-')
    if (parts.size != 2) return null
    val start = minutes(parts[0].trim()) ?: return null
    val end = minutes(parts[1].trim()) ?: return null
    return TimeInterval(start, end).takeIf { start < end }
}

private fun minutes(time: String): Int? {
    val parts = time.split(':')
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    return (hour * 60 + minute).takeIf { hour in 0..23 && minute in 0..59 }
}
