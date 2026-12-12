package cl.mpaz.ticket.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidadoresTest {

    @Test
    fun nombre_vacio_da_error() = assertEquals("Ingresa tu nombre", Validadores.nombre("  "))

    @Test
    fun nombre_corto_da_error() = assertEquals("Debe tener al menos 3 caracteres", Validadores.nombre("ab"))

    @Test
    fun nombre_largo_da_error() = assertEquals("Máximo 50 caracteres", Validadores.nombre("a".repeat(51)))

    @Test
    fun nombre_valido_no_da_error() = assertNull(Validadores.nombre("Ana Pérez"))

    @Test
    fun correo_vacio_da_error() = assertEquals("Ingresa tu correo", Validadores.correo(""))

    @Test
    fun correo_sin_arroba_da_error() = assertEquals("Correo no válido", Validadores.correo("correo.com"))

    @Test
    fun correo_valido_no_da_error() = assertNull(Validadores.correo("ana@mpaz.cl"))

    @Test
    fun passwordLogin_vacia_da_error() = assertEquals("Ingresa tu contraseña", Validadores.passwordLogin(""))

    @Test
    fun passwordLogin_con_texto_es_valida() = assertNull(Validadores.passwordLogin("x"))

    @Test
    fun passwordRegistro_vacia_da_error() = assertEquals("Ingresa una contraseña", Validadores.passwordRegistro(""))

    @Test
    fun passwordRegistro_corta_da_error() = assertEquals("Mínimo 8 caracteres", Validadores.passwordRegistro("abc1"))

    @Test
    fun passwordRegistro_sin_letras_da_error() =
        assertEquals("Debe incluir al menos una letra", Validadores.passwordRegistro("12345678"))

    @Test
    fun passwordRegistro_sin_numeros_da_error() =
        assertEquals("Debe incluir al menos un número", Validadores.passwordRegistro("abcdefgh"))

    @Test
    fun passwordRegistro_valida_no_da_error() = assertNull(Validadores.passwordRegistro("clave1234"))

    @Test
    fun nuevaPassword_igual_a_la_actual_da_error() =
        assertEquals("La nueva contraseña debe ser distinta", Validadores.nuevaPassword("clave1234", "clave1234"))

    @Test
    fun nuevaPassword_distinta_y_valida_no_da_error() =
        assertNull(Validadores.nuevaPassword("clave1234", "otraClave99"))

    @Test
    fun nuevaPassword_debil_da_error_de_registro() =
        assertEquals("Mínimo 8 caracteres", Validadores.nuevaPassword("clave1234", "a1"))

    @Test
    fun confirmacion_vacia_da_error() = assertEquals("Repite la contraseña", Validadores.confirmacion("clave1234", ""))

    @Test
    fun confirmacion_distinta_da_error() =
        assertEquals("Las contraseñas no coinciden", Validadores.confirmacion("clave1234", "clave9999"))

    @Test
    fun confirmacion_igual_no_da_error() = assertNull(Validadores.confirmacion("clave1234", "clave1234"))

    @Test
    fun tituloTicket_vacio_da_error() = assertEquals("Ingresa un título", Validadores.tituloTicket(""))

    @Test
    fun tituloTicket_corto_da_error() =
        assertEquals("Debe tener al menos 5 caracteres", Validadores.tituloTicket("abcd"))

    @Test
    fun tituloTicket_largo_da_error() = assertEquals("Máximo 60 caracteres", Validadores.tituloTicket("a".repeat(61)))

    @Test
    fun tituloTicket_valido_no_da_error() = assertNull(Validadores.tituloTicket("Foco quemado"))

    @Test
    fun ubicacion_vacia_da_error() = assertEquals("Indica dónde está el problema", Validadores.ubicacion(" "))

    @Test
    fun ubicacion_corta_da_error() = assertEquals("Debe tener al menos 3 caracteres", Validadores.ubicacion("ab"))

    @Test
    fun ubicacion_valida_no_da_error() = assertNull(Validadores.ubicacion("Biblioteca"))

    @Test
    fun descripcion_vacia_da_error() = assertEquals("Describe el problema", Validadores.descripcion(""))

    @Test
    fun descripcion_corta_da_error() =
        assertEquals("Cuéntanos un poco más (mínimo 10 caracteres)", Validadores.descripcion("corta"))

    @Test
    fun descripcion_larga_da_error() =
        assertEquals("Máximo 500 caracteres", Validadores.descripcion("a".repeat(501)))

    @Test
    fun descripcion_valida_no_da_error() = assertNull(Validadores.descripcion("La luz de la sala no enciende"))

    @Test
    fun comentario_vacio_da_error() = assertEquals("Escribe un comentario", Validadores.comentario(" "))

    @Test
    fun comentario_con_texto_es_valido() = assertNull(Validadores.comentario("hola"))
}