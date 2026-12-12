package cl.mpaz.ticket.data.repository

import cl.mpaz.ticket.data.local.UsuarioDao
import cl.mpaz.ticket.model.Rol
import cl.mpaz.ticket.model.Usuario
import cl.mpaz.ticket.util.CodigoRecuperacionInvalidoException
import cl.mpaz.ticket.util.CredencialesInvalidasException
import cl.mpaz.ticket.util.PasswordActualIncorrectaException
import cl.mpaz.ticket.util.Seguridad
import cl.mpaz.ticket.util.UsuarioExistenteException
import cl.mpaz.ticket.util.UsuarioNoEncontradoException
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class LocalUsuarioRepository(
    private val dao: UsuarioDao,
    private val reloj: () -> Long = { System.currentTimeMillis() },
    private val generarCodigo: () -> String = {
        String.format(Locale.ROOT, "%06d", SecureRandom().nextInt(1_000_000))
    }
) : UsuarioRepository {

    private class CodigoGuardado(val codigo: String, val expiraEn: Long)

    // Códigos de recuperación vigentes, por correo. Viven solo en memoria y expiran a los 10 minutos.
    private val codigos = ConcurrentHashMap<String, CodigoGuardado>()

    override suspend fun registrar(
        nombre: String,
        correo: String,
        password: String,
        rol: Rol
    ): Result<Usuario> {
        val correoNormalizado = correo.trim().lowercase()
        if (dao.buscarPorCorreo(correoNormalizado) != null) {
            return Result.failure(UsuarioExistenteException())
        }
        val nuevo = Usuario(
            nombre = nombre.trim(),
            correo = correoNormalizado,
            passwordHash = Seguridad.hash(password),
            rol = rol
        )
        val id = dao.insertar(nuevo)
        return Result.success(nuevo.copy(id = id))
    }

    override suspend fun iniciarSesion(correo: String, password: String): Result<Usuario> {
        val usuario = dao.buscarPorCorreo(correo.trim().lowercase())
        return if (usuario == null || usuario.passwordHash != Seguridad.hash(password)) {
            Result.failure(CredencialesInvalidasException())
        } else {
            Result.success(usuario)
        }
    }

    override suspend fun obtener(id: Long): Usuario? = dao.buscarPorId(id)

    override suspend fun listarAsignables(): List<Usuario> =
        dao.listarPorRol(Rol.ENCARGADO_TI) + dao.listarPorRol(Rol.AUXILIAR)

    override suspend fun actualizarNombre(id: Long, nombre: String): Result<Usuario> {
        val usuario = dao.buscarPorId(id)
            ?: return Result.failure(UsuarioNoEncontradoException())
        val limpio = nombre.trim()
        val actualizado = usuario.copy(nombre = limpio)
        dao.actualizar(actualizado)
        dao.renombrarEnSolicitudes(id, limpio)
        dao.renombrarEnAsignaciones(id, limpio)
        dao.renombrarEnComentarios(id, limpio)
        dao.renombrarEnAdjuntos(id, limpio)
        return Result.success(actualizado)
    }

    override suspend fun cambiarPassword(id: Long, actual: String, nueva: String): Result<Unit> {
        val usuario = dao.buscarPorId(id)
            ?: return Result.failure(UsuarioNoEncontradoException())
        if (usuario.passwordHash != Seguridad.hash(actual)) {
            return Result.failure(PasswordActualIncorrectaException())
        }
        dao.actualizar(usuario.copy(passwordHash = Seguridad.hash(nueva)))
        return Result.success(Unit)
    }

    override suspend fun solicitarCodigoRecuperacion(correo: String): Result<String> {
        val clave = correo.trim().lowercase()
        if (dao.buscarPorCorreo(clave) == null) {
            return Result.failure(UsuarioNoEncontradoException())
        }
        val codigo = generarCodigo()
        codigos[clave] = CodigoGuardado(codigo, reloj() + VIGENCIA_CODIGO_MS)
        return Result.success(codigo)
    }

    override suspend fun restablecerPassword(correo: String, codigo: String, nueva: String): Result<Unit> {
        val clave = correo.trim().lowercase()
        val guardado = codigos[clave]
            ?: return Result.failure(CodigoRecuperacionInvalidoException("Solicita un código nuevo"))
        if (reloj() > guardado.expiraEn) {
            codigos.remove(clave)
            return Result.failure(CodigoRecuperacionInvalidoException("El código expiró, solicita uno nuevo"))
        }
        if (guardado.codigo != codigo.trim()) {
            return Result.failure(CodigoRecuperacionInvalidoException("El código no es correcto"))
        }
        val usuario = dao.buscarPorCorreo(clave)
            ?: return Result.failure(UsuarioNoEncontradoException())
        dao.actualizar(usuario.copy(passwordHash = Seguridad.hash(nueva)))
        codigos.remove(clave) // el código sirve una sola vez
        return Result.success(Unit)
    }

    private companion object {
        const val VIGENCIA_CODIGO_MS = 10 * 60 * 1000L
    }
}
