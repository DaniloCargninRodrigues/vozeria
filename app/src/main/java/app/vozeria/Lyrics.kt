package app.vozeria

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** Uma linha da letra e o momento em que ela começa na música. */
data class LyricLine(val timeMs: Long, val text: String)

sealed interface LyricsResult {
    /** Letra com tempo por linha: dá para rolar junto com a música. */
    data class Synced(val lines: List<LyricLine>) : LyricsResult
    /** Só o texto, sem tempo. */
    data class Plain(val text: String) : LyricsResult
    data object NotFound : LyricsResult
    data object Offline : LyricsResult
}

/**
 * Para letras sem tempo: espalha as frases pela música, as maiores ganhando mais
 * tempo, pulando a introdução e o fim (quase sempre só instrumental).
 * Não é exato, mas acompanha; o arrastar com o dedo corrige o resto.
 */
fun estimateLines(text: String, durationMs: Long): List<LyricLine> {
    val raw = text.lines().map { it.trim() }
    // Junta linhas em branco seguidas numa só pausa e tira as das pontas.
    val rows = raw.filterIndexed { i, s -> s.isNotEmpty() || (i > 0 && raw[i - 1].isNotEmpty()) }
        .dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
    if (rows.isEmpty()) return emptyList()
    val total = if (durationMs > 0) durationMs else rows.size * 4000L
    val start = (total * 0.08).toLong().coerceIn(8_000L, 25_000L).coerceAtMost(total / 3)
    val end = total - (total * 0.06).toLong().coerceIn(5_000L, 15_000L)
    val weights = rows.map { if (it.isEmpty()) 6f else maxOf(10, it.length).toFloat() }
    val span = (end - start).coerceAtLeast(rows.size * 1000L)
    val sum = weights.sum()
    var t = start.toFloat()
    return rows.mapIndexed { i, s ->
        val line = LyricLine(t.toLong(), s)
        t += span * weights[i] / sum
        line
    }
}

/**
 * Busca letras no LRCLIB (lrclib.net), um banco aberto de letras sincronizadas.
 * Só o nome da música, o artista e a duração são enviados.
 */
object LyricsRepository {

    private const val BASE = "https://lrclib.net/api"
    private const val USER_AGENT = "Vozeria/0.1 (Android)"

    private val cache = HashMap<String, LyricsResult>()

    suspend fun find(title: String, artist: String, durationMs: Long): LyricsResult {
        val key = "$artist|$title|${durationMs / 1000}"
        synchronized(cache) { cache[key] }?.let { return it }

        val result = withContext(Dispatchers.IO) {
            try {
                lookup(title, artist, durationMs)
            } catch (e: Exception) {
                LyricsResult.Offline
            }
        }
        // Falta de internet não fica guardada: na próxima vez tenta de novo.
        if (result !is LyricsResult.Offline) synchronized(cache) { cache[key] = result }
        return result
    }

    private fun lookup(title: String, artist: String, durationMs: Long): LyricsResult {
        val cleanTitle = cleanTitle(title)
        val seconds = durationMs / 1000

        // 1) Busca exata (nome + artista + duração).
        if (seconds > 0) {
            runCatching { getJson("$BASE/get?track_name=${enc(cleanTitle)}&artist_name=${enc(artist)}&duration=$seconds") }
                .getOrNull()
                ?.let { toResult(it) }
                ?.let { return it }
        }

        // 2) Busca aberta: escolhe o resultado com a duração mais próxima, preferindo os sincronizados.
        val query = if (artist.isBlank()) "q=${enc(cleanTitle)}" else
            "track_name=${enc(cleanTitle)}&artist_name=${enc(artist)}"
        val list = getArray("$BASE/search?$query") ?: return LyricsResult.NotFound
        val candidates = (0 until list.length()).map { list.getJSONObject(it) }
        val best = candidates
            .sortedWith(
                compareBy<JSONObject> { it.optString("syncedLyrics").isBlank() }
                    .thenBy { if (seconds > 0) abs(it.optDouble("duration", 0.0) - seconds) else 0.0 },
            )
            .firstOrNull { seconds <= 0 || abs(it.optDouble("duration", 0.0) - seconds) <= 5 }
            ?: return LyricsResult.NotFound
        return toResult(best) ?: LyricsResult.NotFound
    }

    private fun toResult(obj: JSONObject): LyricsResult? {
        if (obj.optBoolean("instrumental")) return null
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        if (synced != null) {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) return LyricsResult.Synced(lines)
        }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return plain?.let { LyricsResult.Plain(it) }
    }

    /** Lê o formato LRC: "[01:23.45] texto". Uma linha pode ter vários tempos. */
    fun parseLrc(lrc: String): List<LyricLine> {
        val stamp = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val out = ArrayList<LyricLine>()
        for (raw in lrc.lineSequence()) {
            val stamps = stamp.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val text = raw.substring(stamps.last().range.last + 1).trim()
            for (m in stamps) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                out += LyricLine(min * 60_000 + sec * 1000 + ms, text)
            }
        }
        return out.sortedBy { it.timeMs }
    }

    /** Tira sufixos que os players colocam e que atrapalham a busca, como "- Remastered 2011". */
    private fun cleanTitle(title: String): String =
        title
            .replace(Regex("""\s*[(\[][^)\]]*(remaster|ao vivo|live|version|versão|edit|mix)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+.*(remaster|ao vivo|live|version|versão|edit|mix).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { title }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun getJson(url: String): JSONObject? = get(url)?.let { JSONObject(it) }
    private fun getArray(url: String): JSONArray? = get(url)?.let { JSONArray(it) }

    /** Devolve o corpo da resposta, ou null se a letra não existe (404). */
    private fun get(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = conn.responseCode
            if (code == 404) return null
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
