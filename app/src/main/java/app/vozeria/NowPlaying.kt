package app.vozeria

import android.graphics.Bitmap

/**
 * O que um player está tocando agora, como ele publicou para o Android.
 *
 * O tempo não vem atualizado a cada instante: o player informa a posição
 * em [positionMs] no momento [updatedAtElapsedMs] (relógio do sistema desde
 * o boot) e a velocidade. [positionAt] calcula a posição atual a partir disso.
 */
data class NowPlaying(
    val title: String,
    val artist: String,
    val playerPackage: String,
    val playerName: String,
    val durationMs: Long,
    val positionMs: Long,
    val updatedAtElapsedMs: Long,
    val speed: Float,
    val isPlaying: Boolean,
    /** Capa do álbum, quando o player publica. */
    val art: Bitmap? = null,
) {
    fun positionAt(nowElapsedMs: Long): Long {
        val pos = if (isPlaying) {
            positionMs + ((nowElapsedMs - updatedAtElapsedMs) * speed).toLong()
        } else {
            positionMs
        }
        val max = if (durationMs > 0) durationMs else Long.MAX_VALUE
        return pos.coerceIn(0L, max)
    }
}
