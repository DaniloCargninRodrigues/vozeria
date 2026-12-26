package app.vozeria

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Batidas por minuto da música, pela API pública da Deezer (não precisa de conta).
 * Só o nome da música e o artista são enviados.
 */
object TempoRepository {

    private val cache = HashMap<String, Float?>()

    suspend fun bpm(title: String, artist: String, durationMs: Long): Float? {
        val key = "$artist|$title"
        synchronized(cache) { if (key in cache) return cache[key] }
        val result = withContext(Dispatchers.IO) {
            runCatching { lookup(title, artist, durationMs / 1000) }.getOrNull()
        }
        synchronized(cache) { cache[key] = result }
        return result
    }

    private fun lookup(title: String, artist: String, seconds: Long): Float? {
        val queries = listOf(
            "artist:\"$artist\" track:\"$title\"",
            "$artist $title",
        )
        for (q in queries) {
            val search = JSONObject(get("https://api.deezer.com/search?limit=5&q=" + URLEncoder.encode(q, "UTF-8")))
            val data = search.optJSONArray("data") ?: continue
            // Prefere a faixa com a duração mais parecida com a do player.
            val ids = (0 until data.length()).map { data.getJSONObject(it) }
                .sortedBy { if (seconds > 0) abs(it.optLong("duration") - seconds) else 0L }
                .map { it.optLong("id") }
            for (id in ids.take(3)) {
                val bpm = JSONObject(get("https://api.deezer.com/track/$id")).optDouble("bpm", 0.0).toFloat()
                if (bpm in 40f..220f) return bpm
            }
        }
        return null
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Onde caem as batidas. A Deezer só dá o BPM, não onde a primeira batida cai;
 * como as frases da letra costumam começar numa batida, acertamos o passo
 * pela média do início das linhas.
 */
class BeatGrid(bpm: Float, lines: List<LyricLine>) {
    val periodMs: Float = 60_000f / bpm
    private val phaseMs: Float

    init {
        val starts = lines.filter { it.text.isNotBlank() }.map { it.timeMs }
        phaseMs = if (starts.isEmpty()) 0f else {
            // Média circular: cada início vira um ângulo dentro de uma batida.
            var x = 0.0
            var y = 0.0
            for (t in starts) {
                val a = 2 * PI * ((t % periodMs) / periodMs)
                x += cos(a)
                y += sin(a)
            }
            val angle = atan2(y, x).let { if (it < 0) it + 2 * PI else it }
            (angle / (2 * PI) * periodMs).toFloat()
        }
    }

    /** Número da batida atual (para variar o desenho) e quanto dela já passou, de 0 a 1. */
    fun at(positionMs: Long): Pair<Long, Float> {
        val t = positionMs - phaseMs
        val beat = kotlin.math.floor(t / periodMs).toLong()
        val within = (t - beat * periodMs) / periodMs
        return beat to within.coerceIn(0f, 1f)
    }
}
