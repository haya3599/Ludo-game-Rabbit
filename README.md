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

## Test

```sh
mvn test
```

See the [Iteration 2 test report](docs/ITERATION2_TEST_REPORT.md) and [architecture notes](docs/ARCHITECTURE.md). The [Iteration 1 test report](docs/ITERATION1_TEST_REPORT.md) records the earlier Easy release.
