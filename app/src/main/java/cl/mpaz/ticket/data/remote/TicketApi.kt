package cl.mpaz.ticket.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

// Cuerpo JSON que viaja entre la app y el microservicio
data class TicketDto(
    val id: Long?,
    val titulo: String,
    val categoria: String,
    val ubicacion: String,
    val descripcion: String,
    val prioridad: String?,
    val estado: String?,
    val solicitanteNombre: String?,
    val asignadoNombre: String?,
    val creadoEn: Long
)

// Endpoints del microservicio propio (CRUD de tickets)
interface TicketApi {
    @GET("api/tickets")
    suspend fun listar(): List<TicketDto>

    @POST("api/tickets")
    suspend fun crear(@Body ticket: TicketDto): TicketDto

    @PUT("api/tickets/{id}")
    suspend fun actualizar(@Path("id") id: Long, @Body ticket: TicketDto): TicketDto

    @DELETE("api/tickets/{id}")
    suspend fun eliminar(@Path("id") id: Long): Response<Unit>
}