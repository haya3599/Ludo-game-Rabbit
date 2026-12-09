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
- Question Management uses a local SQLite database. Administrators can search, filter, add, edit, delete, and export questions. Super Admins also manage administrator accounts.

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

## Question and administrator management

Launch the executable JAR normally. On first launch with a new database, Ludo creates the demo Super Admin automatically. Open **Question Management** from Home and use this public course demo login.

| Field | Demo value |
| --- | --- |
| Email | `demo.admin@ludo.example` |
| Password | `LudoRoyal-Demo-Only!` |

The bundled credentials are public and intended for local course demonstrations. To distribute a different shared demo login, set both `LUDO_DEMO_ADMIN_EMAIL` and `LUDO_DEMO_ADMIN_PASSWORD` before the first launch on each computer. The password must be 12 to 128 characters. SQLite stores a PBKDF2 password hash with a randomly generated salt for each installation. Keep custom passwords out of source control.

For example, this PowerShell session prompts for the shared login and opens a disposable SQLite database. Use the same configured login on each computer and omit the database override to install it in the normal per-user location.

```powershell
$env:LUDO_DEMO_ADMIN_EMAIL = Read-Host 'Shared demo email'
$secret = Read-Host 'Shared demo password' -AsSecureString
$env:LUDO_DEMO_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
try {
    java "-Dludo.database=target/manual-ludo.sqlite3" -jar .\target\ludo-game-1.0-SNAPSHOT.jar
} finally {
    Remove-Item Env:\LUDO_DEMO_ADMIN_EMAIL, Env:\LUDO_DEMO_ADMIN_PASSWORD
    $secret.Dispose()
}
```

Initialized databases keep their existing accounts, changed passwords, and question edits. For another demo, choose a fresh database path. To create your own first Super Admin in a fresh database or finish setting up a database left without an administrator by an earlier version, launch with `--setup-admin`.

**Log Out** returns to the admin login screen. Players can start a game without an account. Use separate operating-system accounts when users of the computer should have different access to the local database files.

- **Question Management** lists all questions and totals for Easy, Medium, and Hard. Search matches prompts and answer choices. Pick a difficulty to narrow the list. To add or edit a question, enter four distinct choices and select the correct one. Delete requires confirmation.
- **Export TSV** exports the full bank. In Excel, import the file using UTF-8 and a tab delimiter. The correct-choice column uses indexes 0–3 for choices A–D. Text that resembles a spreadsheet formula is escaped.
- **Admin Management** is available to Super Admins. Add an Admin or Super Admin with a temporary password and share it with the recipient securely. The recipient must choose a new password at sign-in. Deactivation and password resets revoke that account’s existing sessions. At least one Super Admin stays active.
- **Change Password** requires the current password. Reset another administrator’s password from Admin Management.

The database is created at `%USERPROFILE%\.ludo-royal\ludo.sqlite3` on Windows and `~/.ludo-royal/ludo.sqlite3` on macOS or Linux. The first database transaction imports all 30 bundled questions. Later edits and deletions are saved in SQLite. A question square skips its prompt when its difficulty has no questions.

Create a test question in each difficulty and verify the counts, then filter by difficulty and search using a word from an answer. Edit a question and restart to verify the edit. Delete a question and restart to verify the deletion. In a Medium or Hard game, land on a question square to draw from the saved bank. For a deterministic manual check, leave only one question in the relevant difficulty. Repeat after deleting it and verify the turn can continue.

Create an Admin, log out, and sign in with the temporary password. Verify that changing it unlocks Question Management. Sign back in as the Super Admin and try the reset and activation controls. The final active Super Admin’s deactivation should be refused.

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
