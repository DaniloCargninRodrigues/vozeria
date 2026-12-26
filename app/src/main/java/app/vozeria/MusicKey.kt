package app.vozeria

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.roundToInt

/**
 * A tonalidade da música, como "Lá menor". Diz quais das 12 notas pertencem à
 * escala: cantar fora delas é o que soa desafinado. Não diz a melodia nota a nota.
 */
data class MusicKey(val tonic: Int, val minor: Boolean) {
    /** As 7 notas da escala (0 = Dó … 11 = Si). */
    val pitchClasses: Set<Int> = (if (minor) MINOR else MAJOR).map { (tonic + it) % 12 }.toSet()

    fun contains(midi: Float): Boolean = Math.floorMod(midi.roundToInt(), 12) in pitchClasses

    val label: String get() = NAMES[tonic] + if (minor) " menor" else " maior"

    companion object {
        private val MAJOR = listOf(0, 2, 4, 5, 7, 9, 11)
        private val MINOR = listOf(0, 2, 3, 5, 7, 8, 10)
        private val NAMES = listOf("Dó", "Dó♯", "Ré", "Mi♭", "Mi", "Fá", "Fá♯", "Sol", "Lá♭", "Lá", "Si♭", "Si")
        private val LETTERS = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)

        /** Lê o formato do GetSongBPM: "Em", "C#", "Bbm", "F♯m". */
        fun parse(text: String?): MusicKey? {
            val t = text?.trim()?.replace('♯', '#')?.replace('♭', 'b') ?: return null
            if (t.isEmpty()) return null
            var pc = LETTERS[t[0].uppercaseChar()] ?: return null
            var rest = t.substring(1)
            when {
                rest.startsWith("#") -> { pc += 1; rest = rest.substring(1) }
                rest.startsWith("b") -> { pc -= 1; rest = rest.substring(1) }
            }
            val minor = rest.startsWith("m") && !rest.startsWith("maj")
            return MusicKey(Math.floorMod(pc, 12), minor)
        }
    }
}

/**
 * Tonalidade pela API do GetSongBPM (grátis, precisa de uma chave e de um link
 * para o site deles no app). Só o nome da música e o artista são enviados.
 */
object KeyRepository {

    /** Sem chave configurada o recurso simplesmente fica desligado. */
    val enabled: Boolean get() = BuildConfig.GETSONG_KEY.isNotBlank()

    private val cache = HashMap<String, MusicKey?>()

    suspend fun find(title: String, artist: String): MusicKey? {
        if (!enabled) return null
        val id = "$artist|$title"
        synchronized(cache) { if (id in cache) return cache[id] }
        val result = withContext(Dispatchers.IO) { runCatching { lookup(title, artist) }.getOrNull() }
        // Só guarda quando a busca respondeu; sem internet, tenta de novo depois.
        if (result != null) synchronized(cache) { cache[id] = result.key }
        return result?.key
    }

    private class Found(val key: MusicKey?)

    private fun lookup(title: String, artist: String): Found {
        val clean = cleanTitle(title)
        // A busca deles falha com acentos ("Legião") e com "&": vai sem eles.
        val t = norm(clean)
        val a = norm(artist)
        var answered = false
        for ((type, lookup) in listOf("both" to "song:$t artist:$a", "song" to t)) {
            val list = search(type, lookup) ?: continue
            answered = true
            pick(list, t, a)?.let { return Found(it) }
        }
        // Respondeu e não tem a música: guarda que não tem. Sem resposta: tenta de novo depois.
        if (answered) return Found(null)
        throw IllegalStateException("sem resposta")
    }

    /** Lista de músicas, vazia se não achou nada, ou null se a busca falhou. */
    private fun search(type: String, lookup: String): List<JSONObject>? {
        val url = "https://api.getsong.co/search/?api_key=" + enc(BuildConfig.GETSONG_KEY) +
            "&type=$type&limit=10&lookup=" + enc(lookup)
        val json = runCatching { JSONObject(get(url)) }.getOrNull() ?: return null
        val list = json.opt("search") as? JSONArray ?: return emptyList() // {"search":{"error":"no result"}}
        return (0 until list.length()).map { list.getJSONObject(it) }
    }

    private fun pick(songs: List<JSONObject>, wantTitle: String, wantArtist: String): MusicKey? {
        fun artistOf(o: JSONObject) = norm(o.optJSONObject("artist")?.optString("name").orEmpty())
        fun close(x: String, y: String) = x.isNotEmpty() && y.isNotEmpty() && (x.contains(y) || y.contains(x))
        val best = songs.firstOrNull { norm(it.optString("title")) == wantTitle && artistOf(it) == wantArtist }
            ?: songs.firstOrNull { close(norm(it.optString("title")), wantTitle) && close(artistOf(it), wantArtist) }
        return best?.optString("key_of")?.let { MusicKey.parse(it) }
    }

    private fun cleanTitle(title: String): String =
        title
            .replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "")
            .replace(Regex("""\s+-\s+.*$"""), "")
            .trim()
            .ifBlank { title }

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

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
