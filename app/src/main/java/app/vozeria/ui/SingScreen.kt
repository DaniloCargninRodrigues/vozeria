package app.vozeria.ui

import android.Manifest
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.delay
import android.os.SystemClock
import android.app.Presentation
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vozeria.LyricLine
import app.vozeria.LyricTiming
import app.vozeria.LyricsResult
import app.vozeria.NowPlaying
import app.vozeria.NowPlayingTracker
import app.vozeria.BeatGrid
import app.vozeria.KeyRepository
import app.vozeria.MusicKey
import app.vozeria.Settings
import app.vozeria.estimateLines
import app.vozeria.SingScorer
import app.vozeria.TempoRepository
import app.vozeria.VoiceFrame
import app.vozeria.VoiceMeter
import app.vozeria.WeakSpot
import kotlinx.coroutines.flow.catch
import kotlin.math.abs

/** O resultado que vai para a tela final. */
data class SingResult(
    val title: String,
    val artist: String,
    val score: Int,
    val label: String,
    val rhythm: Float,
    val steadiness: Float,
    /** Null quando não sabemos a tonalidade da música. */
    val tuning: Float? = null,
    val linesSung: Int,
    val linesTotal: Int,
    /** Letra sem tempo: rolou sozinha e a nota vale pela voz ao longo da música. */
    val estimated: Boolean = false,
    val art: Bitmap?,
    val weakSpots: List<WeakSpot>,
)

/** Um pedaço da voz e o ponto da música em que ele foi cantado. */
private data class TimedFrame(val songMs: Long, val frame: VoiceFrame)

@Composable
fun SingScreen(
    np: NowPlaying,
    onFinish: (SingResult) -> Unit,
) {
    val context = LocalContext.current
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }
    LaunchedEffect(Unit) { if (!micGranted) askMic.launch(Manifest.permission.RECORD_AUDIO) }

    val lyrics = rememberLyrics(np)
    // Letra sem tempo também canta: os tempos são estimados pela duração da música.
    val syncedLines = (lyrics as? LyricsResult.Synced)?.lines.orEmpty()
    val estimated = lyrics is LyricsResult.Plain
    val lines = remember(lyrics, np.durationMs) {
        when (lyrics) {
            is LyricsResult.Synced -> lyrics.lines
            is LyricsResult.Plain -> estimateLines(lyrics.text, np.durationMs)
            else -> emptyList()
        }
    }
    val settings by Settings.state.collectAsStateWithLifecycle()
    // ~30 vezes por segundo, para a letra e a faixa da voz andarem lisas.
    // O atraso do Bluetooth/TV faz a letra esperar o som chegar no seu ouvido.
    val position = (rememberPosition(np, intervalMs = 33) - settings.delayMs).coerceAtLeast(0)
    var bpm by remember(np.title, np.artist) { mutableStateOf<Float?>(null) }
    LaunchedEffect(np.title, np.artist) {
        bpm = TempoRepository.bpm(np.title, np.artist, np.durationMs)
    }
    // A fase da batida vem dos tempos reais da letra; estimados só atrapalhariam.
    val beats = remember(bpm, syncedLines) { bpm?.let { BeatGrid(it, syncedLines) } }
    var musicKey by remember(np.title, np.artist) { mutableStateOf<MusicKey?>(null) }
    LaunchedEffect(np.title, np.artist) {
        musicKey = KeyRepository.find(np.title, np.artist)
    }

    // A música que está sendo cantada. Se o player trocar de música, ela termina.
    var session by remember { mutableStateOf(np.title to np.artist) }
    var scorer by remember { mutableStateOf(SingScorer(settings.difficulty)) }
    var sessionLines by remember { mutableStateOf(emptyList<LyricLine>()) }
    var sessionArt by remember { mutableStateOf(np.art) }
    val sameSong = (np.title to np.artist) == session
    LaunchedEffect(lines, sameSong) { if (sameSong && lines.isNotEmpty()) sessionLines = lines }
    LaunchedEffect(np.art, sameSong) { if (sameSong && np.art != null) sessionArt = np.art }

    var score by remember(scorer) { mutableIntStateOf(0) }
    var label by remember(scorer) { mutableStateOf(scorer.label) }
    var recent by remember { mutableStateOf(emptyList<TimedFrame>()) }
    var micError by remember { mutableStateOf(false) }

    val currentNp by rememberUpdatedState(np)
    val currentLines by rememberUpdatedState(lines)
    // A tonalidade pode chegar depois que você começou: daí em diante a afinação conta.
    LaunchedEffect(musicKey, scorer) { scorer.key = musicKey }
    LaunchedEffect(estimated, scorer) { scorer.estimated = estimated }
    val currentSame by rememberUpdatedState(sameSong)
    val currentDelay by rememberUpdatedState(settings.delayMs)

    if (micGranted) {
        LaunchedEffect(scorer) {
            VoiceMeter.frames(settings.sensitivity)
                .catch { micError = true }
                .collect { frame ->
                    val p = currentNp
                    val songMs = (p.positionAt(frame.atElapsedMs) - currentDelay).coerceAtLeast(0)
                    if (currentSame) scorer.feed(frame, currentLines, songMs, p.isPlaying)
                    score = scorer.score
                    label = scorer.label
                    // ~3,5 segundos de voz para desenhar.
                    recent = (recent + TimedFrame(songMs, frame)).takeLast(80)
                }
        }
    }

    fun result() = SingResult(
        title = session.first,
        artist = session.second,
        score = scorer.score,
        label = scorer.label,
        rhythm = scorer.rhythm,
        steadiness = scorer.steadiness,
        tuning = scorer.tuning,
        linesSung = scorer.linesSung,
        linesTotal = scorer.linesTotal,
        estimated = scorer.estimated,
        art = sessionArt,
        weakSpots = scorer.weakSpots(sessionLines),
    )

    LaunchedEffect(sameSong) {
        if (sameSong) return@LaunchedEffect
        if (scorer.linesTotal > 0) {
            // Trocou de música no meio: mostra o resultado da que estava sendo cantada.
            onFinish(result())
        } else {
            // Ainda não tinha cantado nada: só começa de novo com a música nova.
            session = np.title to np.artist
            scorer = SingScorer(settings.difficulty)
            sessionLines = emptyList()
            sessionArt = np.art
            recent = emptyList()
        }
    }

    // A única saída: finaliza, pausa a música e mostra o resultado.
    // O voltar do Android faz o mesmo, para não sair cantando sem querer.
    fun finish() {
        NowPlayingTracker.controls()?.pause()
        onFinish(result())
    }

    // A tela não apaga enquanto você canta.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // TV conectada como segunda tela (HDMI, Miracast): a letra vai para lá e o celular vira controle.
    // Espelhando a tela, a TV já gira sozinha; o botão de girar deita o celular para usar de lado.
    // Sem TV conectada, o celular deita e mostra a tela de TV, para espelhar.
    val tvDisplay = rememberPresentationDisplay()
    var tvMode by remember { mutableStateOf(false) }
    val stage: @Composable () -> Unit = {
        TvStage(
            title = np.title,
            artist = np.artist,
            art = np.art,
            lyrics = lyrics,
            lines = lines,
            position = position,
            score = score,
            label = label,
            beats = beats,
            isPlaying = np.isPlaying,
            recent = recent,
            musicKey = musicKey,
            fontScale = settings.fontScale,
            onExit = if (tvDisplay == null) ({ tvMode = false }) else null,
        )
    }
    BackHandler { finish() }
    if (tvDisplay != null) {
        TvPresentation(tvDisplay, stage)
    } else if (tvMode) {
        LandscapeWhileShown()
        BackHandler { tvMode = false }
        stage()
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VozeriaColors.Ground)
            .safeDrawingPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Cabeçalho
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(np.title, color = VozeriaColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tvDisplay != null) {
                    Text("Mostrando a letra na TV", color = VozeriaColors.Lime, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    listOf(np.artist, musicKey?.let { "Tom: ${it.label}" }.orEmpty(), "${formatTime(position)} / ${formatTime(np.durationMs)}").filter { it.isNotBlank() }.joinToString(" · "),
                    color = VozeriaColors.Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (tvDisplay == null) {
                Spacer(Modifier.size(12.dp))
                SquareIconButton(Icons.Rounded.ScreenRotation, "Deitar a tela") { tvMode = true }
            }
        }

        // Nota ao vivo
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$score", color = VozeriaColors.Text, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp)
                Spacer(Modifier.size(6.dp))
                Text("pontos", color = VozeriaColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(
                label,
                color = VozeriaColors.Ground,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .background(VozeriaColors.Lime, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        // Letra
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            when (lyrics) {
                null -> Hint("Procurando a letra…")
                is LyricsResult.Synced, is LyricsResult.Plain -> ScrubLines(lines, position, np.durationMs) { shown -> KaraokeLines(lines, shown, scale = settings.fontScale) }
                else -> Hint("Não achei a letra dessa música. Tente outra.")
            }
        }

        // Voz
        VoicePanel(
            position = position,
            recent = recent,
            musicKey = musicKey,
            lines = lines,
            beats = beats,
            isPlaying = np.isPlaying,
            micGranted = micGranted,
            micError = micError,
            onAskMic = { askMic.launch(Manifest.permission.RECORD_AUDIO) },
        )

        // Controles do player
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            RoundIconButton(Icons.Rounded.SkipPrevious, "Faixa anterior", 52, filled = false) {
                NowPlayingTracker.controls()?.skipToPrevious()
            }
            RoundIconButton(
                if (np.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (np.isPlaying) "Pausar" else "Tocar",
                64,
                filled = true,
            ) {
                val c = NowPlayingTracker.controls()
                if (np.isPlaying) c?.pause() else c?.play()
            }
            RoundIconButton(Icons.Rounded.SkipNext, "Próxima faixa", 52, filled = false) {
                NowPlayingTracker.controls()?.skipToNext()
            }
            Text(
                "Finalizar",
                color = VozeriaColors.Ground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(VozeriaColors.Lime, RoundedCornerShape(16.dp))
                    .clickable { finish() }
                    .padding(horizontal = 22.dp, vertical = 15.dp),
            )
        }
    }
}

/**
 * Arrastar a letra como a barra de um player: a letra anda junto com o dedo,
 * passando pelas linhas e mostrando o tempo. Ao soltar, o player pula para ali.
 * Para cima avança, para baixo volta.
 */
@Composable
private fun ScrubLines(
    lines: List<LyricLine>,
    position: Long,
    durationMs: Long,
    content: @Composable (shownMs: Long) -> Unit,
) {
    val density = LocalDensity.current
    // Quanto o dedo anda para passar de uma linha para a outra.
    val linePx = with(density) { 72.dp.toPx() }
    val currentPosition by rememberUpdatedState(position)

    var dragging by remember { mutableStateOf(false) }
    var startIndex by remember { mutableFloatStateOf(0f) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    // Depois de soltar, segura a letra no ponto escolhido até o player chegar lá.
    var pendingMs by remember { mutableStateOf<Long?>(null) }

    val lastIndex = (lines.size - 1).coerceAtLeast(0)
    val fractional = (startIndex - dragPx / linePx).coerceIn(-1f, lastIndex.toFloat())
    val previewMs = if (dragging) timeAtIndex(lines, fractional, durationMs) else null

    LaunchedEffect(pendingMs) {
        val target = pendingMs ?: return@LaunchedEffect
        val started = SystemClock.elapsedRealtime()
        while (abs(currentPosition - target) > 1500 && SystemClock.elapsedRealtime() - started < 1500) delay(50)
        pendingMs = null
    }
    val shown = previewMs ?: pendingMs ?: position


    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(lines) {
                detectVerticalDragGestures(
                    onDragStart = {
                        startIndex = indexAtTime(lines, currentPosition)
                        dragPx = 0f
                        dragging = true
                    },
                    onDragEnd = {
                        val target = timeAtIndex(lines, (startIndex - dragPx / linePx).coerceIn(-1f, lastIndex.toFloat()), durationMs)
                        NowPlayingTracker.controls()?.seekTo(target)
                        pendingMs = target
                        dragging = false
                        dragPx = 0f
                    },
                    onDragCancel = {
                        dragging = false
                        dragPx = 0f
                    },
                ) { change, dy ->
                    change.consume()
                    dragPx += dy
                }
            }
            .semantics { contentDescription = "Letra. Arraste para cima ou para baixo para avançar ou voltar a música" },
        contentAlignment = Alignment.CenterStart,
    ) {
        // A própria lista da letra rola suave até a linha do ponto escolhido.
        Box(Modifier.fillMaxSize()) { content(shown) }
        if (previewMs != null) ScrubTime(previewMs, durationMs, Modifier.align(Alignment.TopCenter))
    }
}

/** Tempo e barrinha de progresso que aparecem enquanto você arrasta a letra. */
@Composable
private fun ScrubTime(ms: Long, durationMs: Long, modifier: Modifier) {
    Column(
        modifier
            .background(VozeriaColors.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, VozeriaColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            if (durationMs > 0) "${formatTime(ms)} / ${formatTime(durationMs)}" else formatTime(ms),
            color = VozeriaColors.Text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (durationMs > 0) {
            Box(Modifier.size(width = 120.dp, height = 3.dp).background(VozeriaColors.Border, RoundedCornerShape(2.dp))) {
                Box(
                    Modifier
                        .size(width = 120.dp * (ms.toFloat() / durationMs).coerceIn(0f, 1f), height = 3.dp)
                        .background(VozeriaColors.Lime, RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

/** Posição na letra em "linhas": 3,5 = metade do caminho entre a linha 3 e a 4. -1 = antes da primeira. */
private fun indexAtTime(lines: List<LyricLine>, ms: Long): Float {
    if (lines.isEmpty()) return 0f
    val i = LyricTiming.currentIndex(lines, ms)
    if (i < 0) {
        val first = lines[0].timeMs.coerceAtLeast(1)
        return -1f + ms.toFloat() / first
    }
    val start = lines[i].timeMs
    val end = lines.getOrNull(i + 1)?.timeMs ?: return i.toFloat()
    return i + ((ms - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}

/** O contrário de [indexAtTime]: de uma posição em linhas para o tempo da música. */
private fun timeAtIndex(lines: List<LyricLine>, index: Float, durationMs: Long): Long {
    if (lines.isEmpty()) return 0L
    if (index < 0f) return (lines[0].timeMs * (index + 1f)).toLong().coerceAtLeast(0)
    val i = kotlin.math.floor(index).toInt().coerceIn(0, lines.size - 1)
    val start = lines[i].timeMs
    val end = lines.getOrNull(i + 1)?.timeMs ?: return start
    val t = start + ((end - start) * (index - i)).toLong()
    return if (durationMs > 0) t.coerceAtMost(durationMs) else t
}

/**
 * A letra inteira numa lista que rola suave para cima, como nos players de música:
 * a linha atual fica um pouco acima do meio e vai preenchendo em verde; as que já
 * passaram ficam apagadas e as próximas aparecem logo embaixo, mesmo quando a
 * atual ocupa duas linhas. Todas têm o mesmo tamanho, para nada pular ao trocar.
 */
@Composable
internal fun KaraokeLines(lines: List<LyricLine>, position: Long, scale: Float = 1f, centered: Boolean = false) {
    val i = LyricTiming.currentIndex(lines, position)
    // Item 0 é a introdução (antes da primeira linha); a linha k da letra é o item k + 1.
    val currentItem = i + 1
    val listState = rememberLazyListState()
    LaunchedEffect(currentItem) {
        listState.animateScrollToItem(currentItem)
    }
    val fontSize = (30 * scale).sp
    val lineHeight = (38 * scale).sp
    val textAlign = align(centered)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A linha atual fica a ~28% do topo; o resto da tela mostra as próximas.
        val top = maxHeight * 0.28f
        LazyColumn(
            state = listState,
            userScrollEnabled = false,
            contentPadding = PaddingValues(top = top, bottom = maxHeight),
            verticalArrangement = Arrangement.spacedBy((18 * scale).dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            modifier = Modifier
                .fillMaxSize()
                // Some aos poucos em cima e embaixo, em vez de cortar a linha.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.16f to Color.Black,
                            0.78f to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            item(key = "intro") {
                val first = lines.firstOrNull()
                val wait = first?.let { ((it.timeMs - position + 999) / 1000).toInt() }
                val text = if (i < 0 && wait != null && wait in 1..9) "Prepare-se… $wait s" else "♪"
                LyricRow(text, LineState.of(0, currentItem), 0f, fontSize, lineHeight, textAlign)
            }
            itemsIndexed(lines, key = { k, line -> "$k-${line.timeMs}" }) { k, line ->
                val item = k + 1
                val progress = if (item == currentItem) LyricTiming.progress(lines, k, position) else 0f
                LyricRow(line.text.ifBlank { "♪" }, LineState.of(item, currentItem), progress, fontSize, lineHeight, textAlign)
            }
        }
    }
}

private enum class LineState {
    Past, Current, Next, Later;

    companion object {
        fun of(item: Int, current: Int) = when {
            item < current -> Past
            item == current -> Current
            item == current + 1 -> Next
            else -> Later
        }
    }
}

@Composable
private fun LyricRow(
    text: String,
    state: LineState,
    progress: Float,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    textAlign: TextAlign,
) {
    // A troca de destaque também é suave.
    val alpha by animateFloatAsState(
        when (state) {
            LineState.Past -> 0.3f
            LineState.Current -> 1f
            LineState.Next -> 0.75f
            LineState.Later -> 0.45f
        },
        tween(350),
        label = "destaque",
    )
    val sung = if (state == LineState.Current) (text.length * progress).toInt().coerceIn(0, text.length) else 0
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = VozeriaColors.Lime)) { append(text.substring(0, sung)) }
            append(text.substring(sung))
        },
        color = VozeriaColors.Text,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Bold,
        textAlign = textAlign,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha },
    )
}

private val OffKey = Color(0xFFF5A524)

private fun align(centered: Boolean) = if (centered) TextAlign.Center else TextAlign.Start

@Composable
private fun VoicePanel(
    position: Long,
    recent: List<TimedFrame>,
    musicKey: MusicKey?,
    lines: List<LyricLine>,
    beats: BeatGrid?,
    isPlaying: Boolean,
    micGranted: Boolean,
    micError: Boolean,
    onAskMic: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(VozeriaColors.Surface, RoundedCornerShape(18.dp))
            .border(1.dp, VozeriaColors.Border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            !micGranted -> {
                Text("O Vozeria precisa do microfone para ouvir você cantar. Nada é gravado.", color = VozeriaColors.Muted, fontSize = 13.sp)
                PillButton("Permitir microfone", filled = true, onClick = onAskMic)
            }
            micError -> Text("Não consegui usar o microfone. Feche outros apps que estejam gravando e tente de novo.", color = VozeriaColors.Muted, fontSize = 13.sp)
            else -> {
                // Só a legenda das cores; dicas de uso não aparecem durante a festa.
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Legend("Sua voz", VozeriaColors.Lime)
                    if (musicKey != null) Legend("Fora do tom", OffKey)
                }
                VoiceLane(position, recent, musicKey, lines)
                BeatBars(position, beats, isPlaying, recent)
            }
        }
    }
}

@Composable
private fun Legend(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 14.dp, height = 4.dp).background(color, RoundedCornerShape(2.dp)))
        Spacer(Modifier.size(6.dp))
        Text(text, color = VozeriaColors.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun PillButton(text: String, filled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (filled) VozeriaColors.Ground else VozeriaColors.Text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(if (filled) VozeriaColors.Lime else VozeriaColors.Border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/**
 * Os últimos ~3,5 s do seu tom, andando da direita para a esquerda.
 * Bolinha: onde sua voz está agora.
 */
@Composable
private fun VoiceLane(position: Long, recent: List<TimedFrame>, musicKey: MusicKey?, lines: List<LyricLine>, height: Dp = 84.dp) {
    val voiceTrail = remember(recent) { smoothTrail(recent) }
    val center = remember(recent) {
        val ref = voiceTrail.flatten().map { it.second }.sorted()
        if (ref.isEmpty()) 60f else ref[ref.size / 2]
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = "Tom da sua voz" },
    ) {
        // A bolinha fica no meio: à esquerda o que você cantou, à direita o que vem.
        val pastMs = 3500f
        val nowX = size.width * 0.5f
        val pxPerMs = nowX / pastMs
        fun x(songMs: Long) = nowX + (songMs - position) * pxPerMs
        fun y(midi: Float) = size.height * (0.5f - (midi - center) / 18f).coerceIn(0.08f, 0.92f)

        fun drawTrail(trail: List<List<Pair<Long, Float>>>, color: Color, width: Float) {
            trail.forEach { segment ->
                if (segment.size < 2) return@forEach
                val path = Path()
                segment.forEachIndexed { k, (ms, midi) ->
                    val px = x(ms).coerceIn(0f, nowX)
                    if (k == 0) path.moveTo(px, y(midi)) else path.lineTo(px, y(midi))
                }
                drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }

        // As notas da escala da música, como linhas de pauta bem fracas: cante em cima delas.
        if (musicKey != null) {
            val low = (center - 9f).toInt()
            for (n in low..(center + 9f).toInt() + 1) {
                if (!musicKey.contains(n.toFloat())) continue
                val yy = y(n.toFloat())
                drawLine(VozeriaColors.Divider, Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1.dp.toPx())
            }
        }

        // Os trechos em que a letra é cantada, chegando da direita: dá para ver quando entrar.
        val barH = 4.dp.toPx()
        val barY = size.height - barH
        lines.forEachIndexed { i, line ->
            if (line.text.isBlank()) return@forEachIndexed
            val x0 = x(line.timeMs)
            val x1 = x(LyricTiming.sungEndMs(lines, i))
            if (x1 < 0f || x0 > size.width) return@forEachIndexed
            val color = when {
                x1 < nowX -> VozeriaColors.Divider
                x0 <= nowX -> VozeriaColors.Lime.copy(alpha = 0.6f)
                else -> VozeriaColors.Lane
            }
            drawRoundRect(
                color,
                topLeft = Offset(x0.coerceAtLeast(0f), barY),
                size = Size((x1.coerceAtMost(size.width) - x0.coerceAtLeast(0f)).coerceAtLeast(barH), barH),
                cornerRadius = CornerRadius(barH / 2),
            )
        }

        // Marca do "agora"
        drawLine(VozeriaColors.Border, Offset(nowX, 0f), Offset(nowX, size.height), strokeWidth = 2f)

        drawTrail(voiceTrail, VozeriaColors.Lime, 4.dp.toPx())

        // Bolinha: onde a voz está agora. Parada e apagada quando você não canta.
        val last = voiceTrail.lastOrNull()?.lastOrNull()
        val singingNow = last != null && position - last.first < 300
        val dotY = last?.let { y(it.second) } ?: (size.height / 2)
        // Laranja quando a nota de agora está fora da escala da música.
        val glow = if (singingNow && musicKey != null && last != null && !musicKey.contains(last.second)) OffKey else VozeriaColors.Lime
        if (singingNow) drawCircle(glow.copy(alpha = 0.45f), radius = 12.dp.toPx(), center = Offset(nowX, dotY))
        drawCircle(if (singingNow) VozeriaColors.Text else VozeriaColors.Faded, radius = 7.dp.toPx(), center = Offset(nowX, dotY))
    }
}

/**
 * Transforma os pedaços de áudio em trechos contínuos: suaviza o tom,
 * ignora saltos de oitava (erro comum da detecção) e emenda pausas curtas,
 * para a linha não ficar pontilhada.
 */
private fun smoothTrail(frames: List<TimedFrame>): List<List<Pair<Long, Float>>> {
    val segments = ArrayList<List<Pair<Long, Float>>>()
    var current = ArrayList<Pair<Long, Float>>()
    var smooth: Float? = null
    var gap = 0
    for (tf in frames) {
        val m = tf.frame.midi
        if (tf.frame.voiced && m != null) {
            val prev = smooth
            smooth = when {
                prev == null -> m
                abs(m - prev) > 9f -> prev // salto de oitava: mantém o tom anterior
                else -> prev * 0.55f + m * 0.45f
            }
            current.add(tf.songMs to smooth)
            gap = 0
        } else {
            gap++
            if (gap > 6 && current.isNotEmpty()) {
                // Mais de ~0,3 s sem som: fecha o trecho.
                segments.add(current)
                current = ArrayList()
                smooth = null
            }
        }
    }
    if (current.isNotEmpty()) segments.add(current)
    return segments
}

/**
 * Barras verdes que pulam na batida da música (BPM da Deezer), como um equalizador:
 * crescem do meio para cima e para baixo, batem quase no teto a cada batida,
 * dão um repique no contratempo e quicam ao cair. Se a música não tiver BPM,
 * as barras seguem o volume da sua voz.
 */
@Composable
private fun BeatBars(
    position: Long,
    beats: BeatGrid?,
    isPlaying: Boolean,
    recent: List<TimedFrame>,
    count: Int = 24,
    height: Dp = 44.dp,
    barWidth: Dp = 6.dp,
) {
    val floor = 0.14f
    val levels: List<Float> = if (beats != null) {
        val (beat, within) = beats.at(position)
        // Todas as batidas são fortes; a primeira do compasso é a mais forte.
        val accent = when (((beat % 4) + 4) % 4) {
            0L -> 1f
            2L -> 0.9f
            else -> 0.78f
        }
        val hit = kotlin.math.exp(-within * 1.8f)
        // Repique no contratempo (meio da batida).
        val offbeat = if (within >= 0.5f) 0.35f * kotlin.math.exp(-(within - 0.5f) * 6f) else 0f
        val energy = if (isPlaying) (accent * hit + offbeat).coerceAtMost(1f) else 0f
        List(count) { i ->
            // O meio é mais alto que as pontas; cada batida sorteia um pouco a altura de cada barra.
            val center = 1f - kotlin.math.abs(i - (count - 1) / 2f) / (count / 2f)
            val envelope = 0.55f + 0.45f * center
            val r = (((beat * 7919L + i * 104729L) % 1000L + 1000L) % 1000L) / 1000f
            val jitter = 0.72f + 0.28f * r
            (floor + (1f - floor) * energy * envelope * jitter).coerceIn(floor, 1f)
        }
    } else {
        val last = recent.takeLast(count)
        List(count) { k ->
            val f = last.getOrNull(k - (count - last.size))?.frame
            // -60 dB = barra mínima, -15 dB = barra cheia.
            f?.let { ((it.levelDb + 60f) / 45f).coerceIn(floor, 1f) } ?: floor
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = if (beats != null) "Batida da música" else "Volume da sua voz" },
        horizontalArrangement = Arrangement.spacedBy(barWidth * 0.66f, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        levels.forEachIndexed { i, target ->
            // Mola: sobe rápido e quica um pouco ao descer.
            val level by animateFloatAsState(
                target,
                spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow * 2f),
                label = "barra$i",
            )
            Box(
                Modifier
                    .size(width = barWidth, height = height * level.coerceIn(floor, 1.08f).coerceAtMost(1f))
                    .background(
                        VozeriaColors.Lime.copy(alpha = 0.45f + 0.55f * level.coerceIn(0f, 1f)),
                        RoundedCornerShape(barWidth / 2),
                    ),
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = VozeriaColors.Muted, fontSize = 18.sp, lineHeight = 26.sp)
}

@Composable
private fun SquareIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .background(VozeriaColors.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, VozeriaColors.Border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = VozeriaColors.Text, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun RoundIconButton(icon: ImageVector, description: String, size: Int, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .background(if (filled) VozeriaColors.Text else Color.Transparent, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) VozeriaColors.Ground else VozeriaColors.Text,
            modifier = Modifier.size(if (filled) 30.dp else 26.dp),
        )
    }
}

/**
 * A tela para a TV, deitada: letra bem grande no meio, a música e a nota em cima,
 * a batida e a sua voz embaixo. Os tamanhos crescem com a altura da tela.
 */
@Composable
private fun TvStage(
    title: String,
    artist: String,
    art: Bitmap?,
    lyrics: LyricsResult?,
    lines: List<LyricLine>,
    position: Long,
    score: Int,
    label: String,
    beats: BeatGrid?,
    isPlaying: Boolean,
    recent: List<TimedFrame>,
    musicKey: MusicKey?,
    fontScale: Float,
    onExit: (() -> Unit)?,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(VozeriaColors.Ground),
    ) {
        // 1 = uma tela de 360 dp de altura (celular deitado); TVs costumam ter mais.
        val k = (maxHeight.value / 360f).coerceIn(0.8f, 2.5f)
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = (32 * k).dp, vertical = (20 * k).dp),
            verticalArrangement = Arrangement.spacedBy((12 * k).dp),
        ) {
            // Música e nota
            Row(verticalAlignment = Alignment.CenterVertically) {
                val shape = RoundedCornerShape((8 * k).dp)
                if (art != null) {
                    val image = remember(art) { art.asImageBitmap() }
                    Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size((44 * k).dp).clip(shape))
                } else {
                    Box(Modifier.size((44 * k).dp).background(VozeriaColors.Border, shape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VozeriaColors.Muted, modifier = Modifier.size((20 * k).dp))
                    }
                }
                Spacer(Modifier.size((12 * k).dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = VozeriaColors.Text, fontSize = (16 * k).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (artist.isNotBlank()) {
                        Text(artist, color = VozeriaColors.Muted, fontSize = (12 * k).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(
                    label,
                    color = VozeriaColors.Ground,
                    fontSize = (12 * k).sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(VozeriaColors.Lime, RoundedCornerShape(999.dp))
                        .padding(horizontal = (10 * k).dp, vertical = (4 * k).dp),
                )
                Spacer(Modifier.size((14 * k).dp))
                Text("$score", color = VozeriaColors.Text, fontSize = (34 * k).sp, lineHeight = (34 * k).sp, fontWeight = FontWeight.Bold)
                if (onExit != null) {
                    Spacer(Modifier.size((14 * k).dp))
                    SquareIconButton(Icons.Rounded.StayCurrentPortrait, "Voltar a tela em pé", onExit)
                }
            }

            // Letra
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (lyrics) {
                    null -> Text("Procurando a letra…", color = VozeriaColors.Muted, fontSize = (22 * k).sp)
                    is LyricsResult.Synced, is LyricsResult.Plain -> KaraokeLines(lines, position, scale = 1.2f * k * fontScale, centered = true)
                    else -> Text("Não achei a letra dessa música.", color = VozeriaColors.Muted, fontSize = (22 * k).sp)
                }
            }

            // Batida e voz
            BeatBars(position, beats, isPlaying, recent, count = 40, height = (36 * k).dp, barWidth = (8 * k).dp)
            VoiceLane(position, recent, musicKey, lines, height = (44 * k).dp)
        }
    }
}

/** A primeira tela extra que aceita apresentação (TV por HDMI, Miracast...), ou null. */
@Composable
private fun rememberPresentationDisplay(): Display? {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(DisplayManager::class.java) }
    fun find() = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()
    var display by remember { mutableStateOf(find()) }
    DisposableEffect(manager) {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) { display = find() }
            override fun onDisplayRemoved(id: Int) { display = find() }
            override fun onDisplayChanged(id: Int) { display = find() }
        }
        manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterDisplayListener(listener) }
    }
    return display
}

/** Mostra [content] na TV conectada enquanto esta tela estiver aberta. */
@Composable
private fun TvPresentation(display: Display, content: @Composable () -> Unit) {
    val activity = LocalContext.current as ComponentActivity
    val current = rememberUpdatedState(content)
    DisposableEffect(display) {
        val presentation = Presentation(activity, display)
        // O contexto da apresentação tem o tamanho e a densidade da TV.
        val view = ComposeView(presentation.context).apply {
            setViewTreeLifecycleOwner(activity)
            setViewTreeSavedStateRegistryOwner(activity)
            setViewTreeViewModelStoreOwner(activity)
            setContent { VozeriaTheme { current.value() } }
        }
        presentation.setContentView(view)
        presentation.show()
        onDispose { presentation.dismiss() }
    }
}

/** Deita o celular enquanto a tela deitada está aberta, e volta ao normal ao sair. */
@Composable
private fun LandscapeWhileShown() {
    val activity = LocalContext.current as ComponentActivity
    DisposableEffect(Unit) {
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity.requestedOrientation = before }
    }
}
