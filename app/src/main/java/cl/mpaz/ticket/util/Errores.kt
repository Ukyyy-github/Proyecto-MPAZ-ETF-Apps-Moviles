package cl.mpaz.ticket.util

/**
 * Jerarquía de errores propios de la app (herencia).
 * Cada subclase representa un fallo concreto y los ViewModels los capturan de forma
 * específica; [mensajeUsuario] se puede sobrescribir (polimorfismo) para cambiar
 * el texto que ve la persona en pantalla.
 */
sealed class MpazException(mensaje: String, causa: Throwable? = null) : Exception(mensaje, causa) {
    open fun mensajeUsuario(): String = message ?: "Ocurrió un error inesperado"
}

class CredencialesInvalidasException : MpazException("Correo o contraseña incorrectos")

class UsuarioExistenteException : MpazException("Ya existe una cuenta con ese correo")

class UsuarioNoEncontradoException : MpazException("No encontramos esa cuenta")

class PasswordActualIncorrectaException : MpazException("La contraseña actual no es correcta")

class CodigoRecuperacionInvalidoException(motivo: String) : MpazException(motivo)

class ArchivoInvalidoException(motivo: String, causa: Throwable? = null) : MpazException(motivo, causa)

class LimiteAdjuntosException(maximo: Int) : MpazException("Máximo $maximo documentos por ticket")

class PermisoDenegadoException(val permiso: String, detalle: String) : MpazException(detalle) {
    override fun mensajeUsuario(): String = "$message Puedes activarlo en los ajustes del teléfono."
}

/** Texto para mostrar en la interfaz: usa el mensaje propio si el error es de la app. */
fun Throwable.mensajeParaUsuario(porDefecto: String): String = when (this) {
    is MpazException -> mensajeUsuario()
    else -> message?.takeIf { it.isNotBlank() } ?: porDefecto
}
