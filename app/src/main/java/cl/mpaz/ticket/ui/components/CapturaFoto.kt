package cl.mpaz.ticket.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import cl.mpaz.ticket.data.FotoPendiente

/**
 * Recurso nativo: cámara. Devuelve una función que, al llamarla:
 *  1. revisa el permiso CAMERA (y lo pide si falta),
 *  2. abre la cámara escribiendo en un archivo de la app (vía FileProvider),
 *  3. avisa con [alCapturar] (foto lista), [alCancelar] (se cerró sin foto) o [alDenegar] (sin permiso).
 */
@Composable
fun rememberCapturadorFoto(
    nuevaFoto: () -> FotoPendiente,
    alCapturar: (String) -> Unit,
    alCancelar: (String) -> Unit,
    alDenegar: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    // La ruta se guarda con rememberSaveable por si la Activity se recrea mientras está la cámara abierta.
    var rutaPendiente by rememberSaveable { mutableStateOf<String?>(null) }

    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { exito ->
        val ruta = rutaPendiente
        rutaPendiente = null
        if (ruta != null) {
            if (exito) alCapturar(ruta) else alCancelar(ruta)
        }
    }

    fun abrirCamara() {
        val foto = nuevaFoto()
        rutaPendiente = foto.ruta
        camara.launch(foto.uri)
    }

    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) abrirCamara() else alDenegar()
    }

    return {
        val yaConcedido = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (yaConcedido) abrirCamara() else permiso.launch(Manifest.permission.CAMERA)
    }
}
