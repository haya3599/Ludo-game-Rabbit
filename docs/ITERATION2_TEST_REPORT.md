# Iteration 2 test report

Verified on 3 December 2026 on macOS with Temurin JDK 19.0.2 and Apache Maven 3.10.0. Maven compiled for Java 17.

## Automated verification

```sh
mvn -B -o -Daether.syncContext.named.factory=rwlock-local -Djava.awt.headless=true clean verify
```

Build successful. **127 tests passed**, with zero failures, errors, or skipped tests.

| SDP story | Coverage |
| --- | --- |
| US5 — Core rules | `GameFlowTest` covers single-rival capture, randomly placed star protection, and Easy start-square protection for every colour. `DoubleBlockTest` covers blocked paths, partial moves, and rerolls after blocked sixes in all three difficulties. `DiceGameplayTest` and `HomeTrackMovementTest` cover the third consecutive six, exact home entry, and passing the turn when all unfinished pieces would overshoot final home. |
| US6 — Difficulty | `DifficultyBoardTest` checks the route layouts, fixed markers, randomized special-square counts, and a shared board per match. `DiceCreatorTest`, `DiceGameplayTest`, and `MovementStrategyTest` check dice selection and movement, including all 42 valid raw dice combinations. `GameSetupScreenTest` checks difficulty selection from the setup screen. |
| US7 — Completion and rankings | `GameFlowTest` covers finish thresholds and ranking order for games with 2–4 players. `GameCompletionScreenTest` verifies that the final move shows rankings and offers navigation back to Home. |
| US8 — Core unit tests | Maven reran the full suite during the clean build. Tests use scripted dice and check randomized Easy boards by locating the relevant square or using seeded board generation. |

## Executable verification

Maven built `target/ludo-game-1.0-SNAPSHOT.jar`. A desktop smoke test used the packaged classes and application entry point to open the Swing window, select New Game, start an Easy match, and render its board successfully.

## Cross-platform verification

The [GitHub Actions workflow](../.github/workflows/verify.yml) runs the Maven build and headless tests on Windows, macOS, and Ubuntu, then makes the JAR from each successful run available under Artifacts. Results from the GitHub-hosted jobs are pending.

Interactive desktop verification has been completed on macOS. To record the equivalent check on Windows and Linux, run `java -jar ludo-game-1.0-SNAPSHOT.jar` from the directory containing the downloaded JAR, select New Game, and confirm that the Easy board opens. Record the operating system and Java version alongside the result.
