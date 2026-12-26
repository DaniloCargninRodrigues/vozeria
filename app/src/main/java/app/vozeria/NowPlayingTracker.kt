package app.vozeria

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Acompanha as sessões de mídia ativas (Spotify, YouTube Music, Deezer...)
 * e publica em [state] a música que está tocando.
 *
 * Só funciona depois que o usuário liga o Vozeria em "Acesso a notificações";
 * antes disso o Android recusa com SecurityException e [state] fica nulo.
 */
object NowPlayingTracker {

    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private var manager: MediaSessionManager? = null
    private var component: ComponentName? = null
    private var chosen: MediaController? = null
    private lateinit var appContext: Context

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            watch(controllers.orEmpty())
        }

    /** Pode ser chamado várias vezes; só se registra uma vez. */
    fun start(context: Context) {
        appContext = context.applicationContext
        val m = manager ?: appContext.getSystemService(MediaSessionManager::class.java)
        val c = component ?: ComponentName(appContext, NowPlayingListener::class.java)
        try {
            if (manager == null) {
                m.addOnActiveSessionsChangedListener(sessionsListener, c, handler)
                manager = m
                component = c
            }
            watch(m.getActiveSessions(c))
        } catch (e: SecurityException) {
            // Acesso a notificações ainda não foi liberado.
            manager = null
            _state.value = null
        }
    }

    private fun watch(controllers: List<MediaController>) {
        callbacks.forEach { (controller, cb) -> controller.unregisterCallback(cb) }
        callbacks.clear()
        controllers.forEach { controller ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                override fun onSessionDestroyed() = publish()
            }
            controller.registerCallback(cb, handler)
            callbacks[controller] = cb
        }
        publish()
    }

    /** Prefere a sessão que está tocando; senão, a primeira que tem uma música. */
    private fun publish() {
        val controllers = callbacks.keys
        val picked = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) != null }
        chosen = picked
        val np = picked?.let(::toNowPlaying)
        _state.value = np
        if (np != null) LastPlayed.remember(appContext, np)
    }

    /** Botões do player que está na tela: tocar, pausar, anterior e próxima. */
    fun controls(): MediaController.TransportControls? = chosen?.transportControls

    private fun toNowPlaying(controller: MediaController): NowPlaying? {
        val meta = controller.metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return null
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val playback = controller.playbackState
        val pkg = controller.packageName
        return NowPlaying(
            title = title,
            artist = artist,
            playerPackage = pkg,
            playerName = appLabel(pkg),
            durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = playback?.position ?: 0L,
            updatedAtElapsedMs = playback?.lastPositionUpdateTime?.takeIf { it > 0 }
                ?: SystemClock.elapsedRealtime(),
            speed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            isPlaying = playback?.state == PlaybackState.STATE_PLAYING,
            art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
        )
    }

    private fun appLabel(pkg: String): String = try {
        val pm = appContext.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }
}
