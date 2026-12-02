package com.example.gaja_prueba1.data.remote

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Query

/** Reportes del microservicio de reservas. El token se agrega solo (AuthTokenInterceptor). */
interface ReportesApi {
    @GET("api/reportes/reservas/pdf")
    suspend fun pdf(
        @Query("periodo") periodo: String,
        @Query("agrupacion") agrupacion: String
    ): ResponseBody
}