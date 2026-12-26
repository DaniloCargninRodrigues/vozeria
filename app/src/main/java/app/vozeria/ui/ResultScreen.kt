package app.vozeria.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vozeria.WeakSpot
import kotlin.math.abs
import kotlin.math.roundToInt

private val Amber = Color(0xFFF5B14C)

/** Resultado no estilo do protótipo: capa e banda, anel com a nota, detalhes e onde melhorar. */
@Composable
fun ResultScreen(
    result: SingResult,
    averageBefore: Int?,
    /** Assinatura inicial; null quando a nota não foi guardada (cantou pouco). */
    signature: String?,
    onSign: (String) -> Unit,
    onShare: () -> Unit,
    onSingAgain: () -> Unit,
    onHome: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VozeriaColors.Ground)
            .safeDrawingPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Header(result, onHome)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ScoreRing(result, averageBefore)
            if (signature != null) {
                Signature(signature, onSign)
            } else {
                // Cantou pouco: a nota não entra no histórico, então não tem o que assinar.
                Text(
                    "Para assinar e guardar a nota, cante pelo menos 3 linhas da música.",
                    color = VozeriaColors.Muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VozeriaColors.Surface, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                )
            }
            Details(result)
            if (result.estimated) {
                Text(
                    "Letra sem tempo: a nota vale pela sua voz ao longo da música.",
                    color = VozeriaColors.Faded,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            WeakSpots(result)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(60.dp)
                    .background(VozeriaColors.Surface, RoundedCornerShape(18.dp))
                    .border(1.dp, VozeriaColors.Border, RoundedCornerShape(18.dp))
                    .clickable(onClick = onShare)
                    .semantics { contentDescription = "Compartilhar nota" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Share, contentDescription = null, tint = VozeriaColors.Text, modifier = Modifier.size(22.dp)) }
            Box(
                Modifier
                    .weight(1f)
                    .height(60.dp)
                    .background(VozeriaColors.Lime, RoundedCornerShape(18.dp))
                    .clickable(onClick = onSingAgain),
                contentAlignment = Alignment.Center,
            ) {
                Text("Cantar de novo", color = VozeriaColors.Ground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Fechar, capa, música e banda: quem está olhando sabe o que foi cantado. */
@Composable
private fun Header(result: SingResult, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(44.dp)
                .background(VozeriaColors.Surface, RoundedCornerShape(12.dp))
                .border(1.dp, VozeriaColors.Border, RoundedCornerShape(12.dp))
                .clickable(onClick = onClose)
                .semantics { contentDescription = "Fechar" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = VozeriaColors.Text, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.size(14.dp))
        val shape = RoundedCornerShape(10.dp)
        val art = result.art
        if (art != null) {
            val image = remember(art) { art.asImageBitmap() }
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(shape))
        } else {
            Box(Modifier.size(48.dp).background(VozeriaColors.Border, shape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VozeriaColors.Muted, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(result.title, color = VozeriaColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (result.artist.isNotBlank()) {
                Text(result.artist, color = VozeriaColors.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ScoreRing(result: SingResult, averageBefore: Int?) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(184.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(184.dp).semantics { contentDescription = "Nota ${result.score} de 100" }) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(VozeriaColors.Divider, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(
                    VozeriaColors.Lime,
                    -90f,
                    360f * result.score.coerceIn(0, 100) / 100f,
                    false,
                    Offset(inset, inset),
                    arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${result.score}", color = VozeriaColors.Text, fontSize = 60.sp, lineHeight = 60.sp, fontWeight = FontWeight.Bold)
                Text("de 100", color = VozeriaColors.Muted, fontSize = 13.sp)
            }
        }
        Text(result.label + "!", color = VozeriaColors.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        averageBefore?.let { avg ->
            val diff = result.score - avg
            val text = when {
                diff > 0 -> "$diff ${if (diff == 1) "ponto" else "pontos"} acima da sua média"
                diff < 0 -> "${abs(diff)} ${if (diff == -1) "ponto" else "pontos"} abaixo da sua média"
                else -> "Igual à sua média"
            }
            Text(text, color = VozeriaColors.Muted, fontSize = 14.sp)
        }
    }
}

/** Assinatura da nota, como nos fliperamas, digitada no teclado (até 10 caracteres). */
@Composable
private fun Signature(initial: String, onSign: (String) -> Unit) {
    var name by remember { mutableStateOf(initial.take(MAX_NAME)) }
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("ASSINE SUA NOTA", color = VozeriaColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        BasicTextField(
            value = name,
            onValueChange = {
                name = it.replace("\n", "").take(MAX_NAME)
                onSign(name.trim())
            },
            singleLine = true,
            textStyle = TextStyle(
                color = VozeriaColors.Text,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(VozeriaColors.Lime),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.semantics { contentDescription = "Seu nome para assinar a nota" },
            decorationBox = { field ->
                Box(
                    Modifier
                        .size(width = 240.dp, height = 56.dp)
                        .background(VozeriaColors.Surface, RoundedCornerShape(14.dp))
                        .border(1.dp, VozeriaColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (name.isEmpty()) {
                        Text("Seu nome", color = VozeriaColors.Faded, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.padding(horizontal = 30.dp)) { field() }
                    // Quantas letras ainda cabem, dentro do próprio campo.
                    Text(
                        "${name.length}/$MAX_NAME",
                        color = VozeriaColors.Faded,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            },
        )
    }
}

private const val MAX_NAME = 10

/** Ritmo, firmeza e linhas cantadas. */
@Composable
private fun Details(result: SingResult) {
    val items = buildList {
        add((if (result.estimated) "Presença" else "Ritmo") to "${(result.rhythm * 100).roundToInt()}%")
        add("Firmeza" to "${(result.steadiness * 100).roundToInt()}%")
        result.tuning?.let { add("Afinação" to "${(it * 100).roundToInt()}%") }
        add("Linhas" to "${result.linesSung}/${result.linesTotal}")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (name, value) ->
            Column(
                Modifier
                    .weight(1f)
                    .background(VozeriaColors.Surface, RoundedCornerShape(14.dp))
                    .border(1.dp, VozeriaColors.Border, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(name, color = VozeriaColors.Muted, fontSize = 12.sp, maxLines = 1)
                Text(value, color = VozeriaColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun WeakSpots(result: SingResult) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("ONDE MELHORAR", color = VozeriaColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        if (result.weakSpots.isEmpty()) {
            Text(
                if (result.linesTotal == 0) "Cante um pouco mais para ver onde melhorar." else "Nada para apontar dessa vez. Mandou bem em todos os trechos.",
                color = VozeriaColors.Faded,
                fontSize = 13.sp,
            )
        }
        result.weakSpots.forEach { spot -> WeakSpotRow(spot) }
    }
}

@Composable
private fun WeakSpotRow(spot: WeakSpot) {
    val icon: ImageVector = when (spot.kind) {
        WeakSpot.Kind.Silent -> Icons.Rounded.MicOff
        WeakSpot.Kind.Late -> Icons.Rounded.Timer
        WeakSpot.Kind.Partial -> Icons.Rounded.GraphicEq
        WeakSpot.Kind.OffKey -> Icons.Rounded.MusicNote
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(VozeriaColors.Surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).background(Amber.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    spot.text,
                    color = VozeriaColors.Text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text("  ·  ${formatTime(spot.timeMs)}", color = VozeriaColors.Faded, fontSize = 12.sp, maxLines = 1)
            }
            Text(spot.tip, color = VozeriaColors.Muted, fontSize = 12.sp)
        }
    }
}
