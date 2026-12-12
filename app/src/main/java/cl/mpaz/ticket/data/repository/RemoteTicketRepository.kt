package cl.mpaz.ticket.data.repository

import android.util.Log
import cl.mpaz.ticket.data.remote.TicketApi
import cl.mpaz.ticket.data.remote.TicketDto
import cl.mpaz.ticket.model.Categoria
import cl.mpaz.ticket.model.EstadoTicket
import cl.mpaz.ticket.model.Prioridad
import cl.mpaz.ticket.model.Ticket
import cl.mpaz.ticket.model.Usuario
import retrofit2.HttpException
import java.io.IOException

/**
 * Decorador del repositorio local: Room sigue siendo el almacenamiento de la app y,
 * además, cada operación CRUD de tickets se replica en el microservicio.
 * "by local" delega automáticamente todos los métodos que no sobrescribimos.
 */
class RemoteTicketRepository(
    private val local: TicketRepository,
    private val api: TicketApi
) : TicketRepository by local {

    override suspend fun crear(
        titulo: String,
        categoria: Categoria,
        ubicacion: String,
        descripcion: String,
        solicitante: Usuario
    ): Long {
        val id = local.crear(titulo, categoria, ubicacion, descripcion, solicitante)
        enviar(id, esNuevo = true)
        return id
    }

    override suspend fun editar(
        ticketId: Long,
        titulo: String,
        categoria: Categoria,
        ubicacion: String,
        descripcion: String,
        autor: Usuario
    ) {
        local.editar(ticketId, titulo, categoria, ubicacion, descripcion, autor)
        enviar(ticketId)
    }

    override suspend fun eliminar(ticketId: Long) {
        local.eliminar(ticketId)
        intentar("eliminar el ticket $ticketId") { api.eliminar(ticketId) }
    }

    override suspend fun cambiarEstado(ticketId: Long, estado: EstadoTicket, autor: Usuario) {
        local.cambiarEstado(ticketId, estado, autor)
        enviar(ticketId)
    }

    override suspend fun cambiarPrioridad(ticketId: Long, prioridad: Prioridad, autor: Usuario) {
        local.cambiarPrioridad(ticketId, prioridad, autor)
        enviar(ticketId)
    }

    override suspend fun asignar(ticketId: Long, asignado: Usuario, autor: Usuario) {
        local.asignar(ticketId, asignado, autor)
        enviar(ticketId)
    }

    override suspend fun quitarAsignacion(ticketId: Long, autor: Usuario) {
        local.quitarAsignacion(ticketId, autor)
        enviar(ticketId)
    }

    override suspend fun rechazarDuplicado(ticketId: Long, originalId: Long, autor: Usuario) {
        local.rechazarDuplicado(ticketId, originalId, autor)
        enviar(ticketId)
    }

    // Lee el ticket ya guardado en Room y lo manda al microservicio (POST si es nuevo, PUT si no)
    private suspend fun enviar(id: Long, esNuevo: Boolean = false) {
        val dto = local.obtener(id)?.aDto() ?: return
        intentar("enviar el ticket $id") {
            if (esNuevo) api.crear(dto) else api.actualizar(id, dto)
        }
    }

    // Si no hay red o el servidor está apagado, la app no se cae: el dato queda guardado en local
    private suspend fun intentar(accion: String, bloque: suspend () -> Unit) {
        try {
            bloque()
        } catch (e: IOException) {
            // Sin red o servidor apagado: el cambio ya quedó en Room
            Log.w("RemoteTicketRepo", "Sin conexión al intentar $accion: ${e.message}")
        } catch (e: HttpException) {
            // El servidor respondió con error (4xx/5xx)
            Log.w("RemoteTicketRepo", "El servidor rechazó $accion (HTTP ${e.code()})")

        } catch (e: Exception) {
            // Respuesta inesperada (por ejemplo, JSON mal formado): tampoco debe tumbar la app
            Log.w("RemoteTicketRepo", "Error inesperado al intentar $accion: ${e.message}")
        }
    }
}

private fun Ticket.aDto() = TicketDto(
    id = id,
    titulo = titulo,
    categoria = categoria.name,
    ubicacion = ubicacion,
    descripcion = descripcion,
    prioridad = prioridad.name,
    estado = estado.name,
    solicitanteNombre = solicitanteNombre,
    asignadoNombre = asignadoNombre,
    creadoEn = creadoEn
)