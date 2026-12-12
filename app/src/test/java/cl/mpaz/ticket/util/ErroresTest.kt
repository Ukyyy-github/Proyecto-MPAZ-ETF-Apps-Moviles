package cl.mpaz.ticket.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErroresTest {

    @Test
    fun todas_las_excepciones_propias_heredan_de_MpazException() {
        val errores: List<Throwable> = listOf(
            CredencialesInvalidasException(),
            UsuarioExistenteException(),
            UsuarioNoEncontradoException(),
            PasswordActualIncorrectaException(),
            CodigoRecuperacionInvalidoException("x"),
            ArchivoInvalidoException("x"),
            LimiteAdjuntosException(10),
            PermisoDenegadoException("CAMERA", "x")
        )
        assertTrue(errores.all { it is MpazException })
    }

    @Test
    fun limite_de_adjuntos_incluye_el_maximo_en_el_mensaje() {
        assertEquals("Máximo 10 documentos por ticket", LimiteAdjuntosException(10).mensajeUsuario())
    }

    // Polimorfismo: PermisoDenegadoException sobrescribe mensajeUsuario()
    @Test
    fun permiso_denegado_agrega_la_indicacion_de_ajustes() {
        val mensaje = PermisoDenegadoException("CAMERA", "Necesitamos la cámara.").mensajeUsuario()
        assertEquals("Necesitamos la cámara. Puedes activarlo en los ajustes del teléfono.", mensaje)
    }

    @Test
    fun mensajeParaUsuario_usa_el_mensaje_propio_en_errores_de_la_app() {
        val error: Throwable = CredencialesInvalidasException()
        assertEquals("Correo o contraseña incorrectos", error.mensajeParaUsuario("otro"))
    }

    @Test
    fun mensajeParaUsuario_usa_el_mensaje_de_excepciones_ajenas() {
        assertEquals("falló", IllegalStateException("falló").mensajeParaUsuario("otro"))
    }

    @Test
    fun mensajeParaUsuario_usa_el_texto_por_defecto_si_no_hay_mensaje() {
        assertEquals("otro", IllegalStateException().mensajeParaUsuario("otro"))
    }
}
