package cl.mpaz.ticket.data

import cl.mpaz.ticket.data.local.UsuarioDao
import cl.mpaz.ticket.data.repository.LocalUsuarioRepository
import cl.mpaz.ticket.model.Rol
import cl.mpaz.ticket.model.Usuario
import cl.mpaz.ticket.util.CodigoRecuperacionInvalidoException
import cl.mpaz.ticket.util.CredencialesInvalidasException
import cl.mpaz.ticket.util.PasswordActualIncorrectaException
import cl.mpaz.ticket.util.Seguridad
import cl.mpaz.ticket.util.UsuarioExistenteException
import cl.mpaz.ticket.util.UsuarioNoEncontradoException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalUsuarioRepositoryTest {

    private var ahora = 1_000_000L

    private val existente = Usuario(
        id = 7, nombre = "Ana", correo = "ana@mpaz.cl",
        passwordHash = Seguridad.hash("Clave1234"), rol = Rol.FUNCIONARIO
    )

    // El DAO se simula con MockK: no queremos una base de datos real en una prueba unitaria
    private fun crearRepo(dao: UsuarioDao = mockk(relaxed = true)) =
        LocalUsuarioRepository(dao, reloj = { ahora }, generarCodigo = { "123456" })

    // ---------- Registro ----------
    @Test
    fun registrar_con_correo_repetido_falla_con_UsuarioExistente() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        val resultado = crearRepo(dao).registrar("Ana", "ANA@mpaz.cl ", "Clave1234", Rol.FUNCIONARIO)
        assertTrue(resultado.exceptionOrNull() is UsuarioExistenteException)
    }

    @Test
    fun registrar_guarda_el_hash_y_el_correo_normalizado() = runTest {
        val dao = mockk<UsuarioDao>()
        val guardado = slot<Usuario>()
        coEvery { dao.buscarPorCorreo(any()) } returns null
        coEvery { dao.insertar(capture(guardado)) } returns 9L
        val resultado = crearRepo(dao).registrar(" Luis ", "LUIS@Mpaz.cl", "Clave1234", Rol.AUXILIAR)
        assertEquals(9L, resultado.getOrThrow().id)
        assertEquals("luis@mpaz.cl", guardado.captured.correo)
        assertEquals("Luis", guardado.captured.nombre)
        assertEquals(Seguridad.hash("Clave1234"), guardado.captured.passwordHash)
    }

    // ---------- Inicio de sesión ----------
    @Test
    fun iniciar_sesion_correcto_devuelve_el_usuario() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        assertEquals(existente, crearRepo(dao).iniciarSesion("Ana@mpaz.cl", "Clave1234").getOrThrow())
    }

    @Test
    fun iniciar_sesion_con_clave_incorrecta_falla() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        val resultado = crearRepo(dao).iniciarSesion("ana@mpaz.cl", "otra")
        assertTrue(resultado.exceptionOrNull() is CredencialesInvalidasException)
    }

    @Test
    fun iniciar_sesion_con_correo_inexistente_falla_igual() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo(any()) } returns null
        val resultado = crearRepo(dao).iniciarSesion("nadie@mpaz.cl", "Clave1234")
        assertTrue(resultado.exceptionOrNull() is CredencialesInvalidasException)
    }

    // ---------- Cambio de contraseña ----------
    @Test
    fun cambiar_password_con_la_actual_incorrecta_falla() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorId(7) } returns existente
        val resultado = crearRepo(dao).cambiarPassword(7, "mala", "Nueva1234")
        assertTrue(resultado.exceptionOrNull() is PasswordActualIncorrectaException)
        coVerify(exactly = 0) { dao.actualizar(any()) }
    }

    @Test
    fun cambiar_password_correcto_guarda_el_nuevo_hash() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        coEvery { dao.buscarPorId(7) } returns existente
        crearRepo(dao).cambiarPassword(7, "Clave1234", "Nueva1234").getOrThrow()
        coVerify { dao.actualizar(existente.copy(passwordHash = Seguridad.hash("Nueva1234"))) }
    }

    // ---------- Recuperación de contraseña ----------
    @Test
    fun solicitar_codigo_para_correo_inexistente_falla() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo(any()) } returns null
        val resultado = crearRepo(dao).solicitarCodigoRecuperacion("nadie@mpaz.cl")
        assertTrue(resultado.exceptionOrNull() is UsuarioNoEncontradoException)
    }

    @Test
    fun solicitar_codigo_devuelve_el_codigo_generado() = runTest {
        val dao = mockk<UsuarioDao>()
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        assertEquals("123456", crearRepo(dao).solicitarCodigoRecuperacion("ana@mpaz.cl").getOrThrow())
    }

    @Test
    fun restablecer_sin_pedir_codigo_antes_falla() = runTest {
        val resultado = crearRepo().restablecerPassword("ana@mpaz.cl", "123456", "Nueva1234")
        assertTrue(resultado.exceptionOrNull() is CodigoRecuperacionInvalidoException)
    }

    @Test
    fun restablecer_con_codigo_incorrecto_falla_y_no_cambia_la_clave() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        val repo = crearRepo(dao)
        repo.solicitarCodigoRecuperacion("ana@mpaz.cl")
        val resultado = repo.restablecerPassword("ana@mpaz.cl", "000000", "Nueva1234")
        assertEquals("El código no es correcto", resultado.exceptionOrNull()?.message)
        coVerify(exactly = 0) { dao.actualizar(any()) }
    }

    @Test
    fun restablecer_con_codigo_vencido_falla() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        val repo = crearRepo(dao)
        repo.solicitarCodigoRecuperacion("ana@mpaz.cl")
        ahora += 11 * 60 * 1000L // pasan 11 minutos: el código dura 10
        val resultado = repo.restablecerPassword("ana@mpaz.cl", "123456", "Nueva1234")
        assertEquals("El código expiró, solicita uno nuevo", resultado.exceptionOrNull()?.message)
    }

    @Test
    fun restablecer_correcto_cambia_la_clave_y_el_codigo_no_se_reutiliza() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        coEvery { dao.buscarPorCorreo("ana@mpaz.cl") } returns existente
        val repo = crearRepo(dao)
        repo.solicitarCodigoRecuperacion("ana@mpaz.cl")

        repo.restablecerPassword("ANA@mpaz.cl", " 123456 ", "Nueva1234").getOrThrow()
        coVerify { dao.actualizar(existente.copy(passwordHash = Seguridad.hash("Nueva1234"))) }

        // Segundo intento con el mismo código: ya fue consumido
        val repetido = repo.restablecerPassword("ana@mpaz.cl", "123456", "Otra12345")
        assertTrue(repetido.exceptionOrNull() is CodigoRecuperacionInvalidoException)
    }
}
