package app.vozeria

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * O LRCLIB só diz quando cada linha começa. Para preencher a letra e saber
 * quando a pessoa deveria estar cantando, estimamos quanto tempo a linha dura:
 * pelo tamanho do texto, sem passar do início da próxima linha.
 */
object LyricTiming {
    fun sungEndMs(lines: List<LyricLine>, i: Int): Long {
        val line = lines[i]
        val next = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 6000)
        val estimate = line.timeMs + max(1200L, line.text.length * 80L + 400L)
        return min(next, estimate)
    }

    /** Quanto da linha já foi cantado, de 0 a 1. */
    fun progress(lines: List<LyricLine>, i: Int, positionMs: Long): Float {
        if (i !in lines.indices) return 0f
        val start = lines[i].timeMs
        val end = sungEndMs(lines, i)
        if (end <= start) return 1f
        return ((positionMs - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    }

    fun currentIndex(lines: List<LyricLine>, positionMs: Long): Int =
        lines.indexOfLast { it.timeMs <= positionMs }
}

/**
 * Dá a nota enquanto a pessoa canta.
 *
 * - **ritmo**: cantar enquanto a linha da letra está sendo cantada;
 * - **firmeza**: segurar o tom sem ficar oscilando.
 *
 * - **afinação** (quando sabemos a tonalidade da música): cantar nas notas da escala.
 *
 * Nota = 75% ritmo + 25% firmeza; com a tonalidade, 55% ritmo + 15% firmeza + 30% afinação.
 */
class SingScorer(private val difficulty: Difficulty = Difficulty.Normal) {
    // Fácil perdoa mais as pausas e as oscilações; Exigente quer a frase quase inteira e o tom firme.
    private val rhythmTarget = when (difficulty) {
        Difficulty.Easy -> 0.55f
        Difficulty.Normal -> 0.7f
        Difficulty.Hard -> 0.85f
    }
    private val steadyTolerance = when (difficulty) {
        Difficulty.Easy -> 1.5f
        Difficulty.Normal -> 1f
        Difficulty.Hard -> 0.6f
    }

    // Cantando ao acaso, 7 de cada 12 notas caem na escala (58%). A nota cheia pede bem mais que isso.
    private val tuningTarget = when (difficulty) {
        Difficulty.Easy -> 0.8f
        Difficulty.Normal -> 0.88f
        Difficulty.Hard -> 0.94f
    }

    /**
     * Letra sem tempo, com os tempos estimados: o ritmo vira "presença" (o quanto você
     * cantou ao longo da música) e não há "onde melhorar", porque os tempos são chutados.
     */
    var estimated = false

    private val presenceTarget = when (difficulty) {
        Difficulty.Easy -> 0.3f
        Difficulty.Normal -> 0.4f
        Difficulty.Hard -> 0.5f
    }

    /** A tonalidade chega da internet depois que você começa; dali em diante a afinação conta. */
    var key: MusicKey? = null

    private var pitched = 0
    private var inKey = 0
    private val linesPitched = HashMap<Int, Int>()
    private val linesInKey = HashMap<Int, Int>()

    private var expected = 0
    private var hits = 0
    private var voiced = 0
    private var steady = 0
    private var lastMidi: Float? = null
    private val linesExpected = HashMap<Int, Int>()
    private val linesHit = HashMap<Int, Int>()
    private val linesFirstHitMs = HashMap<Int, Long>()

    fun feed(frame: VoiceFrame, lines: List<LyricLine>, positionMs: Long, isPlaying: Boolean) {
        if (!isPlaying || lines.isEmpty()) return
        val i = LyricTiming.currentIndex(lines, positionMs)
        val shouldSing = if (estimated) {
            // Do começo da primeira frase até o fim da última, pausas incluídas.
            i >= 0 && positionMs < LyricTiming.sungEndMs(lines, lines.lastIndex)
        } else {
            i >= 0 && lines[i].text.isNotBlank() && positionMs < LyricTiming.sungEndMs(lines, i)
        }

        if (shouldSing) {
            expected++
            linesExpected[i] = (linesExpected[i] ?: 0) + 1
            if (frame.voiced) {
                hits++
                linesHit[i] = (linesHit[i] ?: 0) + 1
                if (i !in linesFirstHitMs) linesFirstHitMs[i] = positionMs
                val k = key
                val m = frame.midi
                if (k != null && m != null) {
                    pitched++
                    linesPitched[i] = (linesPitched[i] ?: 0) + 1
                    if (k.contains(m)) {
                        inKey++
                        linesInKey[i] = (linesInKey[i] ?: 0) + 1
                    }
                }
            }
        }

        val midi = frame.midi
        if (frame.voiced && midi != null) {
            voiced++
            val prev = lastMidi
            if (prev != null && abs(midi - prev) < steadyTolerance) steady++
            lastMidi = midi
        } else {
            lastMidi = null
        }
    }

    /** Ritmo de 0 a 1. Cantar 70% do tempo da linha já conta como completo, por causa das pausas entre palavras. */
    val rhythm: Float get() = if (expected == 0) 0f else min(1f, hits.toFloat() / expected / (if (estimated) presenceTarget else rhythmTarget))

    val steadiness: Float get() = if (voiced < 2) 0f else steady.toFloat() / (voiced - 1)

    /** Afinação de 0 a 1, ou null sem a tonalidade (ou com voz de menos para julgar). */
    val tuning: Float? get() {
        if (key == null || pitched < 20) return null
        val f = inKey.toFloat() / pitched
        return ((f - 0.58f) / (tuningTarget - 0.58f)).coerceIn(0f, 1f)
    }

    val score: Int get() {
        if (expected == 0) return 0
        val t = tuning
        val total = if (t == null) 0.75f * rhythm + 0.25f * steadiness else 0.55f * rhythm + 0.15f * steadiness + 0.3f * t
        return (100 * total).roundToInt()
    }

    /** Linhas em que a pessoa cantou pelo menos 40% do tempo. */
    val linesSung: Int get() = linesExpected.count { (i, n) -> (linesHit[i] ?: 0) >= n * (if (estimated) 0.2f else 0.4f) }
    val linesTotal: Int get() = linesExpected.size

    /**
     * Os trechos que mais pesaram contra a nota, no máximo [max], na ordem da música.
     * Só entram linhas que a música chegou a tocar enquanto você cantava.
     */
    fun weakSpots(lines: List<LyricLine>, max: Int = 3): List<WeakSpot> {
        if (estimated) return emptyList()
        val spots = ArrayList<Pair<Float, WeakSpot>>()
        for ((i, n) in linesExpected) {
            if (n < 8 || i !in lines.indices) continue // linha curta demais para julgar
            val line = lines[i]
            val coverage = (linesHit[i] ?: 0).toFloat() / n
            val late = linesFirstHitMs[i]?.let { it - line.timeMs } ?: 0L
            val spot = when {
                coverage < 0.25f -> WeakSpot(line.timeMs, line.text, WeakSpot.Kind.Silent, "Você quase não cantou esse trecho") to (1f - coverage)
                late > 700 -> WeakSpot(line.timeMs, line.text, WeakSpot.Kind.Late, "Entrou ${"%.1f".format(late / 1000f).replace('.', ',')} s atrasado") to 0.6f + late / 10000f
                coverage < 0.5f -> WeakSpot(line.timeMs, line.text, WeakSpot.Kind.Partial, "Cantou só parte da frase") to (0.5f - coverage)
                offKey(i) -> WeakSpot(line.timeMs, line.text, WeakSpot.Kind.OffKey, "Saiu do tom da música, ${key?.label}") to 0.45f
                else -> null
            } ?: continue
            spots += spot.second to spot.first
        }
        return spots.sortedByDescending { it.first }.take(max).map { it.second }.sortedBy { it.timeMs }
    }

    private fun offKey(i: Int): Boolean {
        val n = linesPitched[i] ?: 0
        return key != null && n >= 10 && (linesInKey[i] ?: 0).toFloat() / n < 0.6f
    }

    val label: String get() = when {
        expected == 0 -> "Prepare a voz"
        score >= 85 -> "Arrasou"
        score >= 70 -> "Mandou bem"
        score >= 50 -> "No ritmo"
        else -> "Solta a voz"
    }
}

/** Um trecho para treinar, com o que aconteceu nele. */
data class WeakSpot(val timeMs: Long, val text: String, val kind: Kind, val tip: String) {
    enum class Kind { Silent, Late, Partial, OffKey }
}
