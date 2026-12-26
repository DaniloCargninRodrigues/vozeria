package app.vozeria.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vozeria.Difficulty
import app.vozeria.KeyRepository
import app.vozeria.ScoreHistory
import app.vozeria.Settings
import app.vozeria.VoiceFrame
import app.vozeria.VoiceMeter
import app.vozeria.VozeriaSettings
import kotlinx.coroutines.flow.catch
import kotlin.math.roundToInt

private val Danger = Color(0xFFF87171)

/** Configurações, como no protótipo (sem a bolha flutuante, que vem depois). */
@Composable
fun SettingsScreen(hasAccess: Boolean, onGrantAccess: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val s by Settings.state.collectAsStateWithLifecycle()
    fun update(change: (VozeriaSettings) -> VozeriaSettings) = Settings.update(context, change)
    var confirmClear by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current

    Column(
        Modifier
            .fillMaxSize()
            .background(VozeriaColors.Ground)
            .safeDrawingPadding(),
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(VozeriaColors.Surface, RoundedCornerShape(12.dp))
                    .border(1.dp, VozeriaColors.Border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack)
                    .semantics { contentDescription = "Voltar" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = VozeriaColors.Text, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.size(12.dp))
            Text("Configurações", color = VozeriaColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Section("Letra e sincronia") {
                Stepper(
                    title = "Atraso do som",
                    subtitle = "Fone ou caixa Bluetooth, TV. Se a letra vem antes do som, aumente.",
                    value = delayLabel(s.delayMs),
                    onMinus = { update { it.copy(delayMs = it.delayMs - 100) } },
                    onPlus = { update { it.copy(delayMs = it.delayMs + 100) } },
                    minusLabel = "Diminuir atraso",
                    plusLabel = "Aumentar atraso",
                )
                Divider()
                Stepper(
                    title = "Tamanho da letra",
                    subtitle = "${(s.fontScale * 100).roundToInt()}%",
                    value = null,
                    sample = s.fontScale,
                    onMinus = { update { it.copy(fontStep = it.fontStep - 1) } },
                    onPlus = { update { it.copy(fontStep = it.fontStep + 1) } },
                    minusLabel = "Diminuir letra",
                    plusLabel = "Aumentar letra",
                )
                Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Fonte da letra", color = VozeriaColors.Text, fontSize = 15.sp)
                        Text("Onde buscamos a letra sincronizada", color = VozeriaColors.Muted, fontSize = 12.sp)
                    }
                    Text("LRCLIB", color = VozeriaColors.Muted, fontSize = 14.sp)
                }
                Divider()
                // Os termos do GetSongBPM pedem um link para o site deles.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { uri.openUri("https://getsongbpm.com") }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Tom da música", color = VozeriaColors.Text, fontSize = 15.sp)
                        Text(
                            if (KeyRepository.enabled) "Para a nota de afinação" else "Desligado: falta a chave do GetSongBPM",
                            color = VozeriaColors.Muted,
                            fontSize = 12.sp,
                        )
                    }
                    Text("GetSongBPM ›", color = VozeriaColors.Muted, fontSize = 14.sp)
                }
            }

            Section("Voz e microfone") {
                MicTest(s.sensitivity)
                Divider()
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sensibilidade", color = VozeriaColors.Text, fontSize = 15.sp)
                    // Desliza solto e só grava ao soltar.
                    var value by remember(s.sensitivity) { mutableFloatStateOf(s.sensitivity.toFloat()) }
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        onValueChangeFinished = { update { it.copy(sensitivity = value.roundToInt()) } },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = VozeriaColors.Lime,
                            activeTrackColor = VozeriaColors.Lime,
                            inactiveTrackColor = VozeriaColors.Border,
                        ),
                        modifier = Modifier.semantics { contentDescription = "Sensibilidade do microfone" },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ignora a música ao redor", color = VozeriaColors.Muted, fontSize = 12.sp)
                        Text("Capta tudo", color = VozeriaColors.Muted, fontSize = 12.sp)
                    }
                }
                Divider()
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Dificuldade da nota", color = VozeriaColors.Text, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Difficulty.entries.forEach { d ->
                            val on = s.difficulty == d
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .background(if (on) VozeriaColors.Lime else VozeriaColors.Ground, RoundedCornerShape(12.dp))
                                    .border(1.dp, if (on) VozeriaColors.Lime else VozeriaColors.Border, RoundedCornerShape(12.dp))
                                    .clickable { update { it.copy(difficulty = d) } }
                                    .semantics {
                                        role = Role.RadioButton
                                        selected = on
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(d.label, color = if (on) VozeriaColors.Ground else VozeriaColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Text(difficultyHint(s.difficulty), color = VozeriaColors.Muted, fontSize = 12.sp)
                }
            }

            Section("Música tocando") {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Ver o que está tocando", color = VozeriaColors.Text, fontSize = 15.sp)
                        Text("Para sincronizar a letra com qualquer player", color = VozeriaColors.Muted, fontSize = 12.sp)
                    }
                    if (hasAccess) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = VozeriaColors.Lime, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Permitido", color = VozeriaColors.Lime, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        SmallButton("Permitir", onGrantAccess)
                    }
                }
            }

            Section("Você") {
                Text(
                    "Apagar histórico de notas",
                    color = Danger,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { confirmClear = true }
                        .padding(vertical = 14.dp),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, VozeriaColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = VozeriaColors.Lime, modifier = Modifier.size(22.dp))
                Spacer(Modifier.size(12.dp))
                Text(
                    "Sua voz é analisada no próprio celular e nunca é gravada nem enviada.",
                    color = VozeriaColors.NextLine,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            Text(
                "Vozeria · versão ${appVersion(context)}",
                color = VozeriaColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Apagar o histórico?") },
            text = { Text("Todas as notas guardadas somem da tela inicial. Isso não tem volta.") },
            confirmButton = {
                TextButton(onClick = {
                    ScoreHistory.clear(context)
                    confirmClear = false
                }) { Text("Apagar", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar", color = VozeriaColors.Text) } },
            containerColor = VozeriaColors.Surface,
            titleContentColor = VozeriaColors.Text,
            textContentColor = VozeriaColors.Muted,
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), color = VozeriaColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Column(
            Modifier
                .fillMaxWidth()
                .background(VozeriaColors.Surface, RoundedCornerShape(16.dp))
                .border(1.dp, VozeriaColors.Border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp),
            content = content,
        )
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF23232B)))
}

@Composable
private fun Stepper(
    title: String,
    subtitle: String,
    value: String?,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    sample: Float? = null,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = VozeriaColors.Text, fontSize = 15.sp)
            Text(subtitle, color = VozeriaColors.Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.size(10.dp))
        StepButton("−", minusLabel, onMinus)
        Box(Modifier.width(64.dp).height(44.dp), contentAlignment = Alignment.Center) {
            if (sample != null) {
                Text("Aa", color = VozeriaColors.Text, fontSize = (18 * sample).sp, fontWeight = FontWeight.Bold)
            } else if (value != null) {
                Text(value, color = VozeriaColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
        StepButton("+", plusLabel, onPlus)
    }
}

@Composable
private fun StepButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .background(VozeriaColors.Border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = VozeriaColors.Text, fontSize = 18.sp) }
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(44.dp)
            .background(VozeriaColors.Lime, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = VozeriaColors.Ground, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
}

/** Ouve o microfone enquanto a tela está aberta, para ver se a voz é reconhecida. */
@Composable
private fun MicTest(sensitivity: Int) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var last by remember { mutableStateOf<List<VoiceFrame>>(emptyList()) }
    if (granted) {
        LaunchedEffect(sensitivity) {
            VoiceMeter.frames(sensitivity).catch { }.collect { f -> last = (last + f).takeLast(5) }
        }
    }
    val voiced = last.lastOrNull()?.voiced == true
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Teste de microfone", color = VozeriaColors.Text, fontSize = 15.sp)
            Text(if (granted) "Cante uma nota" else "Precisa da permissão do microfone", color = VozeriaColors.Muted, fontSize = 12.sp)
        }
        if (!granted) {
            SmallButton("Permitir") { ask.launch(Manifest.permission.RECORD_AUDIO) }
        } else {
            Row(
                Modifier.height(28.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                repeat(5) { k ->
                    val f = last.getOrNull(k)
                    val level = f?.let { ((it.levelDb + 60f) / 45f).coerceIn(0.15f, 1f) } ?: 0.15f
                    Box(
                        Modifier
                            .size(width = 4.dp, height = (28 * level).dp)
                            .background(if (f?.voiced == true) VozeriaColors.Lime else VozeriaColors.Border, RoundedCornerShape(2.dp)),
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Text(
                if (voiced) "Ouvindo" else "Silêncio",
                color = if (voiced) VozeriaColors.Lime else VozeriaColors.Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp),
            )
        }
    }
}

private fun delayLabel(ms: Int): String {
    val s = "%.1f".format(ms / 1000f).replace('.', ',')
    return (if (ms > 0) "+" else "") + s + " s"
}

private fun difficultyHint(d: Difficulty) = when (d) {
    Difficulty.Easy -> "Perdoa pausas e oscilações. Bom para festa."
    Difficulty.Normal -> "O equilíbrio de sempre."
    Difficulty.Hard -> "Quer a frase quase inteira e o tom firme."
}

private fun appVersion(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
