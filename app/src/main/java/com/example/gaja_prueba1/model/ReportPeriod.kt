package com.example.gaja_prueba1.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Período del reporte. [apiName] es el valor que entiende el servidor (DIARIO, SEMANAL, MENSUAL, ANUAL). */
enum class ReportPeriod(val label: String, val apiName: String) {
    TODOS("Todo", "MENSUAL"),
    DIARIO("Hoy", "DIARIO"),
    SEMANAL("Semana", "SEMANAL"),
    MENSUAL("Mes", "MENSUAL"),
    ANUAL("Año", "ANUAL");

    /** Primer y último día ("AAAA-MM-DD") del período, con la misma regla que el servidor. null = sin filtro. */
    fun range(nowMillis: Long = System.currentTimeMillis()): Pair<String, String>? {
        if (this == TODOS) return null
        val zone = TimeZone.getTimeZone("America/Santiago")
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = zone }
        val start = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        val end = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        when (this) {
            SEMANAL -> {
                val backToMonday = (start.get(Calendar.DAY_OF_WEEK) + 5) % 7
                start.add(Calendar.DAY_OF_MONTH, -backToMonday)
                end.timeInMillis = start.timeInMillis
                end.add(Calendar.DAY_OF_MONTH, 6)
            }
            MENSUAL -> {
                start.set(Calendar.DAY_OF_MONTH, 1)
                end.set(Calendar.DAY_OF_MONTH, end.getActualMaximum(Calendar.DAY_OF_MONTH))
            }
            ANUAL -> {
                start.set(Calendar.DAY_OF_YEAR, 1)
                end.set(Calendar.DAY_OF_YEAR, end.getActualMaximum(Calendar.DAY_OF_YEAR))
            }
            else -> Unit
        }
        return format.format(start.time) to format.format(end.time)
    }

    fun contains(date: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val range = range(nowMillis) ?: return true
        val day = date.take(10)
        return day >= range.first && day <= range.second
    }
}