package cl.mpaz.ticket.ui.tickets

import cl.mpaz.ticket.data.remote.ClimaActual
import cl.mpaz.ticket.data.repository.ClimaRepository
import cl.mpaz.ticket.data.repository.TicketRepository
import cl.mpaz.ticket.model.EstadoTicket
import cl.mpaz.ticket.model.Rol
import cl.mpaz.ticket.model.Ticket
import cl.mpaz.ticket.model.Usuario
import cl.mpaz.ticket.session.SesionActual
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TicketListViewModelTest {

    // Reemplaza el hilo principal de Android, que no existe en pruebas unitarias
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun usuario(rol: Rol, idUsuario: Long = 1L): Usuario {
        val u = mockk<Usuario>()
        every { u.rol } returns rol
        every { u.id } returns idUsuario
        return u
    }

    private fun ticket(estado: EstadoTicket, solicitante: Long, asignado: Long? = null): Ticket {
        val t = mockk<Ticket>()
        every { t.estado } returns estado
        every { t.solicitanteId } returns solicitante
        every { t.asignadoId } returns asignado
        return t
    }

    // Se simulan el repositorio, la sesión y la API del clima: no queremos base de datos ni red reales
    private fun crearViewModel(
        usuario: Usuario,
        tickets: List<Ticket> = emptyList(),
        sesion: SesionActual = mockk(relaxed = true),
        clima: Result<ClimaActual> = Result.failure(Exception("sin red"))
    ): TicketListViewModel {
        val repo = mockk<TicketRepository>()
        every { repo.observarTodos() } returns flowOf(tickets)
        every { sesion.usuario } returns MutableStateFlow(usuario)
        val climaRepo = mockk<ClimaRepository>()
        coEvery { climaRepo.obtenerClimaSantiago() } returns clima
        return TicketListViewModel(repo, sesion, climaRepo)
    }

    // Los StateFlow con stateIn solo emiten si alguien los está observando
    private fun TestScope.observarTickets(vm: TicketListViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.tickets.collect {} }
    }

    @Test
    fun vista_inicial_del_funcionario_es_mios() {
        val vm = crearViewModel(usuario(Rol.FUNCIONARIO))
        assertEquals(VistaTickets.MIOS, vm.vista.value)
    }

    @Test
    fun vista_inicial_del_auxiliar_es_asignados() {
        val vm = crearViewModel(usuario(Rol.AUXILIAR))
        assertEquals(VistaTickets.ASIGNADOS, vm.vista.value)
    }

    @Test
    fun vista_inicial_del_encargado_es_todos() {
        val vm = crearViewModel(usuario(Rol.ENCARGADO_TI))
        assertEquals(VistaTickets.TODOS, vm.vista.value)
    }

    @Test
    fun vista_mios_muestra_solo_los_tickets_del_usuario() = runTest {
        val mio = ticket(EstadoTicket.PENDIENTE, solicitante = 1L)
        val ajeno = ticket(EstadoTicket.PENDIENTE, solicitante = 2L)
        val vm = crearViewModel(usuario(Rol.FUNCIONARIO, 1L), listOf(mio, ajeno))
        observarTickets(vm)
        assertEquals(listOf(mio), vm.tickets.value)
    }

    @Test
    fun vista_asignados_muestra_solo_los_asignados_al_usuario() = runTest {
        val asignado = ticket(EstadoTicket.EN_PROCESO, solicitante = 1L, asignado = 3L)
        val otro = ticket(EstadoTicket.EN_PROCESO, solicitante = 1L, asignado = 4L)
        val vm = crearViewModel(usuario(Rol.AUXILIAR, 3L), listOf(asignado, otro))
        observarTickets(vm)
        assertEquals(listOf(asignado), vm.tickets.value)
    }

    @Test
    fun filtro_por_estado_deja_solo_los_tickets_de_ese_estado() = runTest {
        val pendiente = ticket(EstadoTicket.PENDIENTE, solicitante = 1L)
        val cerrado = ticket(EstadoTicket.CERRADO, solicitante = 1L)
        val vm = crearViewModel(usuario(Rol.ENCARGADO_TI), listOf(pendiente, cerrado))
        observarTickets(vm)
        vm.seleccionarFiltro(EstadoTicket.CERRADO)
        assertEquals(listOf(cerrado), vm.tickets.value)
    }

    @Test
    fun quitar_el_filtro_muestra_todos_de_nuevo() = runTest {
        val pendiente = ticket(EstadoTicket.PENDIENTE, solicitante = 1L)
        val cerrado = ticket(EstadoTicket.CERRADO, solicitante = 1L)
        val vm = crearViewModel(usuario(Rol.ENCARGADO_TI), listOf(pendiente, cerrado))
        observarTickets(vm)
        vm.seleccionarFiltro(EstadoTicket.CERRADO)
        vm.seleccionarFiltro(null)
        assertEquals(listOf(pendiente, cerrado), vm.tickets.value)
    }

    @Test
    fun cerrar_sesion_llama_a_la_sesion() {
        val sesion = mockk<SesionActual>(relaxed = true)
        val vm = crearViewModel(usuario(Rol.FUNCIONARIO), sesion = sesion)
        vm.cerrarSesion()
        verify { sesion.cerrar() }
    }

    @Test
    fun clima_exitoso_se_muestra_como_texto() {
        val vm = crearViewModel(
            usuario(Rol.FUNCIONARIO),
            clima = Result.success(ClimaActual(18.7, 0))
        )
        assertEquals("Santiago: 18°C, despejado", vm.clima.value)
    }

    @Test
    fun clima_con_error_muestra_clima_no_disponible() {
        val vm = crearViewModel(usuario(Rol.FUNCIONARIO))
        assertEquals("Clima no disponible", vm.clima.value)
    }
}