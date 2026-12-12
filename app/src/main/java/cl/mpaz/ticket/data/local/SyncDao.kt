package cl.mpaz.ticket.data.local

import androidx.room.*
import cl.mpaz.ticket.model.*

@Dao
interface SyncDao {
    @Query("SELECT * FROM adjuntos") suspend fun adjuntos(): List<Adjunto>
    @Upsert suspend fun guardarAdjunto(a: Adjunto): Long
    @Delete suspend fun borrarAdjunto(a: Adjunto)
    @Query("SELECT * FROM usuarios") suspend fun usuarios(): List<Usuario>
    @Query("SELECT * FROM tickets") suspend fun tickets(): List<Ticket>
    @Query("SELECT * FROM comentarios") suspend fun comentarios(): List<Comentario>
    @Upsert suspend fun guardarUsuario(u: Usuario): Long
    @Upsert suspend fun guardarTicket(t: Ticket): Long
    @Upsert suspend fun guardarComentario(c: Comentario): Long
    @Delete suspend fun borrarTicket(t: Ticket)
    @Query("UPDATE tickets SET sincronizadoEn = :version WHERE id = :id")
    suspend fun marcarTicket(id: Long, version: Long)
}
