package cl.mpaz.ticket.data.repository

import cl.mpaz.ticket.data.remote.ClimaActual
import cl.mpaz.ticket.data.remote.ClimaApi
import cl.mpaz.ticket.data.remote.RetrofitClient

// Coordenadas de Santiago
private const val LATITUD_SANTIAGO = -33.45
private const val LONGITUD_SANTIAGO = -70.66

class ClimaRepository(
    private val api: ClimaApi = RetrofitClient.climaApi
) {
    // Result evita que la app se caiga si no hay internet
    suspend fun obtenerClimaSantiago(): Result<ClimaActual> = runCatching {
        api.obtenerClima(LATITUD_SANTIAGO, LONGITUD_SANTIAGO).actual
    }
}

// Convierte el código del clima en texto legible
fun descripcionClima(codigo: Int): String = when (codigo) {
    0 -> "despejado"
    1, 2, 3 -> "parcialmente nublado"
    45, 48 -> "niebla"
    in 51..57 -> "llovizna"
    in 61..67 -> "lluvia"
    in 71..77 -> "nieve"
    in 80..82 -> "chubascos"
    in 95..99 -> "tormenta"
    else -> "sin datos"
}