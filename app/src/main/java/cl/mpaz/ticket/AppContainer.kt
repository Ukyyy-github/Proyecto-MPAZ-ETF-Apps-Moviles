package cl.mpaz.ticket

import android.net.ConnectivityManager
import android.net.Network
import cl.mpaz.ticket.data.Sincronizador
import cl.mpaz.ticket.data.TicketSincronizado
import cl.mpaz.ticket.data.UsuarioSincronizado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.app.Application
import android.content.Context
import cl.mpaz.ticket.data.AdjuntoStorage
import cl.mpaz.ticket.data.local.AppDatabase
import cl.mpaz.ticket.data.remote.RetrofitClient
import cl.mpaz.ticket.data.repository.LocalTicketRepository
import cl.mpaz.ticket.data.repository.LocalUsuarioRepository
import cl.mpaz.ticket.data.repository.TicketRepository
import cl.mpaz.ticket.data.repository.UsuarioRepository
import cl.mpaz.ticket.session.SesionActual

/** Inyección de dependencias manual: un único lugar donde se eligen las implementaciones. */
class AppContainer(context: Context) {
    private val db = AppDatabase.obtener(context)

    val sesion = SesionActual(context)
    val adjuntos = AdjuntoStorage(context)
    val sincronizador = Sincronizador(context, db.syncDao(), RetrofitClient.syncApi, sesion)
    val usuarioRepository: UsuarioRepository =
        UsuarioSincronizado(LocalUsuarioRepository(db.usuarioDao()), sincronizador)
    val ticketRepository: TicketRepository = TicketSincronizado(
        LocalTicketRepository(db.ticketDao(), db.comentarioDao(), db.adjuntoDao()), sincronizador
    )
}

class MpazApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Cada 15 s mientras la app está abierta, y apenas vuelve la red
        scope.launch {
            while (true) {
                container.sincronizador.sincronizar()
                delay(15_000)
            }
        }
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch { container.sincronizador.sincronizar() }
                }
            }
        )
    }
}