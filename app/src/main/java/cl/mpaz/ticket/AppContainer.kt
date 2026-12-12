package cl.mpaz.ticket

import android.app.Application
import android.content.Context
import cl.mpaz.ticket.data.AdjuntoStorage
import cl.mpaz.ticket.data.local.AppDatabase
import cl.mpaz.ticket.data.remote.RetrofitClient
import cl.mpaz.ticket.data.repository.LocalTicketRepository
import cl.mpaz.ticket.data.repository.LocalUsuarioRepository
import cl.mpaz.ticket.data.repository.RemoteTicketRepository
import cl.mpaz.ticket.data.repository.TicketRepository
import cl.mpaz.ticket.data.repository.UsuarioRepository
import cl.mpaz.ticket.session.SesionActual

/** Inyección de dependencias manual: un único lugar donde se eligen las implementaciones. */
class AppContainer(context: Context) {
    private val db = AppDatabase.obtener(context)

    val sesion = SesionActual(context)
    val adjuntos = AdjuntoStorage(context)
    val usuarioRepository: UsuarioRepository = LocalUsuarioRepository(db.usuarioDao())

    // Room + réplica en el microservicio
    val ticketRepository: TicketRepository = RemoteTicketRepository(
        local = LocalTicketRepository(db.ticketDao(), db.comentarioDao(), db.adjuntoDao()),
        api = RetrofitClient.ticketApi
    )
}

class MpazApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}