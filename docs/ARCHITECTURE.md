# Architecture

The application follows MVC. `Model` does not import Swing or the other two packages. `View` reads model state in order to draw it. `Controller` is the only package that calls both.

## Model

The model owns game state and rules.

| Class | Responsibility |
| --- | --- |
| `PlayerColor` | Red, Blue, Green, and Yellow, plus the start index on the 52-square track |
| `Player` | Name, colour, and four pieces |
| `Piece` | Castle, track, or home-lane location, and progress along that player's route |
| `GameConfig` | The names, colours, and difficulty chosen before the match |
| `GameConfigValidator` | Rejects counts outside 2–4, blank names, missing colours, and duplicate colours |
| `ValidationResult` | The error list shown by the setup screen |
| `MatchSetup` | Builds players only after validation succeeds |
| `GridPoint`, `BoardGeometry` | Track, home lanes, castle slots, start squares, and arrow squares |
| `BoardLayoutTemplate` | Shared board construction for Medium and Hard |
| `DiceCreator`, `GameDie` | Factory Method and dice implementations for Regular, Boost, and UltraBoost |
| `DiceRoll`, `MovementStrategy` | Raw roll values and shared-track step calculation |
| `MovementRules` | Castle exit and route movement, including the home lane and the exact-finish limit |
| `Game` | Current player, turn number, pending roll, and turn order |
| `Question`, `QuestionBank` | Validated answer choices, initial TSV import, and live gameplay selection from SQLite |
| `LudoDatabase` | Per-user SQLite database, schema initialization, and transaction boundaries |
| `AdminService`, `PasswordHash`, `Role` | Local authentication, administrator lifecycle, password hashing, and session authorization |
| `QuestionService` | Authorized question catalog, edits, counts, and TSV export |
| `RollOutcome`, `ActionResult` | What the controller tells the player after a roll or a click |

## View

The view owns widgets and painting.

| Class | Responsibility |
| --- | --- |
| `MainFrame` | One window. Shows a single registered screen |
| `HomeScreen` | New Game, Game History, Question Management, and How to Play |
| `ComingSoon` | The "Coming in a future iteration" message |
| `GameSetupScreen` | Player count, names, colours, and difficulty selection |
| `GameScreen` | Turn, current player, die, MM:SS timer, Roll Dice, and messages |
| `BoardPanel` | Draws geometry and pieces with `Graphics2D`. Clicks are reported; legality is not decided here |
| `DiceFacePanel` | Draws the latest roll |
| `UiKit` | Shared colours and buttons |
| `AdminViews`, `AdminForms` | Royal management pages, read-only tables, and Swing forms |

Elapsed time starts when the game screen is created and is updated by a Swing timer. It is display state, not a movement rule. The timer stops when the screen is hidden, removed, or the game ends.

## Controller

| Class | Responsibility |
| --- | --- |
| `AppController` | Starts on the home screen, switches screens, and accepts a validated configuration |
| `ScreenRegistry` | Registers the screens that belong to the integrated build |
| `HomeScreens` | Connects Home to setup, the guide, and admin sign-in. History retains its existing placeholder |
| `AdminScreens` | Routes admin sign-in and protected pages and checks permissions before calling management services |
| `SetupScreens` | Runs `GameConfigValidator` and refuses to start while the form is invalid |
| `BoardScreens` | Creates a `Game` for the selected difficulty and shows the board |
| `GameplayController` | Roll Dice and piece clicks |

`Main` starts Swing and passes the explicit initial-setup launch option to `AppController`.

## Question and account storage

| SQLite object | Contents |
| --- | --- |
| `questions` | Stable ID, difficulty, prompt, choices A–D, and a zero-based correct-choice index. The difficulty index supports gameplay draws |
| `administrators` | Stable ID, name, unique case-insensitive email, role, active status, temporary-password flag, PBKDF2 salt, hash, iteration count, and credential version |
| `PRAGMA user_version` | Schema version. The first transaction creates the schema, imports the questions, seeds the demo Super Admin for a normal launch, and sets the version |
| Last-Super-Admin triggers | Reject updates and deletes that would remove the last active Super Admin |

Both controller and services check access. Each protected service operation reads the current account status and credential version in the same transaction as the requested action. An absent session represents a player. Sessions are opaque in-memory objects. Logout revokes them locally, and credential-version changes revoke existing sessions across application instances. The local login service throttles repeated failures. Passwords use PBKDF2-HMAC-SHA256 with a random 16-byte salt and 600,000 iterations.

A normal launch uses the public demo credentials or the pair supplied by `LUDO_DEMO_ADMIN_EMAIL` and `LUDO_DEMO_ADMIN_PASSWORD` when creating a database. Existing schema versions bypass demo provisioning. The explicit `--setup-admin` launch still allows the installation owner to create the first account manually. The operating-system account controls access to the per-user data directory.

## Board representation

`BoardGeometry` stores the routes and square markers for each match. The Easy board uses a 15 by 15 grid. Medium and Hard add rings of 64 and 72 squares, respectively, with fixed starts and arrows.

- Easy has 52 shared track squares. Its start indexes are 0 (Red), 13 (Green), 26 (Yellow), and 39 (Blue). Its own-colour arrows lead into the home lane.
- Medium and Hard have additional arrows that lead to the next inner track. All difficulties use six-square home lanes and four castle slots per colour.
- At match setup, stars are sampled without replacement from shared squares other than starts and arrows. Medium and Hard also place question and surprise markers in that sample.

Yards for colours that are not playing are still drawn. Only participating players receive pieces.

## Dice and movement

1. The current player rolls. A second roll is rejected while a move is pending, and the Roll Dice button is disabled.
2. Legal pieces are highlighted. A castle piece is legal only when the roll is 6. The 6 is spent by leaving the castle: the piece stops on the start square and does not also move six steps.
3. `DiceRoll` selects the movement strategy for the shared track. For Easy it uses the Regular result. For Medium and Hard it multiplies the Regular result by the multiplier face minus one. A piece already in its home lane uses the Regular result.
4. `MovementRules` rejects a move that would pass final home. An opponent's Double Block prevents landing or passing in either direction. If no full move is available, a piece may take a positive partial move to the square before a block.
5. A click on another player's piece is rejected and does not change the turn.
6. After a legal move, the model updates the piece and the view repaints from the new position.

All four players share one computer. "Only the current player can roll" means the model accepts a roll only when it is waiting for a roll, and it accepts a move only for a piece owned by the player whose turn it is.

## Turn progression

Players act in setup order. The turn number starts at 1 and increases when the turn passes. A Regular 6 grants another roll even if a block or zero shared-track steps leave no move. The turn passes after a player finishes all four pieces, when every unfinished piece would overshoot final home, or when the third consecutive six is canceled. Finished players are recorded in finish order and skipped in subsequent turns.

After movement, `Game` returns a single opposing piece on an unprotected destination track square to its castle. Stars, starts, and surprise squares protect pieces from capture.

The game ends as soon as all but one player have finished (1, 2, or 3 finishers for games of 2, 3, or 4). `Game` rejects further rolls and moves. `GameplayController` switches `GameScreen` to results with the finish order followed by the remaining player, stops the clock and disables play. The results button returns directly to Home.
