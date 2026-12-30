<div align="center">

# Luft

**An offline chess trainer for Android that explains your moves.**

No account. No ads. No subscription. No internet permission.

[Download](https://github.com/aymaanc/luft/releases/latest) · [What it does](#what-it-does) · [Which version?](#which-version) · [Build it](#build-from-source)

<img src=".github/readme/home.png" width="19%" alt="Home screen"> <img src=".github/readme/play.png" width="19%" alt="A game with each move explained"> <img src=".github/readme/review.png" width="19%" alt="Game review"> <img src=".github/readme/learn.png" width="19%" alt="Lessons and openings"> <img src=".github/readme/puzzles.png" width="19%" alt="Puzzles">

</div>

Play bots, have every move explained, and practise the mistakes you really make. Everything runs on your phone, and because Luft doesn't ask for internet access, Android itself stops it going online.

*Luft* is the chess word for the escape square you make for your king.

## What it does

**Play**
- Bots from about 250 to 2500, and custom games at any strength. Up to about 2400 they use the Maia networks, trained on human games, so their mistakes look human.
- Quick match, which follows your level between games.
- Optional help while you play: grades on the board, each move explained without giving away a better one, a warning before a blunder, and the next move of an opening you choose.

**Understand**
- A review of every game: accuracy, a grade for each move, the key moments and the better move.
- The reason behind a move, in a simple or a detailed version, and whether the move was yours or your opponent's.
- *Show why* plays out what goes wrong. *Retry* lets you find a better move.
- Explore any position and try your own ideas.
- *Name every square*, for learning to read moves.

**Improve**
- 13,485 puzzles, with your own mistakes coming back until you solve them.
- Lessons where you move the pieces, and a trainer for about 3,900 named opening lines.
- After five reviewed games, Luft names the mistakes that cost you most and gives you practice for them.
- Import your games from elsewhere as PGN.

## Which version?

| | **Full** | **Lite** |
|---|---|---|
| Best for | most phones | older or cheaper phones |
| Engine | Stockfish 19 | Stockfish 11 |
| Download | about 95 MB | about 16 MB |
| Processor | 64-bit ARM | 32-bit or 64-bit ARM |

Both need Android 7.0 or newer. If Full won't install, use Lite.

**To install:** download the APK from [Releases](https://github.com/aymaanc/luft/releases/latest), open it, and allow your browser or file manager to install apps when Android asks. Luft can't update itself, so look here for new versions.

## How the explanations work

Stockfish judges each move. Luft then works out the reason from the board and the engine's own lines, using fixed rules: a piece left to be taken, a fork, a threat, a square no pawn can reach. The Full version also asks Stockfish 11, which scores things like king safety and piece activity by name, what the move changed.

There is no AI chatbot, and nothing leaves your phone.

## Good to know

- **Trust the grade and the best move more than the reason.** A reason can be true without being the main one, and some quiet moves get only a general comment.
- Bot ratings are approximate, and don't match ratings on any website.
- Luft has been tested on one phone so far (a Motorola One Fusion with Android 11). It hasn't been tried on a very cheap phone yet, and battery use over a long session hasn't been measured.

If an explanation looks wrong, please [open an issue](https://github.com/aymaanc/luft/issues) with a screenshot.

## Build from source

You need JDK 21 and the Android SDK (compile SDK 36). The engines aren't in the repository; build them on Linux with the Android NDK r27c:

```bash
export ANDROID_NDK_HOME=/path/to/ndk
bash tools/build_stockfish_android.sh        # Stockfish 19, for Full
bash tools/build_stockfish_lite_android.sh   # Stockfish 11, for Lite and for Full's explanations

sh gradlew assembleFullDebug assembleLiteDebug
sh gradlew testFullDebugUnitTest testLiteDebugUnitTest lintFullDebug lintLiteDebug
```

Without an engine, a build falls back to a weak built-in one and says so in Settings > Engine.

## Credits and licence

Luft is a modified version of **[Chess Tutor](https://github.com/Bennykent21/Chess-tutor-app)** by Bennykent21 and contributors, started in December 2026 from commit `4cb7724`. Most of the app is their work, and their history is kept in this repository. Luft takes out everything that needed a connection and the extras around the chess, and adds the explanations, the Lite version and the coach.

It also stands on [Stockfish](https://stockfishchess.org), [Maia Chess](https://maiachess.com), the [Lichess](https://lichess.org) puzzles and opening names, and many artists. [LICENSES.md](LICENSES.md) lists every part.

Luft is free software under the [GNU General Public License v3.0](LICENSE). If you share it, changed or not, you must offer its source under the same licence.
