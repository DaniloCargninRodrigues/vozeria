package app.vozeria

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Difficulty(val label: String) {
    Easy("Fácil"),
    Normal("Normal"),
    Hard("Exigente"),
}

data class VozeriaSettings(
    /** Quanto o som chega atrasado no ouvido (fone ou caixa Bluetooth, TV). A letra espera esse tempo. */
    val delayMs: Int = 0,
    /** Índice em [FONT_SCALES]. */
    val fontStep: Int = 2,
    /** 0 = só voz bem alta perto do microfone; 100 = capta tudo. */
    val sensitivity: Int = 60,
    val difficulty: Difficulty = Difficulty.Normal,
) {
    val fontScale: Float get() = FONT_SCALES[fontStep.coerceIn(FONT_SCALES.indices)]

    companion object {
        val FONT_SCALES = listOf(0.8f, 0.9f, 1f, 1.2f, 1.4f)
        const val MIN_DELAY = -500
        const val MAX_DELAY = 2000
    }
}

/** As configurações, guardadas só no celular. */
object Settings {
    private const val PREFS = "vozeria"

    private val _state = MutableStateFlow(VozeriaSettings())
    val state: StateFlow<VozeriaSettings> = _state.asStateFlow()

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = VozeriaSettings(
            delayMs = p.getInt("atraso_ms", 0),
            fontStep = p.getInt("fonte", 2),
            sensitivity = p.getInt("sensibilidade", 60),
            difficulty = Difficulty.entries.getOrElse(p.getInt("dificuldade", 1)) { Difficulty.Normal },
        )
    }

    fun update(context: Context, change: (VozeriaSettings) -> VozeriaSettings) {
        val s = change(_state.value).let {
            it.copy(
                delayMs = it.delayMs.coerceIn(VozeriaSettings.MIN_DELAY, VozeriaSettings.MAX_DELAY),
                fontStep = it.fontStep.coerceIn(VozeriaSettings.FONT_SCALES.indices),
                sensitivity = it.sensitivity.coerceIn(0, 100),
            )
        }
        _state.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("atraso_ms", s.delayMs)
            .putInt("fonte", s.fontStep)
            .putInt("sensibilidade", s.sensitivity)
            .putInt("dificuldade", s.difficulty.ordinal)
            .apply()
    }
}
