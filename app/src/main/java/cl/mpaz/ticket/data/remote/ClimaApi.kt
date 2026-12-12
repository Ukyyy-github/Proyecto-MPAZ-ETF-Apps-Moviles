package cl.mpaz.ticket.data.remote


import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

// Respuesta JSON de Open-Meteo (solo los campos que usamos)
data class ClimaRespuesta(
    @SerializedName("current") val actual: ClimaActual
)

data class ClimaActual(
    @SerializedName("temperature_2m") val temperatura: Double,
    @SerializedName("weather_code") val codigo: Int
)

// Interfaz Retrofit: define el endpoint de la API externa
interface ClimaApi {
    @GET("v1/forecast")
    suspend fun obtenerClima(
        @Query("latitude") latitud: Double,
        @Query("longitude") longitud: Double,
        @Query("current") campos: String = "temperature_2m,weather_code"
    ): ClimaRespuesta
}