package cl.mpaz.ticket.util

import cl.mpaz.ticket.model.Adjunto
import cl.mpaz.ticket.model.EstadoTicket
import cl.mpaz.ticket.model.Rol
import cl.mpaz.ticket.model.Ticket
import cl.mpaz.ticket.model.Usuario
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasTicketTest {

    // Los modelos se simulan con MockK: solo configuramos los campos que usan las reglas
    private fun usuario(rol: Rol, idUsuario: Long = 1L): Usuario {
        val u = mockk<Usuario>()
        every { u.rol } returns rol
        every { u.id } returns idUsuario
        return u
    }

    private fun ticket(
        estado: EstadoTicket = EstadoTicket.PENDIENTE,
        solicitante: Long = 1L,
        asignado: Long? = null
    ): Ticket {
        val t = mockk<Ticket>()
        every { t.estado } returns estado
        every { t.solicitanteId } returns solicitante
        every { t.asignadoId } returns asignado
        return t
    }

    // ---------- Crear ----------
    @Test
    fun auxiliar_no_puede_crear() = assertFalse(ReglasTicket.puedeCrear(usuario(Rol.AUXILIAR)))

    @Test
    fun funcionario_y_encargado_pueden_crear() {
        assertTrue(ReglasTicket.puedeCrear(usuario(Rol.FUNCIONARIO)))
        assertTrue(ReglasTicket.puedeCrear(usuario(Rol.ENCARGADO_TI)))
    }

    // ---------- Editar / eliminar ----------
    @Test
    fun encargado_puede_editar_cualquier_ticket() =
        assertTrue(ReglasTicket.puedeEditar(usuario(Rol.ENCARGADO_TI), ticket(EstadoTicket.CERRADO, solicitante = 9L)))

    @Test
    fun funcionario_edita_su_ticket_pendiente() =
        assertTrue(ReglasTicket.puedeEditar(usuario(Rol.FUNCIONARIO, 1L), ticket(solicitante = 1L)))

    @Test
    fun funcionario_no_edita_si_el_ticket_ya_esta_en_proceso() =
        assertFalse(
            ReglasTicket.puedeEditar(usuario(Rol.FUNCIONARIO, 1L), ticket(EstadoTicket.EN_PROCESO, solicitante = 1L))
        )

    @Test
    fun funcionario_no_edita_ticket_ajeno() =
        assertFalse(ReglasTicket.puedeEditar(usuario(Rol.FUNCIONARIO, 1L), ticket(solicitante = 2L)))

    @Test
    fun auxiliar_no_puede_editar_ni_eliminar() {
        val aux = usuario(Rol.AUXILIAR)
        assertFalse(ReglasTicket.puedeEditar(aux, ticket()))
        assertFalse(ReglasTicket.puedeEliminar(aux, ticket()))
    }

    // ---------- Asignar y priorizar ----------
    @Test
    fun solo_el_encargado_puede_asignar_y_priorizar() {
        assertTrue(ReglasTicket.puedeAsignar(usuario(Rol.ENCARGADO_TI)))
        assertFalse(ReglasTicket.puedeAsignar(usuario(Rol.FUNCIONARIO)))
        assertTrue(ReglasTicket.puedePriorizar(usuario(Rol.ENCARGADO_TI)))
        assertFalse(ReglasTicket.puedePriorizar(usuario(Rol.AUXILIAR)))
    }

    @Test
    fun encargado_puede_autoasignarse_si_no_lo_tiene_asignado() =
        assertTrue(ReglasTicket.puedeAutoAsignarse(usuario(Rol.ENCARGADO_TI, 1L), ticket(asignado = null)))

    @Test
    fun encargado_no_puede_autoasignarse_si_ya_es_suyo() =
        assertFalse(ReglasTicket.puedeAutoAsignarse(usuario(Rol.ENCARGADO_TI, 1L), ticket(asignado = 1L)))

    @Test
    fun funcionario_no_puede_autoasignarse() =
        assertFalse(ReglasTicket.puedeAutoAsignarse(usuario(Rol.FUNCIONARIO, 1L), ticket()))

    // ---------- Comentar y solo lectura ----------
    @Test
    fun solicitante_puede_comentar() =
        assertTrue(ReglasTicket.puedeComentar(usuario(Rol.FUNCIONARIO, 1L), ticket(solicitante = 1L)))

    @Test
    fun asignado_puede_comentar() =
        assertTrue(ReglasTicket.puedeComentar(usuario(Rol.AUXILIAR, 3L), ticket(solicitante = 1L, asignado = 3L)))

    @Test
    fun usuario_ajeno_no_puede_comentar_y_ve_solo_lectura() {
        val ajeno = usuario(Rol.FUNCIONARIO, 5L)
        val t = ticket(solicitante = 1L, asignado = 3L)
        assertFalse(ReglasTicket.puedeComentar(ajeno, t))
        assertTrue(ReglasTicket.esSoloLectura(ajeno, t))
    }

    // ---------- Adjuntos ----------
    @Test
    fun no_se_puede_adjuntar_en_ticket_cerrado() =
        assertFalse(ReglasTicket.puedeAdjuntar(usuario(Rol.ENCARGADO_TI), ticket(EstadoTicket.CERRADO)))

    @Test
    fun participante_puede_adjuntar_en_ticket_abierto() =
        assertTrue(ReglasTicket.puedeAdjuntar(usuario(Rol.FUNCIONARIO, 1L), ticket(solicitante = 1L)))

    @Test
    fun puede_eliminar_adjunto_el_encargado_o_quien_lo_subio() {
        val adjunto = mockk<Adjunto>()
        every { adjunto.subidoPorId } returns 2L
        assertTrue(ReglasTicket.puedeEliminarAdjunto(usuario(Rol.ENCARGADO_TI, 9L), adjunto))
        assertTrue(ReglasTicket.puedeEliminarAdjunto(usuario(Rol.FUNCIONARIO, 2L), adjunto))
        assertFalse(ReglasTicket.puedeEliminarAdjunto(usuario(Rol.FUNCIONARIO, 7L), adjunto))
    }

    // ---------- Estados permitidos ----------
    @Test
    fun encargado_puede_cambiar_a_cualquier_estado_menos_el_actual() {
        val estados = ReglasTicket.estadosPermitidos(usuario(Rol.ENCARGADO_TI), ticket(EstadoTicket.EN_PROCESO))
        assertFalse(estados.contains(EstadoTicket.EN_PROCESO))
        assertTrue(estados.contains(EstadoTicket.CERRADO))
    }

    @Test
    fun auxiliar_asignado_solo_puede_pasar_a_solucionado_desde_en_proceso() =
        assertEquals(
            listOf(EstadoTicket.SOLUCIONADO),
            ReglasTicket.estadosPermitidos(
                usuario(Rol.AUXILIAR, 3L),
                ticket(EstadoTicket.EN_PROCESO, solicitante = 1L, asignado = 3L)
            )
        )

    @Test
    fun auxiliar_no_asignado_no_puede_cambiar_estado() =
        assertTrue(ReglasTicket.estadosPermitidos(usuario(Rol.AUXILIAR, 3L), ticket(asignado = 8L)).isEmpty())

    @Test
    fun funcionario_solo_puede_cerrar_su_ticket_solucionado() =
        assertEquals(
            listOf(EstadoTicket.CERRADO),
            ReglasTicket.estadosPermitidos(
                usuario(Rol.FUNCIONARIO, 1L),
                ticket(EstadoTicket.SOLUCIONADO, solicitante = 1L)
            )
        )

    @Test
    fun funcionario_no_puede_cambiar_estado_si_no_esta_solucionado() =
        assertTrue(ReglasTicket.estadosPermitidos(usuario(Rol.FUNCIONARIO, 1L), ticket(solicitante = 1L)).isEmpty())
}