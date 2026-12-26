package app.vozeria

import android.service.notification.NotificationListenerService

/**
 * Serviço que o Android exige para entregar as sessões de mídia de outros apps.
 * Não lê o conteúdo das notificações: só existe para liberar o acesso e,
 * quando o sistema o conecta, ligar o [NowPlayingTracker].
 */
class NowPlayingListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NowPlayingTracker.start(this)
    }
}
