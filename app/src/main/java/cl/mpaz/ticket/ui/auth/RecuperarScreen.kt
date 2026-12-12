package cl.mpaz.ticket.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cl.mpaz.ticket.ui.components.CampoFormulario
import cl.mpaz.ticket.ui.components.MensajeError
import cl.mpaz.ticket.util.Validadores

@Composable
fun RecuperarScreen(viewModel: RecuperarViewModel, onVolver: () -> Unit) {
    val paso by viewModel.paso.collectAsState()
    val cargando by viewModel.cargando.collectAsState()
    val error by viewModel.error.collectAsState()
    val codigoEnviado by viewModel.codigoEnviado.collectAsState()

    var correo by rememberSaveable { mutableStateOf("") }
    var codigo by rememberSaveable { mutableStateOf("") }
    var nueva by rememberSaveable { mutableStateOf("") }
    var confirmacion by rememberSaveable { mutableStateOf("") }
    var intento by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.limpiarError() }
    // Al cambiar de paso, los mensajes de validación del paso anterior no deben seguir visibles.
    LaunchedEffect(paso) { intento = false }

    val errorCorreo = if (intento) Validadores.correo(correo) else null
    val errorCodigo = if (intento) Validadores.codigoRecuperacion(codigo) else null
    val errorNueva = if (intento) Validadores.passwordRegistro(nueva) else null
    val errorConfirmacion = if (intento) Validadores.confirmacion(nueva, confirmacion) else null

    fun pedirCodigo() {
        intento = true
        if (Validadores.correo(correo) == null) viewModel.solicitarCodigo(correo)
    }

    fun cambiarPassword() {
        intento = true
        val sinErrores = listOf(
            Validadores.codigoRecuperacion(codigo),
            Validadores.passwordRegistro(nueva),
            Validadores.confirmacion(nueva, confirmacion)
        ).all { it == null }
        if (sinErrores) viewModel.restablecer(codigo, nueva)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Recuperar contraseña",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            // Transición animada entre los tres pasos
            AnimatedContent(
                targetState = paso,
                transitionSpec = {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
                },
                label = "pasoRecuperacion"
            ) { pasoActual ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (pasoActual) {
                        PasoRecuperacion.SOLICITAR -> {
                            Text(
                                "Ingresa el correo de tu cuenta y te enviaremos un código de 6 dígitos.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CampoFormulario(
                                correo, { correo = it }, "Correo",
                                error = errorCorreo, teclado = KeyboardType.Email,
                                imeAction = ImeAction.Done
                            )
                            BotonConCarga("Enviar código", cargando, ::pedirCodigo)
                        }

                        PasoRecuperacion.RESTABLECER -> {
                            // La app no tiene servidor de correo: el código se muestra aquí como "correo simulado".
                            AnimatedVisibility(visible = codigoEnviado != null) {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(
                                            "Correo simulado",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            "Tu código de recuperación es ${codigoEnviado ?: ""}. Vence en 10 minutos.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            CampoFormulario(
                                codigo, { codigo = it.filter(Char::isDigit).take(6) }, "Código de 6 dígitos",
                                error = errorCodigo, teclado = KeyboardType.Number
                            )
                            CampoFormulario(
                                nueva, { nueva = it }, "Nueva contraseña",
                                error = errorNueva,
                                ayuda = "Mínimo 8 caracteres, con letras y números",
                                esPassword = true
                            )
                            CampoFormulario(
                                confirmacion, { confirmacion = it }, "Repetir contraseña",
                                error = errorConfirmacion, esPassword = true, imeAction = ImeAction.Done
                            )
                            BotonConCarga("Cambiar contraseña", cargando, ::cambiarPassword)
                            TextButton(onClick = viewModel::pedirOtroCodigo) { Text("Pedir otro código") }
                        }

                        PasoRecuperacion.LISTO -> {
                            Text(
                                "¡Listo! Tu contraseña fue actualizada. Ya puedes iniciar sesión.",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Button(onClick = onVolver, modifier = Modifier.fillMaxWidth()) {
                                Text("Ir a iniciar sesión")
                            }
                        }
                    }
                }
            }

            MensajeError(error)

            if (paso != PasoRecuperacion.LISTO) {
                TextButton(onClick = onVolver) { Text("Volver al inicio de sesión") }
            }
        }
    }
}

@Composable
private fun BotonConCarga(texto: String, cargando: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !cargando, modifier = Modifier.fillMaxWidth()) {
        if (cargando) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(texto)
        }
    }
}
