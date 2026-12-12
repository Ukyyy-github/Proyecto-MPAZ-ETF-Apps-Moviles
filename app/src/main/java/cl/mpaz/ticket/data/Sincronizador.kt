package cl.mpaz.ticket.data

import android.content.Context
import android.util.Log
import java.io.File
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import cl.mpaz.ticket.data.local.SyncDao
import cl.mpaz.ticket.data.remote.*
import cl.mpaz.ticket.data.repository.TicketRepository
import cl.mpaz.ticket.data.repository.UsuarioRepository
import cl.mpaz.ticket.model.*
import cl.mpaz.ticket.session.SesionActual
import cl.mpaz.ticket.util.ReglasTicket
import cl.mpaz.ticket.util.Seguridad
import com.google.gson.Gson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

/** Offline primero: todo se guarda en Room y aquí se sube y descarga cuando hay conexión. */
class Sincronizador(
    context: Context,
    private val dao: SyncDao,
    private val api: SyncApi,
    private val sesion: SesionActual
) {
    private val prefs = context.getSharedPreferences("mpaz_sync", Context.MODE_PRIVATE)
    private val candado = Mutex()
    private val gson = Gson()
    private val carpeta = File(context.filesDir, "adjuntos").apply { mkdirs() }

    /** Sube las cuentas creadas en este teléfono, haya o no una sesión abierta. */
    private suspend fun subirCuentas() {
        dao.usuarios().filter {
            it.uuid.isNotEmpty() && it.passwordHash.isNotEmpty() && !prefs.contains("t_${it.correo}") &&
                (it.rol == Rol.CLIENTE || it.rol == Rol.FUNCIONARIO)
        }.forEach { u ->
            try {
                val r = api.registro(RegistroDto(u.uuid, u.nombre, u.correo, u.passwordHash, u.rol.name))
                prefs.edit().putString("t_${u.correo}", r.token).apply()
            } catch (e: HttpException) {
                Log.w("Sync", "Cuenta ${u.correo} no subida: HTTP ${e.code()}")
            }
        }
    }

    fun anotarAdjuntoBorrado(uuid: String) {
        prefs.edit().putStringSet("adj_borrados", adjuntosBorrados() + uuid).apply()
    }

    suspend fun uuidAdjunto(id: Long): String? = dao.adjuntos().find { it.id == id }?.uuid

    private fun adjuntosBorrados(): Set<String> = prefs.getStringSet("adj_borrados", emptySet()).orEmpty()

    private suspend fun sincronizarAdjuntos(token: String, yo: Usuario) {
        adjuntosBorrados().forEach { uuid ->
            api.borrarAdjunto(token, uuid)
            prefs.edit().putStringSet("adj_borrados", adjuntosBorrados() - uuid).apply()
        }
        val uuidTicket = dao.tickets().associate { it.id to it.uuid }
        dao.adjuntos().filter { !it.sincronizado && it.subidoPorId == yo.id }.forEach { a ->
            val archivo = File(a.ruta)
            val ticket = uuidTicket[a.ticketId]
            if (ticket == null || !archivo.exists()) return@forEach
            api.subirAdjunto(
                token, a.uuid, ticket, a.nombre, a.tipoMime, a.creadoEn,
                archivo.asRequestBody("application/octet-stream".toMediaType())
            )
            dao.guardarAdjunto(a.copy(sincronizado = true))
        }
        val idTicket = dao.tickets().associate { it.uuid to it.id }
        api.bajar(token).adjuntos.forEach { d ->
            val actual = dao.adjuntos().find { it.uuid == d.id }
            if (d.eliminadoEn != null) {
                if (actual != null) {
                    File(actual.ruta).delete()
                    dao.borrarAdjunto(actual)
                }
            } else if (actual == null && d.id !in adjuntosBorrados()) {
                val ticketId = idTicket[d.ticketId] ?: return@forEach
                val destino = File(carpeta, d.id + "_" + d.nombre.replace(Regex("[^A-Za-z0-9._-]"), "_"))
                api.descargarAdjunto(token, d.id).byteStream().use { entrada ->
                    destino.outputStream().use { entrada.copyTo(it) }
                }
                val autor = usuarioLocal(d.autorId, d.autorNombre)
                dao.guardarAdjunto(Adjunto(
                    uuid = d.id, sincronizado = true, ticketId = ticketId, nombre = d.nombre,
                    tipoMime = d.tipoMime, ruta = destino.absolutePath, tamano = destino.length(),
                    subidoPorId = autor.id, subidoPorNombre = autor.nombre, creadoEn = d.creadoEn
                ))
            }
        }
    }

    /** Guarda el usuario y el token que entrega la API. */
    suspend fun entrar(correo: String, password: String) {
        val r = api.login(LoginDto(correo, password))
        guardarUsuario(r.usuario, Seguridad.hash(password))
        prefs.edit().putString("t_${r.usuario.correo}", r.token).apply()
    }

    private suspend fun guardarUsuario(d: UsuarioDto, hash: String? = null): Usuario {
        val todos = dao.usuarios()
        val actual = todos.find { it.uuid == d.id } ?: todos.find { it.correo == d.correo }
        val nuevo = Usuario(
            id = actual?.id ?: 0, uuid = d.id, nombre = d.nombre, correo = d.correo,
            passwordHash = hash ?: actual?.passwordHash ?: "", rol = Rol.valueOf(d.rol)
        )
        val id = dao.guardarUsuario(nuevo)
        return if (actual == null) nuevo.copy(id = id) else nuevo
    }

    /** Recuerda un ticket borrado sin conexión para avisar al servidor. */
    suspend fun anotarBorrado(ticketId: Long) {
        val t = dao.tickets().find { it.id == ticketId } ?: return
        val ahora = System.currentTimeMillis()
        val dto = t.aDto(dao.usuarios()).copy(actualizadoEn = ahora, eliminadoEn = ahora)
        prefs.edit().putStringSet("borrados", borrados() + gson.toJson(dto)).apply()
    }

    private fun borrados(): Set<String> = prefs.getStringSet("borrados", emptySet()).orEmpty()

    suspend fun sincronizar() = candado.withLock {
        try {
            subirCuentas()
            val yo = sesion.usuario.value ?: return@withLock
            var usuarios = dao.usuarios()
            val local = usuarios.find { it.id == yo.id } ?: return@withLock
            val token = "Bearer " + (prefs.getString("t_${local.correo}", null) ?: run {
                // Cuenta creada sin conexión: se registra ahora
                val r = api.registro(RegistroDto(local.uuid, local.nombre, local.correo, local.passwordHash, local.rol.name))
                prefs.edit().putString("t_${local.correo}", r.token).apply()
                r.token
            })

            // 1) Subir lo pendiente
            val pendientes = dao.tickets().filter {
                it.actualizadoEn > it.sincronizadoEn && (it.sincronizadoEn > 0 || it.solicitanteId == yo.id)
            }
            val uuidDe = dao.tickets().associate { it.id to it.uuid }
            val notas = dao.comentarios().filter { !it.sincronizado && it.autorId == yo.id }
            val eliminados = borrados()
            api.subir(token, CambiosDto(
                pendientes.map { it.aDto(usuarios) } + eliminados.map { gson.fromJson(it, TicketDto::class.java) },
                notas.mapNotNull { c ->
                    uuidDe[c.ticketId]?.let {
                        ComentarioDto(c.uuid, it, null, null, c.texto, c.esCambioAutomatico, c.creadoEn)
                    }
                }
            ))
            pendientes.forEach { dao.marcarTicket(it.id, it.actualizadoEn) }
            notas.forEach { dao.guardarComentario(it.copy(sincronizado = true)) }
            prefs.edit().putStringSet("borrados", borrados() - eliminados).apply()

            // 2) Descargar
            val datos = api.bajar(token)
            datos.asignables.forEach { guardarUsuario(it) }
            datos.tickets.forEach { d ->
                val actual = dao.tickets().find { it.uuid == d.id }
                if (actual != null && actual.actualizadoEn > actual.sincronizadoEn) return@forEach
                if (d.eliminadoEn != null) {
                    actual?.let { dao.borrarTicket(it) }
                    return@forEach
                }
                val autor = usuarioLocal(d.solicitanteId, d.solicitanteNombre)
                val asignado = d.asignadoId?.let { usuarioLocal(it, d.asignadoNombre) }
                dao.guardarTicket(Ticket(
                    id = actual?.id ?: 0, uuid = d.id, sincronizadoEn = d.actualizadoEn,
                    titulo = d.titulo, categoria = Categoria.valueOf(d.categoria), ubicacion = d.ubicacion,
                    descripcion = d.descripcion, prioridad = Prioridad.valueOf(d.prioridad),
                    estado = EstadoTicket.valueOf(d.estado), solicitanteId = autor.id,
                    solicitanteNombre = autor.nombre, asignadoId = asignado?.id, asignadoNombre = asignado?.nombre,
                    creadoEn = d.creadoEn, actualizadoEn = d.actualizadoEn, resueltoEn = d.resueltoEn
                ))
            }
            // Lo que ya no puedo ver en el servidor se quita del teléfono
            val visibles = datos.tickets.map { it.id }.toSet()
            dao.tickets().filter {
                it.sincronizadoEn >= it.actualizadoEn && it.uuid !in visibles && ReglasTicket.puedeVer(yo, it)
            }.forEach { dao.borrarTicket(it) }

            val idDe = dao.tickets().associate { it.uuid to it.id }
            val conocidos = dao.comentarios().map { it.uuid }.toSet()
            datos.comentarios.filter { it.id !in conocidos }.forEach { c ->
                val ticketId = idDe[c.ticketId] ?: return@forEach
                val autor = usuarioLocal(c.autorId!!, c.autorNombre)
                dao.guardarComentario(Comentario(
                    uuid = c.id, sincronizado = true, ticketId = ticketId, autorId = autor.id,
                    autorNombre = autor.nombre, texto = c.texto,
                    esCambioAutomatico = c.esCambioAutomatico, creadoEn = c.creadoEn
                ))
            }
            sincronizarAdjuntos(token, yo)
        } catch (e: HttpException) {
            if (e.code() == 401) prefs.edit().remove("t_${sesion.usuario.value?.correo}").apply()
            Log.w("Sync", "HTTP ${e.code()}")
        } catch (e: Exception) {
            Log.w("Sync", "Sin sincronizar: ${e.message}") // se reintenta después
        }
    }

    private suspend fun usuarioLocal(uuid: String, nombre: String?): Usuario =
        dao.usuarios().find { it.uuid == uuid }
            ?: guardarUsuario(UsuarioDto(uuid, nombre ?: "Usuario", "$uuid@remoto", "CLIENTE"))

    private fun Ticket.aDto(usuarios: List<Usuario>) = TicketDto(
        uuid, titulo, categoria.name, ubicacion, descripcion, prioridad.name, estado.name,
        usuarios.first { it.id == solicitanteId }.uuid, null,
        usuarios.find { it.id == asignadoId }?.uuid?.ifEmpty { null }, null,
        creadoEn, actualizadoEn, resueltoEn, null
    )
}

/** Intenta iniciar sesión en la API; sin conexión usa la cuenta guardada en el teléfono. */
class UsuarioSincronizado(private val local: UsuarioRepository, private val sync: Sincronizador) :
    UsuarioRepository by local {
    override suspend fun iniciarSesion(correo: String, password: String): Result<Usuario> {
        runCatching { sync.entrar(correo.trim().lowercase(), password) }
        return local.iniciarSesion(correo, password)
    }
}

class TicketSincronizado(private val local: TicketRepository, private val sync: Sincronizador) :
    TicketRepository by local {
    override suspend fun eliminarAdjunto(adjuntoId: Long, autor: Usuario) {
        sync.uuidAdjunto(adjuntoId)?.let { sync.anotarAdjuntoBorrado(it) }
        local.eliminarAdjunto(adjuntoId, autor)
    }

    override suspend fun eliminar(ticketId: Long) {
        sync.anotarBorrado(ticketId)
        local.eliminar(ticketId)
    }
}
