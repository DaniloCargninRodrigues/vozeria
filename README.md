# Vozeria

Karaokê de bolso para Android: canta a música que já está tocando no seu player.

## Estado atual

- Mostra o que está tocando em qualquer player (Spotify, YouTube Music, Deezer…).
- Busca a letra sincronizada no LRCLIB e rola junto com a música.
- **Cantar** (o play do cartão, quando a letra é encontrada): a música volta do começo, a linha atual preenche em verde, o microfone mostra o tom da sua voz
  e a nota sobe enquanto você canta. No fim, mostra ritmo, firmeza e linhas cantadas.

- **Modo TV**: com uma TV conectada como segunda tela (HDMI, Miracast), a letra grande vai para a TV
  e o celular vira o controle. Sem isso, o botão de TV deita o celular numa tela própria para espelhar.
- Trocar de música no player termina a música que estava sendo cantada e mostra o resultado.

## Como abrir e rodar

1. Instale o [Android Studio](https://developer.android.com/studio) (ele já traz o SDK e o JDK).
2. **File › Open** e escolha esta pasta (`Vozeria`). Espere o Gradle sincronizar.
   Se ele oferecer atualizar o Android Gradle Plugin ou o Kotlin, pode aceitar.
3. Ligue a **depuração USB** no celular (Configurações › Sobre › toque 7× em "Número da versão",
   depois Opções do desenvolvedor › Depuração USB), conecte no PC e aperte **Run ▶**.

## Como testar

1. Abra o Vozeria e toque em **Permitir**.
2. Na tela do Android, ligue **Vozeria: ver o que está tocando** e volte.
3. Toque uma música em outro player. O Vozeria mostra a música e o tempo andando.
4. Pause, troque de faixa e avance a música: a tela deve acompanhar.
5. Com uma música que tenha letra, toque em **Cantar agora**, permita o microfone e cante.
   Com fone de ouvido a nota fica mais justa, porque o microfone não ouve a música.

## Como funciona

- `NowPlayingListener`: serviço de notificações que o Android exige para liberar o acesso
  às sessões de mídia. Não lê o conteúdo das notificações.
- `NowPlayingTracker`: acompanha as sessões ativas e escolhe a que está tocando.
  O player informa a posição e a hora em que ela foi medida; `NowPlaying.positionAt()`
  calcula o tempo atual a partir disso.
- `LyricsRepository`: busca a letra no LRCLIB (só envia música, artista e duração).
- `KeyRepository` / `MusicKey`: tonalidade da música pelo GetSongBPM, para a nota de afinação
  (cantar nas notas da escala). Precisa de uma chave grátis em `local.properties`:
  `getsong.key=SUA_CHAVE` (crie em https://getsongbpm.com/api). Sem chave, a afinação fica desligada.
- `TempoRepository` / `BeatGrid`: BPM da música pela API pública da Deezer (só envia música e artista),
  para as barras pulsarem na batida. O passo da batida é acertado pelo início das linhas da letra.
- `ScoreHistory`: últimas notas e a assinatura de 3 letras, guardadas só no celular.
- `VoiceMeter`: lê o microfone, mede volume e tom (método YIN). Nada é gravado.
- `SingScorer`: a nota. Sem a melodia original não dá para conferir cada nota, então mede
  **ritmo** (cantar enquanto a linha está sendo cantada, 75%) e **firmeza** (segurar o tom, 25%).
- `ui/NowPlayingScreen`, `ui/SingScreen`, `ui/ResultScreen`: as telas, com as cores do protótipo.

## Próximos passos

- Ajuste de atraso da letra (− / +) para fone Bluetooth.
- Bolha flutuante por cima do player.
- Modo festa com fila e placar.

## Créditos

- Letras sincronizadas: [LRCLIB](https://lrclib.net)
- Tonalidade das músicas: [GetSongBPM](https://getsongbpm.com)
- Batidas por minuto: [Deezer API](https://developers.deezer.com)
