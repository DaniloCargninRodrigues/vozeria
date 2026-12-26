package app.vozeria

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** A última música que um player tocou, guardada no celular. */
data class LastSong(
    val title: String,
    val artist: String,
    val playerPackage: String,
    val playerName: String,
    val art: Bitmap?,
)

/**
 * Lembra a última música e o player, para a tela inicial mostrar mesmo com o
 * player fechado e retomar com um toque.
 */
object LastPlayed {
    private const val PREFS = "vozeria"
    private const val ART_FILE = "ultima_capa.png"

    private val _state = MutableStateFlow<LastSong?>(null)
    val state: StateFlow<LastSong?> = _state.asStateFlow()

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val title = p.getString("ultima_musica", null) ?: return
        val pkg = p.getString("ultimo_player", null) ?: return
        val art = File(context.filesDir, ART_FILE).takeIf { it.exists() }
            ?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
        _state.value = LastSong(
            title = title,
            artist = p.getString("ultimo_artista", "").orEmpty(),
            playerPackage = pkg,
            playerName = p.getString("ultimo_player_nome", pkg).orEmpty(),
            art = art,
        )
    }

    /** Chamado a cada música que um player publica; só grava quando muda. */
    fun remember(context: Context, np: NowPlaying) {
        val old = _state.value
        if (old != null && old.title == np.title && old.artist == np.artist && old.playerPackage == np.playerPackage) {
            // Mesma música: só completa a capa, que às vezes chega depois.
            if (old.art == null && np.art != null) saveArt(context, np.art)?.let { _state.value = old.copy(art = it) }
            return
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("ultima_musica", np.title)
            .putString("ultimo_artista", np.artist)
            .putString("ultimo_player", np.playerPackage)
            .putString("ultimo_player_nome", np.playerName)
            .apply()
        val art = np.art?.let { saveArt(context, it) }
        if (art == null) File(context.filesDir, ART_FILE).delete()
        _state.value = LastSong(np.title, np.artist, np.playerPackage, np.playerName, art)
    }

    /** Guarda uma cópia pequena da capa (256 px) e devolve essa cópia. */
    private fun saveArt(context: Context, art: Bitmap): Bitmap? = runCatching {
        val side = 256
        val scaled = if (art.width > side || art.height > side) {
            val k = side.toFloat() / maxOf(art.width, art.height)
            Bitmap.createScaledBitmap(art, (art.width * k).toInt().coerceAtLeast(1), (art.height * k).toInt().coerceAtLeast(1), true)
        } else art
        File(context.filesDir, ART_FILE).outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        scaled
    }.getOrNull()

    /**
     * Pede ao player para voltar a tocar, mesmo fechado: manda o botão "play"
     * como o de um fone. Se o player não atender, abre o app dele.
     */
    fun resume(context: Context, song: LastSong) {
        val now = SystemClock.uptimeMillis()
        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { action ->
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
                .setPackage(song.playerPackage)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(now, now, action, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
            context.sendBroadcast(intent)
        }
    }

    /** Abre o app do player, quando o "play" sozinho não basta. */
    fun openPlayer(context: Context, song: LastSong): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(song.playerPackage) ?: return false
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
