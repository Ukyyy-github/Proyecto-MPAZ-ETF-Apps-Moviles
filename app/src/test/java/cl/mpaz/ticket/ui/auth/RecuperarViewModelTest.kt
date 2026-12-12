package cl.mpaz.ticket.ui.auth

import cl.mpaz.ticket.data.repository.UsuarioRepository
import cl.mpaz.ticket.util.CodigoRecuperacionInvalidoException
import cl.mpaz.ticket.util.UsuarioNoEncontradoException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecuperarViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    // Se simula el repositorio: la prueba solo verifica la lógica de pasos del ViewModel
    private val repo = mockk<UsuarioRepository>()

    @Test
    fun el_paso_inicial_es_solicitar() {
        assertEquals(PasoRecuperacion.SOLICITAR, RecuperarViewModel(repo).paso.value)
    }

    @Test
    fun solicitar_codigo_exitoso_avanza_a_restablecer_y_guarda_el_codigo() {
        coEvery { repo.solicitarCodigoRecuperacion("ana@mpaz.cl") } returns Result.success("123456")
        val vm = RecuperarViewModel(repo)
        vm.solicitarCodigo("ana@mpaz.cl")
        assertEquals(PasoRecuperacion.RESTABLECER, vm.paso.value)
        assertEquals("123456", vm.codigoEnviado.value)
        assertNull(vm.error.value)
        assertFalse(vm.cargando.value)
    }

    @Test
    fun solicitar_codigo_con_correo_desconocido_muestra_error_y_no_avanza() {
        coEvery { repo.solicitarCodigoRecuperacion(any()) } returns Result.failure(UsuarioNoEncontradoException())
        val vm = RecuperarViewModel(repo)
        vm.solicitarCodigo("nadie@mpaz.cl")
        assertEquals(PasoRecuperacion.SOLICITAR, vm.paso.value)
        assertEquals("No encontramos esa cuenta", vm.error.value)
    }

    @Test
    fun restablecer_exitoso_llega_al_paso_listo_usando_el_correo_solicitado() {
        coEvery { repo.solicitarCodigoRecuperacion(any()) } returns Result.success("123456")
        coEvery { repo.restablecerPassword("ana@mpaz.cl", "123456", "Nueva1234") } returns Result.success(Unit)
        val vm = RecuperarViewModel(repo)
        vm.solicitarCodigo("ana@mpaz.cl")
        vm.restablecer("123456", "Nueva1234")
        assertEquals(PasoRecuperacion.LISTO, vm.paso.value)
        coVerify { repo.restablecerPassword("ana@mpaz.cl", "123456", "Nueva1234") }
    }

    @Test
    fun restablecer_con_codigo_malo_muestra_el_error_y_se_queda_en_el_paso() {
        coEvery { repo.solicitarCodigoRecuperacion(any()) } returns Result.success("123456")
        coEvery { repo.restablecerPassword(any(), any(), any()) } returns
            Result.failure(CodigoRecuperacionInvalidoException("El código no es correcto"))
        val vm = RecuperarViewModel(repo)
        vm.solicitarCodigo("ana@mpaz.cl")
        vm.restablecer("000000", "Nueva1234")
        assertEquals(PasoRecuperacion.RESTABLECER, vm.paso.value)
        assertEquals("El código no es correcto", vm.error.value)
    }

    @Test
    fun pedir_otro_codigo_vuelve_al_inicio_y_limpia_todo() {
        coEvery { repo.solicitarCodigoRecuperacion(any()) } returns Result.success("123456")
        val vm = RecuperarViewModel(repo)
        vm.solicitarCodigo("ana@mpaz.cl")
        vm.pedirOtroCodigo()
        assertEquals(PasoRecuperacion.SOLICITAR, vm.paso.value)
        assertNull(vm.codigoEnviado.value)
        assertNull(vm.error.value)
    }
}
