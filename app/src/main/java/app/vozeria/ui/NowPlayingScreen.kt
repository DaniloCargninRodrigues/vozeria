package app.vozeria.ui

import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vozeria.LastPlayed
import app.vozeria.LastSong
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.vozeria.NowPlayingTracker
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vozeria.LyricsRepository
import app.vozeria.LyricsResult
import app.vozeria.NowPlaying
import app.vozeria.PastScore
import kotlinx.coroutines.delay

/** Tela inicial, como no protótipo: música tocando, últimas notas e o botão Cantar agora. */
@Composable
fun NowPlayingScreen(
    hasAccess: Boolean,
    nowPlaying: NowPlaying?,
    history: List<PastScore>,
    onGrantAccess: () -> Unit,
    onSing: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VozeriaColors.Ground)
            .safeDrawingPadding()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Logo(animated = hasAccess && nowPlaying?.isPlaying == true) }
            Box(
                Modifier
                    .size(44.dp)
                    .background(VozeriaColors.Surface, RoundedCornerShape(12.dp))
                    .border(1.dp, VozeriaColors.Border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onSettings)
                    .semantics { contentDescription = "Configurações" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Settings, contentDescription = null, tint = VozeriaColors.Text, modifier = Modifier.size(20.dp)) }
        }
        Text(
            text = "Cante e encante",
            color = VozeriaColors.Text,
            fontSize = 30.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.Bold,
        )

        // O resto rola: com títulos longos e várias notas nada fica espremido.
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when {
                !hasAccess -> AccessCard(onGrantAccess)
                nowPlaying == null -> {
                    val last by LastPlayed.state.collectAsStateWithLifecycle()
                    val song = last
                    if (song != null) LastSongCard(song) else EmptyCard()
                }
                else -> {
                    val lyrics = rememberLyrics(nowPlaying)
                    PlayingCard(nowPlaying, rememberPosition(nowPlaying), lyrics, canSing = lyrics is LyricsResult.Synced || lyrics is LyricsResult.Plain, onSing = onSing)
                }
            }

            if (history.isNotEmpty()) TopScores(history)
        }
    }
}

/** Ícone de ondas do Vozeria: sempre aparece; só mexe enquanto uma música toca. */
@Composable
private fun Logo(animated: Boolean) {
    val heights = listOf(12, 20, 16, 10)
    val delays = listOf(0, 200, 400, 100)
    val transition = rememberInfiniteTransition(label = "ondas")
    Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .size(36.dp)
                .background(VozeriaColors.Lime, RoundedCornerShape(10.dp)),
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            heights.forEachIndexed { i, h ->
                val scale = if (animated) {
                    transition.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(500, delayMillis = delays[i], easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "onda$i",
                    ).value
                } else 1f
                Box(
                    Modifier
                        .width(3.dp)
                        .height(h.dp)
                        .graphicsLayer {
                            scaleY = scale
                            transformOrigin = TransformOrigin.Center
                        }
                        .background(VozeriaColors.Ground, RoundedCornerShape(2.dp)),
                )
            }
        }
        Spacer(Modifier.size(10.dp))
        Text("Voz", color = VozeriaColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("eria", color = VozeriaColors.Lime, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CardBox(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(VozeriaColors.Surface, RoundedCornerShape(20.dp))
            .border(1.dp, VozeriaColors.Border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

@Composable
private fun AccessCard(onGrantAccess: () -> Unit) = CardBox {
    Text("Ver o que está tocando", color = VozeriaColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Text(
        "Para sincronizar a letra, o Vozeria precisa saber a música e o tempo do seu player. " +
            "No Android isso fica em \"Acesso a notificações\".",
        color = VozeriaColors.Muted,
        fontSize = 14.sp,
    )
    Button(
        onClick = onGrantAccess,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = VozeriaColors.Lime,
            contentColor = VozeriaColors.Ground,
        ),
    ) { Text("Permitir", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

/** Player fechado: mostra a última música e retoma com um toque. */
@Composable
private fun LastSongCard(song: LastSong) = CardBox {
    val context = LocalContext.current
    var trying by remember(song) { mutableStateOf(false) }
    // Se em 2,5 s o player não voltou a tocar sozinho, abre o app dele.
    // Quando ele volta, este cartão some e a espera é cancelada.
    LaunchedEffect(trying) {
        if (!trying) return@LaunchedEffect
        delay(2500)
        LastPlayed.openPlayer(context, song)
        trying = false
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(VozeriaColors.Muted, RoundedCornerShape(4.dp)))
        Spacer(Modifier.size(8.dp))
        Text("Última no ${song.playerName}", color = VozeriaColors.Muted, fontSize = 13.sp)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(72.dp)
                .background(VozeriaColors.Border, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val art = song.art
            if (art != null) {
                Image(
                    art.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VozeriaColors.Muted)
            }
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(song.title, color = VozeriaColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (song.artist.isNotBlank()) Text(song.artist, color = VozeriaColors.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Button(
        onClick = {
            LastPlayed.resume(context, song)
            trying = true
        },
        enabled = !trying,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = VozeriaColors.Text,
            contentColor = VozeriaColors.Ground,
            disabledContainerColor = VozeriaColors.Border,
            disabledContentColor = VozeriaColors.Muted,
        ),
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(8.dp))
        Text(if (trying) "Abrindo ${song.playerName}…" else "Tocar de novo", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EmptyCard() = CardBox {
    Text("Nada tocando", color = VozeriaColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Text(
        "Abra o Spotify, YouTube Music ou outro player e toque uma música.",
        color = VozeriaColors.Muted,
        fontSize = 14.sp,
    )
}

@Composable
private fun PlayingCard(np: NowPlaying, position: Long, lyrics: LyricsResult?, canSing: Boolean, onSing: () -> Unit) = CardBox {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .background(if (np.isPlaying) VozeriaColors.Lime else VozeriaColors.Muted, RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            (if (np.isPlaying) "Tocando agora no " else "Pausado no ") + np.playerName,
            color = VozeriaColors.Muted,
            fontSize = 13.sp,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AlbumArt(np)
        Spacer(Modifier.size(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(np.title, color = VozeriaColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (np.artist.isNotBlank()) {
                Text(np.artist, color = VozeriaColors.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LyricsStatus(lyrics)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (np.durationMs > 0) {
            LinearProgressIndicator(
                progress = { position.toFloat() / np.durationMs },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = VozeriaColors.Text,
                trackColor = VozeriaColors.Border,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), color = VozeriaColors.Muted, fontSize = 12.sp)
            if (np.durationMs > 0) Text(formatTime(np.durationMs), color = VozeriaColors.Muted, fontSize = 12.sp)
        }
    }
    // Trocar de música daqui, para escolher a próxima da fila antes de cantar.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        PlayerButton(Icons.Rounded.SkipPrevious, "Música anterior", filled = false) {
            NowPlayingTracker.controls()?.skipToPrevious()
        }
        if (canSing) {
            // Com letra, o play já é o cantar: a música volta do começo no player e a letra abre.
            SingButton(onSing)
        } else {
            PlayerButton(
                if (np.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (np.isPlaying) "Pausar" else "Tocar",
                filled = true,
            ) {
                val c = NowPlayingTracker.controls()
                if (np.isPlaying) c?.pause() else c?.play()
            }
        }
        PlayerButton(Icons.Rounded.SkipNext, "Próxima música", filled = false) {
            NowPlayingTracker.controls()?.skipToNext()
        }
    }
}

@Composable
private fun PlayerButton(icon: ImageVector, description: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .background(if (filled) VozeriaColors.Text else Color.Transparent, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) VozeriaColors.Ground else VozeriaColors.Text,
            modifier = Modifier.size(if (filled) 26.dp else 24.dp),
        )
    }
}

@Composable
private fun AlbumArt(np: NowPlaying) {
    val shape = RoundedCornerShape(12.dp)
    val art = np.art
    if (art != null) {
        val image = remember(art) { art.asImageBitmap() }
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp).clip(shape))
    } else {
        Box(Modifier.size(72.dp).background(VozeriaColors.Border, shape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VozeriaColors.Muted, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun LyricsStatus(lyrics: LyricsResult?) {
    val (text, found) = when (lyrics) {
        null -> "Procurando a letra…" to false
        is LyricsResult.Synced -> "Letra sincronizada encontrada" to true
        is LyricsResult.Plain -> "Letra sem tempo: rola sozinha" to false
        LyricsResult.NotFound -> "Letra não encontrada" to false
        LyricsResult.Offline -> "Sem internet para buscar a letra" to false
    }
    val color = if (found) VozeriaColors.Lime else VozeriaColors.Muted
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (found) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.size(6.dp))
        }
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TopScores(history: List<PastScore>) {
    // Maior nota primeiro; no empate, quem fez antes fica na frente, como no fliperama.
    val items = remember(history) {
        history.sortedWith(compareByDescending<PastScore> { it.score }.thenBy { it.atMillis }).take(100)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TOP 100", color = VozeriaColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Column {
            items.forEachIndexed { index, item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "${index + 1}",
                        color = if (index < 3) VozeriaColors.Lime else VozeriaColors.Faded,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(36.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title, color = VozeriaColors.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // A assinatura de fliperama no lugar da data; "sem tempo" quando a letra não tinha tempos.
                        val who = item.name ?: whenLabel(item.atMillis)
                        Text(
                            if (item.estimated) "$who · sem tempo" else who,
                            color = VozeriaColors.Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                    Text("${item.score}", color = VozeriaColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(VozeriaColors.Divider))
            }
        }
    }
}

/** "Hoje", "Ontem" ou o dia da semana. */
private fun whenLabel(at: Long): String {
    val day = DateUtils.DAY_IN_MILLIS
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
    cal.set(java.util.Calendar.MINUTE, 0)
    cal.set(java.util.Calendar.SECOND, 0)
    cal.set(java.util.Calendar.MILLISECOND, 0)
    val today = cal.timeInMillis
    return when {
        at >= today -> "Hoje"
        at >= today - day -> "Ontem"
        at >= today - 6 * day -> java.text.SimpleDateFormat("EEEE", java.util.Locale("pt", "BR")).format(at)
            .replaceFirstChar { it.uppercase() }
        else -> java.text.SimpleDateFormat("d 'de' MMM", java.util.Locale("pt", "BR")).format(at)
    }
}

@Composable
private fun SingButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(56.dp),
        shape = RoundedCornerShape(28.dp),
        contentPadding = PaddingValues(horizontal = 24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = VozeriaColors.Lime,
            contentColor = VozeriaColors.Ground,
            disabledContainerColor = VozeriaColors.Border,
            disabledContentColor = VozeriaColors.Muted,
        ),
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(8.dp))
        Text("Cantar", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** A letra da música atual. A busca recomeça só quando a música muda. */
@Composable
internal fun rememberLyrics(np: NowPlaying): LyricsResult? {
    var lyrics by remember(np.title, np.artist) { mutableStateOf<LyricsResult?>(null) }
    LaunchedEffect(np.title, np.artist) {
        lyrics = LyricsRepository.find(np.title, np.artist, np.durationMs)
    }
    return lyrics
}

/** Posição atual da música, recalculada 4 vezes por segundo a partir do que o player informou. */
@Composable
internal fun rememberPosition(np: NowPlaying, intervalMs: Long = 250): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(np, intervalMs) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(intervalMs)
        }
    }
    return np.positionAt(now)
}

internal fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}
