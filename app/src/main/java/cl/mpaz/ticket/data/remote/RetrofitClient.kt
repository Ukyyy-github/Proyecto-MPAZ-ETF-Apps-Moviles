package cl.mpaz.ticket.data.remote

import cl.mpaz.ticket.BuildConfig
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

// Crea los servicios Retrofit. Cada servicio tiene su propia URL base.
object RetrofitClient {

    // Se define en build.gradle.kts (propiedad -Pmpaz.url). Por defecto: 10.0.2.2 (emulador).
    // En un celular físico hay que usar la IP del PC en la misma red Wi-Fi.
    private val URL_MICROSERVICIO: String = BuildConfig.URL_MICROSERVICIO

    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS) // si el servidor está apagado, no deja la app colgada
        .readTimeout(8, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .build()

    private fun retrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(http)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    // API externa (terceros)
    val climaApi: ClimaApi by lazy {
        retrofit("https://api.open-meteo.com/").create(ClimaApi::class.java)
    }

    // Microservicio propio (Spring Boot)
    val ticketApi: TicketApi by lazy {
        retrofit(URL_MICROSERVICIO).create(TicketApi::class.java)
    }
}