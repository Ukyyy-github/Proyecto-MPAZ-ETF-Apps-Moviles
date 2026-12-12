package cl.mpaz.ticket.data.remote

import retrofit2.http.*

data class LoginDto(val correo: String, val password: String)
data class RegistroDto(val id: String, val nombre: String, val correo: String, val passwordHash: String, val rol: String)
data class UsuarioDto(val id: String, val nombre: String, val correo: String, val rol: String)
data class SesionDto(val token: String, val usuario: UsuarioDto)
data class TicketDto(
    val id: String, val titulo: String, val categoria: String, val ubicacion: String, val descripcion: String,
    val prioridad: String, val estado: String, val solicitanteId: String, val solicitanteNombre: String?,
    val asignadoId: String?, val asignadoNombre: String?, val creadoEn: Long, val actualizadoEn: Long,
    val resueltoEn: Long?, val eliminadoEn: Long?
)
data class ComentarioDto(
    val id: String, val ticketId: String, val autorId: String?, val autorNombre: String?,
    val texto: String, val esCambioAutomatico: Boolean, val creadoEn: Long
)
data class CambiosDto(val tickets: List<TicketDto>, val comentarios: List<ComentarioDto>)
data class DescargaDto(val tickets: List<TicketDto>, val comentarios: List<ComentarioDto>, val asignables: List<UsuarioDto>, val adjuntos: List<AdjuntoDto>)
data class AdjuntoDto(
    val id: String, val ticketId: String, val autorId: String, val autorNombre: String,
    val nombre: String, val tipoMime: String, val creadoEn: Long, val eliminadoEn: Long?
)

interface SyncApi {
    @PUT("api/adjuntos/{id}") suspend fun subirAdjunto(
        @Header("Authorization") token: String, @Path("id") id: String, @Query("ticketId") ticketId: String,
        @Query("nombre") nombre: String, @Query("tipoMime") tipoMime: String,
        @Query("creadoEn") creadoEn: Long, @Body contenido: okhttp3.RequestBody
    )
    @DELETE("api/adjuntos/{id}") suspend fun borrarAdjunto(@Header("Authorization") token: String, @Path("id") id: String)
    @Streaming @GET("api/adjuntos/{id}")
    suspend fun descargarAdjunto(@Header("Authorization") token: String, @Path("id") id: String): okhttp3.ResponseBody
    @POST("api/auth/login") suspend fun login(@Body datos: LoginDto): SesionDto
    @POST("api/auth/registro") suspend fun registro(@Body datos: RegistroDto): SesionDto
    @GET("api/sync") suspend fun bajar(@Header("Authorization") token: String): DescargaDto
    @POST("api/sync") suspend fun subir(@Header("Authorization") token: String, @Body cambios: CambiosDto)
}
