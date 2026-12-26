package app.vozeria

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Uma nota guardada. [name] é a assinatura, como nos fliperamas (até 10 letras). */
data class PastScore(
    val title: String,
    val score: Int,
    val atMillis: Long,
    val name: String? = null,
    /** Cantada com letra sem tempo: a nota não se compara de igual para igual. */
    val estimated: Boolean = false,
)

/** As últimas notas, guardadas só no celular. */
object ScoreHistory {
    private const val PREFS = "vozeria"
    private const val KEY = "ultimas_notas"
    private const val KEY_NAME = "assinatura"
    /** O ranking guarda as 100 melhores; uma nota nova só sai se for a pior. */
    private const val MAX = 100

    private val _items = MutableStateFlow<List<PastScore>>(emptyList())
    val items: StateFlow<List<PastScore>> = _items.asStateFlow()

    /** A última assinatura usada, para já vir preenchida na próxima vez. */
    var lastName: String = ""
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        lastName = prefs.getString(KEY_NAME, null) ?: ""
        val raw = prefs.getString(KEY, null) ?: return
        _items.value = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                PastScore(o.getString("t"), o.getInt("s"), o.getLong("a"), o.optString("n").ifBlank { null }, o.optBoolean("e"))
            }
        }.getOrDefault(emptyList())
            // Notas 0 de testes antigos (terminar sem cantar) não contam.
            .filter { it.score > 0 }
    }

    /** Guarda a nota já assinada com a última assinatura e devolve o momento, que serve de identificação. */
    fun add(context: Context, title: String, score: Int, estimated: Boolean = false): Long {
        val at = System.currentTimeMillis()
        val all = listOf(PastScore(title, score, at, lastName.ifBlank { null }, estimated)) + _items.value
        // Passou de 100: some a pior nota (a mais antiga, no empate). A lista segue da mais nova para a mais antiga.
        val keep = all.sortedWith(compareByDescending<PastScore> { it.score }.thenByDescending { it.atMillis }).take(MAX).toSet()
        save(context, all.filter { it in keep })
        return at
    }

    /** Troca a assinatura de uma nota. */
    fun sign(context: Context, atMillis: Long, name: String) {
        lastName = name
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_NAME, name).apply()
        save(context, _items.value.map { if (it.atMillis == atMillis) it.copy(name = name.ifBlank { null }) else it })
    }

    /** Apaga todas as notas guardadas (a assinatura continua). */
    fun clear(context: Context) = save(context, emptyList())

    private fun save(context: Context, list: List<PastScore>) {
        _items.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("t", it.title).put("s", it.score).put("a", it.atMillis).put("n", it.name ?: "").put("e", it.estimated))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}
