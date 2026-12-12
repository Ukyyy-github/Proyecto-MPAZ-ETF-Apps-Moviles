package cl.mpaz.ticket.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.mpaz.ticket.data.repository.UsuarioRepository
import cl.mpaz.ticket.util.mensajeParaUsuario
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PasoRecuperacion { SOLICITAR, RESTABLECER, LISTO }

/** Recuperación de contraseña en dos pasos: pedir el código y usarlo para fijar la nueva contraseña. */
class RecuperarViewModel(private val repository: UsuarioRepository) : ViewModel() {

    private val _paso = MutableStateFlow(PasoRecuperacion.SOLICITAR)
    val paso: StateFlow<PasoRecuperacion> = _paso.asStateFlow()

    private val _cargando = MutableStateFlow(false)
    val cargando: StateFlow<Boolean> = _cargando.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _codigoEnviado = MutableStateFlow<String?>(null)
    /** Código generado (simula el correo que recibiría la persona). */
    val codigoEnviado: StateFlow<String?> = _codigoEnviado.asStateFlow()

    private var correoSolicitado = ""

    fun solicitarCodigo(correo: String) {
        viewModelScope.launch {
            _cargando.value = true
            _error.value = null
            repository.solicitarCodigoRecuperacion(correo)
                .onSuccess { codigo ->
                    correoSolicitado = correo
                    _codigoEnviado.value = codigo
                    _paso.value = PasoRecuperacion.RESTABLECER
                }
                .onFailure { _error.value = it.mensajeParaUsuario("No se pudo generar el código") }
            _cargando.value = false
        }
    }

    fun restablecer(codigo: String, nuevaPassword: String) {
        viewModelScope.launch {
            _cargando.value = true
            _error.value = null
            repository.restablecerPassword(correoSolicitado, codigo, nuevaPassword)
                .onSuccess { _paso.value = PasoRecuperacion.LISTO }
                .onFailure { _error.value = it.mensajeParaUsuario("No se pudo cambiar la contraseña") }
            _cargando.value = false
        }
    }

    /** Vuelve al primer paso (por ejemplo, para corregir el correo o pedir otro código). */
    fun pedirOtroCodigo() {
        _error.value = null
        _codigoEnviado.value = null
        _paso.value = PasoRecuperacion.SOLICITAR
    }

    fun limpiarError() {
        _error.value = null
    }
}
