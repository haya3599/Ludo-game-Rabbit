# Ludo Educational Game

Team RABBIT — Software Engineering and Software Quality Assurance in Information Systems.

The Ludo game supports Easy, Medium, and Hard. The application uses Java Swing and MVC, with Maven for builds and JUnit 5 for tests.

## Requirements

- JDK 17 or newer. The compiler targets Java 17. Iteration 2 was verified with JDK 19.
- Apache Maven 3.9 or newer.

## MVC

- `Model` holds players, pieces, board geometry, dice, movement rules, and turn state. It does not use Swing.
- `View` draws the screens and the board. It does not decide whether a move is legal.
- `Controller` validates setup, starts a match, and connects buttons and piece clicks to the model.

## Project structure

```text
ludo-game/
├── pom.xml
├── README.md
├── src/main/java/Main.java
├── src/main/java/Model/
├── src/main/java/View/
├── src/main/java/Controller/
├── src/main/resources/
├── src/test/java/
└── docs/
```

## Iteration 2

- Set up a local game for 2–4 players with names, unique colours, and a difficulty. Each player starts with four pieces in their castle.
- Easy uses the Regular die on a 52-square track. Medium adds a 64-square ring and the Boost die. Hard adds another 72-square ring and uses the UltraBoost die with the Regular die.
- Each match places its stars randomly on the shared track. Starting squares and arrows have fixed positions. Stars, `#` starts, and surprise squares protect pieces from capture.
- A Regular 6 can release a castle piece and grants an extra roll even if a Double Block or zero shared-track steps leave no move. The turn passes after the player finishes all four pieces, when every unfinished piece would overshoot final home, or when the third consecutive six is canceled.
- Double Blocks prevent opponents from landing on or passing through them. If no full move is available, an eligible piece may stop just before a block.
- Pieces already in their home lanes use only the Regular die. Reaching final home requires the exact distance.
- The game shows the current player, dice, turn number, and elapsed time. Once all but one player finish, it stops the clock and shows the final rankings.

## Iteration 3

- Medium and Hard include question squares backed by 30 course questions. Correct and incorrect answers move the piece by one, two, or three steps, based on question difficulty.
- Surprise squares resolve one of six effects with the probabilities specified in the project brief. Effect movement follows route limits and Double Blocks. Each landing can trigger another question or surprise, forward or backward, for the owner of the piece that landed.
- CSV game history and authorized question management are planned.

## Build

```sh
mvn clean verify
```

## Run

```sh
java -jar target/ludo-game-1.0-SNAPSHOT.jar
```

The JAR runs on a desktop with Java and includes the game resources.

The speaker button beside **Back to Home** opens the sound and animation settings. It includes master mute, separate sound and music volume controls, animation speed, reduced motion, and movement previews. Settings are saved locally. Background music is off by default.

The sound cues and the instrumental loop in `src/main/resources/audio` were synthesized for this project. The game-over cue also mixes three CC0 crowd recordings, documented in [the packaged audio credits](src/main/resources/audio/victory-credits.txt). The results celebration uses the sound-effects volume and follows the mute and reduced-motion settings.

## Developer effects preview

Build the game, then run this PowerShell command from the project directory.

```powershell
java -jar .\target\ludo-game-1.0-SNAPSHOT.jar --preview-effects
```

The preview opens directly on the regular results screen with four sample players, a completed match, and the full victory celebration. Press **F5** or choose **Preview → Replay current effect** to replay the selected sample. The preview starts with sound and motion enabled. Its settings and matches are held in memory. **Back to Home** closes the preview.

| Preview menu | What it plays |
| --- | --- |
| **Results and victory → Game Over celebration** | Full results celebration with synchronized sound |
| **Results and victory → Winner crown and banner** | Congratulations banner, golden name glow, and winner crown |
| **Results and victory → Falling confetti only** | Colored, rotating confetti |
| **Results and victory → Golden sparkles and fireworks only** | Golden sparks and firework bursts |
| **Results and victory → Victory sound only** | Crowd shout, cheers, applause, poppers, and fanfare |
| **Board and dice → Dice roll and sound** | A Regular 6 and a Boost roll |
| **Board and dice → Movable-piece glow and path preview** | Hover over any highlighted piece to see its legal route |
| **Board and dice → Piece movement and sound** | Six steps on the track with the per-step sound and trail |
| **Board and dice → Capture** | An opponent pawn returns to its castle |
| **Board and dice → Double block formed / Double block removed** | Separate stack formation and removal scenarios |
| **Board and dice → Correct answer / Incorrect answer** | Separate automatic answers using the existing question bank and reward or penalty |
| **Board and dice → Surprise square bonus roll / Surprise square return to castle** | Separate positive and negative surprise outcomes |
| **Board and dice → Final home arrival** | One pawn reaches home without ending the match |
| **Board and dice → Player finishes all four pieces** | The on-board crown and winner cue without ending the match |

## Test

```sh
mvn test
```

See the [Iteration 2 test report](docs/ITERATION2_TEST_REPORT.md) and [architecture notes](docs/ARCHITECTURE.md). The [Iteration 1 test report](docs/ITERATION1_TEST_REPORT.md) records the earlier Easy release.
