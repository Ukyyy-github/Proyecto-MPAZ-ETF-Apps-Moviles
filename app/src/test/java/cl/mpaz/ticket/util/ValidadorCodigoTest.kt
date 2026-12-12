package cl.mpaz.ticket.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidadorCodigoTest {
    @Test fun codigo_vacio_pide_ingresarlo() =
        assertEquals("Ingresa el código", Validadores.codigoRecuperacion(""))

    @Test fun codigo_con_letras_es_invalido() =
        assertEquals("El código tiene 6 dígitos", Validadores.codigoRecuperacion("12ab56"))

    @Test fun codigo_corto_es_invalido() =
        assertEquals("El código tiene 6 dígitos", Validadores.codigoRecuperacion("12345"))

    @Test fun codigo_largo_es_invalido() =
        assertEquals("El código tiene 6 dígitos", Validadores.codigoRecuperacion("1234567"))

    @Test fun codigo_de_seis_digitos_es_valido() =
        assertNull(Validadores.codigoRecuperacion("123456"))

    @Test fun codigo_con_espacios_alrededor_es_valido() =
        assertNull(Validadores.codigoRecuperacion(" 123456 "))
}
