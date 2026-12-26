package app.vozeria

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vozeria.ui.NowPlayingScreen
import app.vozeria.ui.ResultScreen
import app.vozeria.ui.SingResult
import app.vozeria.ui.SettingsScreen
import app.vozeria.ui.SingScreen
import app.vozeria.ui.VozeriaTheme

class MainActivity : ComponentActivity() {

    private val hasAccess = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ScoreHistory.load(this)
        app.vozeria.Settings.load(this)
        LastPlayed.load(this)
        setContent {
            VozeriaTheme {
                val nowPlaying by NowPlayingTracker.state.collectAsStateWithLifecycle()
                val history by ScoreHistory.items.collectAsStateWithLifecycle()
                var screen by remember { mutableStateOf<Screen>(Screen.Home) }
                val np = nowPlaying

                when (val s = screen) {
                    Screen.Home -> NowPlayingScreen(
                        hasAccess = hasAccess.value,
                        nowPlaying = nowPlaying,
                        history = history,
                        onGrantAccess = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        onSing = {
                            // Cantar sempre começa a música do zero.
                            NowPlayingTracker.controls()?.apply { seekTo(0); play() }
                            screen = Screen.Sing
                        },
                        onSettings = { screen = Screen.Settings },
                    )
                    Screen.Settings -> {
                        BackHandler { screen = Screen.Home }
                        SettingsScreen(
                            hasAccess = hasAccess.value,
                            onGrantAccess = {
                                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            },
                            onBack = { screen = Screen.Home },
                        )
                    }
                    Screen.Sing -> {
                        if (np == null) {
                            // O player fechou: volta para o início.
                            LaunchedEffect(Unit) { screen = Screen.Home }
                        } else {
                            SingScreen(
                                np = np,
                                onFinish = {
                                    // Média de antes, para dizer se foi acima ou abaixo do costume.
                                    val before = history.take(10).takeIf { h -> h.isNotEmpty() }?.map { h -> h.score }?.average()?.toInt() // média das 10 mais recentes
                                    // Só guarda quando deu para avaliar: pelo menos 3 linhas e alguma cantada.
                                    val savedAt = if (it.linesTotal >= 3 && it.linesSung >= 1) {
                                        ScoreHistory.add(this@MainActivity, it.title, it.score, it.estimated)
                                    } else null
                                    screen = Screen.Result(it, before, savedAt)
                                },
                            )
                        }
                    }
                    is Screen.Result -> {
                        BackHandler { screen = Screen.Home }
                        ResultScreen(
                            result = s.result,
                            averageBefore = s.averageBefore,
                            signature = if (s.savedAt != null) ScoreHistory.lastName else null,
                            onSign = { name -> s.savedAt?.let { ScoreHistory.sign(this@MainActivity, it, name) } },
                            onShare = {
                                val text = "Tirei ${s.result.score} no Vozeria cantando ${s.result.title}" +
                                    (if (s.result.artist.isNotBlank()) ", de ${s.result.artist}" else "") + "!"
                                startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                                        "Compartilhar nota",
                                    ),
                                )
                            },
                            // Volta para o início, que mostra a música tocando e as últimas notas.
                            onSingAgain = { screen = Screen.Home },
                            onHome = { screen = Screen.Home },
                        )
                    }
                }
            }
        }
    }

    // Ao voltar das configurações do Android, confere de novo se o acesso foi liberado.
    override fun onResume() {
        super.onResume()
        val granted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        hasAccess.value = granted
        if (granted) NowPlayingTracker.start(this)
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object Sing : Screen
    data object Settings : Screen
    data class Result(val result: SingResult, val averageBefore: Int?, val savedAt: Long?) : Screen
}
