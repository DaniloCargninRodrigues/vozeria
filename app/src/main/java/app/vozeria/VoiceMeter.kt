package app.vozeria

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Um pedaço de ~46 ms de áudio (da sua voz ou da música).
 * [levelDb] é o volume (0 = máximo, -90 = silêncio), [pitchHz] o tom, se houver,
 * e [voiced] diz se tem uma voz ou melodia clara (acima do fundo e com tom definido).
 */
data class VoiceFrame(
    val atElapsedMs: Long,
    val levelDb: Float,
    val pitchHz: Float?,
    val voiced: Boolean,
) {
    /** Nota em semitons (69 = Lá 440 Hz). */
    val midi: Float? get() = pitchHz?.let { 69f + 12f * log2(it / 440f) }
}

/**
 * Analisa áudio em pedaços: volume e tom. Nada é gravado nem enviado:
 * o áudio fica só na memória e é descartado.
 */
object AudioAnalyzer {
    const val RATE = 44100
    const val FRAME = 2048

    /**
     * @param adaptive trata como fundo o nível mais baixo dos últimos ~3 s
     *   (bom para o microfone, onde o ruído muda o tempo todo).
     * @param minHz e [maxHz] limitam o tom procurado.
     */
    fun frames(
        open: () -> AudioRecord,
        adaptive: Boolean,
        minHz: Int,
        maxHz: Int,
        fixedThresholdDb: Float = -55f,
        /** Quantos dB acima do fundo conta como voz. Menor = mais sensível. */
        aboveFloorDb: Float = 6f,
        /** Abaixo disso nunca é voz. */
        minDb: Float = -50f,
    ): Flow<VoiceFrame> = flow {
        val record = open()
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("Áudio indisponível")
        }
        // Onde o aparelho oferece, tenta tirar do microfone o som que o próprio celular toca.
        val echo = if (adaptive && AcousticEchoCanceler.isAvailable()) {
            runCatching { AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
        } else null
        val pcm = ShortArray(FRAME)
        val samples = FloatArray(FRAME)
        val history = FloatArray(64) { -90f }
        var filled = 0
        try {
            record.startRecording()
            while (currentCoroutineContext().isActive) {
                var read = 0
                while (read < FRAME) {
                    val n = record.read(pcm, read, FRAME - read)
                    if (n <= 0) break
                    read += n
                }
                if (read < FRAME) throw IllegalStateException("O áudio parou de responder")
                var sum = 0.0
                for (i in 0 until FRAME) {
                    val v = pcm[i] / 32768f
                    samples[i] = v
                    sum += v * v
                }
                val rms = sqrt(sum / FRAME).toFloat()
                val db = if (rms > 0f) 20f * log10(rms) else -90f
                history[filled % history.size] = db
                filled++
                val threshold = if (adaptive) {
                    // Entre uma palavra e outra a voz para e sobra só o fundo.
                    val n = minOf(filled, history.size)
                    max(minDb, history.copyOf(n).sorted()[n / 5] + aboveFloorDb)
                } else fixedThresholdDb
                val pitch = if (db > threshold) detectPitch(samples, minHz, maxHz) else null
                emit(
                    VoiceFrame(
                        atElapsedMs = SystemClock.elapsedRealtime(),
                        levelDb = db,
                        pitchHz = pitch,
                        voiced = (!adaptive || filled >= 20) && db > threshold && pitch != null,
                    ),
                )
            }
        } finally {
            echo?.release()
            runCatching { record.stop() }
            record.release()
        }
    }.flowOn(Dispatchers.Default)

    /** Tom pelo método YIN. */
    private fun detectPitch(x: FloatArray, minHz: Int, maxHz: Int): Float? {
        val window = FRAME / 2
        val minTau = RATE / maxHz
        val maxTau = RATE / minHz
        val d = FloatArray(maxTau + 2)
        for (tau in 1..maxTau + 1) {
            var s = 0f
            for (i in 0 until window) {
                val diff = x[i] - x[i + tau]
                s += diff * diff
            }
            d[tau] = s
        }
        // Diferença normalizada pela média acumulada.
        var running = 0f
        d[0] = 1f
        for (tau in 1..maxTau + 1) {
            running += d[tau]
            d[tau] = if (running > 0f) d[tau] * tau / running else 1f
        }
        var tau = minTau
        while (tau <= maxTau) {
            if (d[tau] < 0.2f) {
                while (tau + 1 <= maxTau && d[tau + 1] < d[tau]) tau++
                // Ajuste fino entre as amostras vizinhas.
                val a = d[tau - 1]
                val b = d[tau]
                val c = d[tau + 1]
                val den = a - 2 * b + c
                val shift = if (den != 0f) 0.5f * (a - c) / den else 0f
                return RATE / (tau + shift)
            }
            tau++
        }
        return null
    }

    fun bufferBytes(): Int = max(
        AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
        FRAME * 4,
    )
}

/** A sua voz, pelo microfone. Precisa da permissão RECORD_AUDIO já concedida. */
object VoiceMeter {
    /** @param sensitivity 0 = só voz bem alta perto do microfone; 100 = capta tudo. */
    @SuppressLint("MissingPermission")
    fun frames(sensitivity: Int = 60): Flow<VoiceFrame> = AudioAnalyzer.frames(
        open = {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                AudioAnalyzer.RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                AudioAnalyzer.bufferBytes(),
            )
        },
        adaptive = true,
        minHz = 70,
        maxHz = 1000,
        aboveFloorDb = 12f - 9f * sensitivity / 100f,
        minDb = -38f - 20f * sensitivity / 100f,
    )
}
