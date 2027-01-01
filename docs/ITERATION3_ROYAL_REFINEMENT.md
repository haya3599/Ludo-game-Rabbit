# Iteration 3 Royal Question and Surprise refinement

Medium and Hard matches draw questions by square difficulty. Answers move the affected piece subject to route limits and Double Blocks. The result subtitle and offline Puck recording use the resolved outcome, including a shortened move or no legal movement. Surprise squares can send a piece to final home, move an eligible opponent backward, return a piece to its castle, move it back up to three steps, skip its owner's next turn, or grant its owner a Regular plus UltraBoost bonus roll. An opponent retreat with no eligible target reports that outcome. Chained landings use the owner of the piece that triggered each effect.

## Contribution summary

| Commit | Contribution | Technical value |
| --- | --- | --- |
| `797a12b` | Affected-player attribution and pending bonus-roll presentation | Keeps the respondent and recipient correct through chained events. Distinguishes the player-specific Regular plus UltraBoost bonus from an ordinary six reroll and synchronizes the view during a temporary roller handoff. |
| `1949d3e` | Offline narration priority and mixer lifecycle | Gives Puck priority over START and GOODBYE, ducks backing audio, and restores volume gradually. Cancels dialog speech while preserving queued music and effects. Handles mute, results, navigation, and rematch cleanup. |
| `46b8b81` | Royal dialog accessibility and safe keyboard interaction | Adds forward and reverse focus traversal, explicit submission, accessible controls, and a fallback for short work areas. Guards held keys across focus changes and consecutive dialogs. |

The [architecture notes](ARCHITECTURE.md#royal-question-and-surprise-presentation) describe the MVC and Observer boundaries. The model resolves rules and the controller sequences events. The view presents those outcomes and manages dialog and audio lifecycles.

## Keyboard and audio behavior

Tab and Shift+Tab move focus. Space or Enter activates the focused control on release. Choosing an answer enables **Confirm Answer**. Escape and a close request on the challenge leave it pending. Application shutdown disposes the dialog without submitting a choice. A result or surprise closes through **Continue**.

The official project specification, *Ludo Project-V2 - 2026*, defines the movement consequences of correct and incorrect answers on page 4. It does not define a penalty for skipping a question. The acceptance correction removed the skip action and restored the compact purple-and-gold layout with the original mascot, respondent, prompt, and four answers. The result and surprise dialogs use the same corrected text measurement. Scrolling is reserved for content that exceeds the available work area.

**Accepted AWT limitation.** If an Enter or Space release occurs while another application has focus and Java misses it, the affected key's first press-and-release on return clears the guard without activating a control. The next fresh press-and-release works. This prevents a held key from activating a control after Alt+Tab or during a dialog handoff. Mouse and accessibility actions remain available.

Puck narration uses bundled WAVs and follows master mute and the sound-effects settings. Subtitles remain visible while muted. The mixer gives royal narration priority over other speech and reduces music and competing effects until narration ends. Closing the dialog prevents further narration blocks after cancellation is observed. The device may still play audio it already accepted.

## Automated verification

The Phase 3 baseline `46b8b81` had 302 passing tests. The Phase 4 verification adds one desktop integration test that opens an audible royal result with a controlled mixer, activates **Continue**, and checks that the board is restored and music begins recovering without narration in the next mixer block.

After the acceptance corrections, both `mvn clean test` and `mvn clean package` passed in the actual Windows 11 checkout with JDK 19.0.2 and Maven 3.9.12. Each run executed 304 tests with zero failures, errors, or skips, including 26 royal presentation cases and 10 narration mixer cases. Maven compiled for Java 17 and produced the shaded `target/ludo-game-1.0-SNAPSHOT.jar`.

The documented `java -jar target/ludo-game-1.0-SNAPSHOT.jar` launch was smoke-tested with a temporary SQLite path under `target/`. The packaged JVM created the **Ludo Educational Game** window, constructed the home screen, and initialized the isolated database. The packaged `Main` class reports class-file version 61, which targets Java 17. The launch ran on JDK 19.0.2.

| Coverage | Representative tests |
| --- | --- |
| Resolved movement, attribution, and single surprise application | `GameplayPresentationTest`, `SpecialSquareEffectsTest`, `RoyalTurnPresentationTest` |
| Deferred opponent bonus, ordinary six, and transition input lock | `RoyalTurnPresentationTest`, `GameDiceScreenTest` |
| Narration priority, backing PCM continuity, mute, and lifecycle | `AudioNarrationMixerTest`, `EffectsIntegrationTest` |
| Modal controls, safe key handoff, compact bounds, and match isolation | `RoyalPresentationTest` |
| Completion, rematch, and history | `GameCompletionScreenTest` |

## Windows manual acceptance checklist

The corrected packaged application was launched on a Windows desktop reporting 1440×810 to Java. Screenshots were captured from seeded matches using the normal gameplay controller and dialogs. The challenge showed its mascot, respondent, prompt, four answers, and confirmation control without scrolling. The correct, incorrect, and surprise dialogs showed their mascot, affected player, subtitle, and Continue control without scrolling at that desktop size.

The checks below are outstanding. Record the Windows version, Java version, monitor resolution and scaling, audio device, and screen reader used.

- [ ] **Physical keyboard.** In Medium and Hard, Tab and Shift+Tab through the prompt, answers, and **Confirm Answer**. Select with Enter and Space, confirm separately, and verify focus indicators. Confirm that Escape leaves the pending question and selection intact. Verify that application shutdown can close a pending challenge without submitting it.
- [ ] **Alt+Tab and held keys.** Hold Enter or Space, switch apps, and return both while still holding the key and after releasing it outside the game. Check that no action fires from the held key. If Java missed the release, verify that one press-and-release clears the guard. Repeat across question, result, and surprise transitions, including a mouse click while the key remains held.
- [ ] **Mouse.** Select, change, and confirm an answer, then click **Continue**. Check that each click acts once and the board remains locked until the presentation finishes.
- [ ] **Audio.** Enable music and effects. Listen for Puck over START or other cues, backing audio ducking and recovery, and cancellation when continuing quickly. Mute during speech, confirm that subtitles remain visible, and verify that unmuting does not resume canceled speech. Check exit, game completion, and rematch with the same audio device.
- [ ] **Compact layout.** Try a small desktop work area and Windows scaling at 125%, 150%, and 200%. Check long prompts and answers, result subtitles, scrolling, visible focus, and access to every button. Try mixed-DPI monitors if available.
- [ ] **Screen reader.** Verify that answer choices, selected state, **Confirm Answer**, affected player, subtitle, result heading, and **Continue** are announced.
- [ ] **Complete match.** Play a correct and incorrect answer, a chained landing involving another player's piece, and a surprise bonus. Verify Regular plus UltraBoost for the pending recipient, the ordinary six display, and restoration of the original turn when applicable. Complete the game, start a rematch, and verify fresh input and audio state.
