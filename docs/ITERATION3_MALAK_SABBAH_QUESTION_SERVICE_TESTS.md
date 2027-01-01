# Iteration 3 | Question Management unit tests

**Malak Sabbah** · Ludo Royal Edition · `test/malak-unit-tests` · 20 December 2026

[Full Java test code](../src/test/java/Model/QuestionServiceMalakTest.java) · [Production class](../src/main/java/Model/QuestionService.java) · [Six existing tests](../src/test/java/Model/QuestionServiceTest.java)

## Execution results

The ten new JUnit Jupiter tests passed as a class, in the full suite and in a separate shuffled run. The actual values below summarize what the assertions verified. The method timings come from the Maven Surefire XML reports.

| Test ID | Description | Expected Value | Actual Value | Result | Developer |
| --- | --- | --- | --- | --- | --- |
| [UT-01](../src/test/java/Model/QuestionServiceMalakTest.java#L52-L65) | Keep the difficulty filter and ID order for a null search. | Only EASY prompts, ordered by ID. | [Zulu, Alpha] | PASS | Malak Sabbah |
| [UT-02](../src/test/java/Model/QuestionServiceMalakTest.java#L67-L81) | Search choices for the literal pair %_. | One Symbols match, no Near miss. | [Symbols] once | PASS | Malak Sabbah |
| [UT-03](../src/test/java/Model/QuestionServiceMalakTest.java#L83-L97) | Count the whole bank when a filter finds nothing. | No matches. Totals of 2, 0, 1. | [] and EASY=2, MEDIUM=0, HARD=1 | PASS | Malak Sabbah |
| [UT-04](../src/test/java/Model/QuestionServiceMalakTest.java#L99-L114) | Keep a catalog snapshot read-only after insertion. | Original only, count 1. Reject both edits. | [Original], MEDIUM=1. Both edits threw UnsupportedOperationException. | PASS | Malak Sabbah |
| [UT-05](../src/test/java/Model/QuestionServiceMalakTest.java#L116-L128) | Reject a null question for an authorized caller. | NullPointerException and zero rows. | NullPointerException, “Question is required.”, 0 rows. | PASS | Malak Sabbah |
| [UT-06](../src/test/java/Model/QuestionServiceMalakTest.java#L130-L147) | Edit one of two identical questions by ID. | Keep both IDs. Replace only the second row. | 2 rows. First unchanged. Second HARD, Pick a number, [1, 2, 3, 4], index 3. | PASS | Malak Sabbah |
| [UT-07](../src/test/java/Model/QuestionServiceMalakTest.java#L149-L165) | Block deletion after logout. | AccessDenied and one unchanged row. | AccessDenied. Keep me retained its ID and all fields. | PASS | Malak Sabbah |
| [UT-08](../src/test/java/Model/QuestionServiceMalakTest.java#L167-L179) | Export an empty bank to a new TSV file. | Only the seven-column UTF-8 header with BOM and CRLF. | All 81 header bytes matched. No data rows. | PASS | Malak Sabbah |
| [UT-09](../src/test/java/Model/QuestionServiceMalakTest.java#L181-L197) | Protect the three SQLite companion paths. | IOException for each path. Create no files. | All 3 paths raised IOException with the expected message. No files created. | PASS | Malak Sabbah |
| [UT-10](../src/test/java/Model/QuestionServiceMalakTest.java#L199-L214) | Escape formula-like Unicode prefixes in TSV. | Prefix all five text cells with an apostrophe. | 2 lines. All 5 cells escaped. MEDIUM and index 2 preserved. | PASS | Malak Sabbah |

## Inputs and source locations | הסברים בעברית

Each method uses [the same setup](../src/test/java/Model/QuestionServiceMalakTest.java#L26-L50) with its own JUnit `@TempDir`, a new `bank.sqlite3` opened with `openWithoutDemo`, and a synthetic Super Admin session. Setup removes the bundled questions only from that new temporary file. Each test creates its own rows and export files. The default choices are Red, Blue, Green and Yellow. Correct choice indices run from 0 to 3. Tests use the IDs returned by `add`.

Each entry gives the lines in [QuestionServiceMalakTest.java](../src/test/java/Model/QuestionServiceMalakTest.java) and [QuestionService.java](../src/main/java/Model/QuestionService.java), followed by the selected and full-suite method times in seconds. [The helpers](../src/test/java/Model/QuestionServiceMalakTest.java#L216-L226) extract prompts and compare the ID, difficulty, prompt, four choices and correct index.

### UT-01 · `nullSearchKeepsDifficultyFilterAndIdOrder()`

Test lines [52–65](../src/test/java/Model/QuestionServiceMalakTest.java#L52-L65) · Service lines [29–49](../src/main/java/Model/QuestionService.java#L29-L49), [128–138](../src/main/java/Model/QuestionService.java#L128-L138) · 0.388 s selected / 0.39 s full

Insert Zulu (EASY), Bravo (HARD), Alpha (EASY) in that order. Call catalog(session, null, EASY).

<p dir="rtl" lang="he">בדקתי שכאשר אין מחרוזת חיפוש, הסינון לפי רמת הקושי עדיין פועל והשאלות מוצגות לפי סדר ההוספה.</p>

### UT-02 · `searchMatchesPercentAndUnderscoreLiterally()`

Test lines [67–81](../src/test/java/Model/QuestionServiceMalakTest.java#L67-L81) · Service lines [29–49](../src/main/java/Model/QuestionService.java#L29-L49), [140–142](../src/main/java/Model/QuestionService.java#L140-L142) · 0.428 s selected / 0.362 s full

Search for %_ across all levels. Symbols has A%_B and C%_D. Near miss has A%XB and C_D.

<p dir="rtl" lang="he">בדקתי שהחיפוש מתייחס לסימנים אחוז וקו תחתון כתווים רגילים. גם כששתי תשובות מתאימות, השאלה מופיעה פעם אחת.</p>

### UT-03 · `noMatchRetainsUnfilteredDifficultyCounts()`

Test lines [83–97](../src/test/java/Model/QuestionServiceMalakTest.java#L83-L97) · Service lines [29–49](../src/main/java/Model/QuestionService.java#L29-L49) · 0.92 s selected / 0.401 s full

Insert First and Second (EASY) and Third (HARD). Search for absent at EASY.

<p dir="rtl" lang="he">בדקתי שגם כשאין תוצאות חיפוש, הספירה כוללת את כל המאגר ומציגה אפס לרמה שאין בה שאלות.</p>

### UT-04 · `catalogRemainsReadOnlyAfterAnotherInsert()`

Test lines [99–114](../src/test/java/Model/QuestionServiceMalakTest.java#L99-L114) · Service lines [29–49](../src/main/java/Model/QuestionService.java#L29-L49), [166](../src/main/java/Model/QuestionService.java#L166) · 0.389 s selected / 0.375 s full

Read a catalog with Original. Add Later at the same level. Try to clear the old list and change its count.

<p dir="rtl" lang="he">בדקתי שהוספה חדשה לא משנה את תוצאות החיפוש הקודמות ושאי אפשר לערוך דרכן את הרשימה או את הספירה.</p>

### UT-05 · `addRejectsNullWithoutInserting()`

Test lines [116–128](../src/test/java/Model/QuestionServiceMalakTest.java#L116-L128) · Service lines [51–62](../src/main/java/Model/QuestionService.java#L51-L62) · 0.367 s selected / 0.347 s full

Call add(session, null) with a valid administrator session and an empty bank.

<p dir="rtl" lang="he">בדקתי שהשירות דוחה ניסיון להוסיף שאלה חסרה גם כאשר למשתמש יש הרשאה, ושהמאגר נשאר ריק.</p>

### UT-06 · `updateTargetsOnlyOneOfTwoIdenticalQuestions()`

Test lines [130–147](../src/test/java/Model/QuestionServiceMalakTest.java#L130-L147) · Service lines [64–77](../src/main/java/Model/QuestionService.java#L64-L77) · 0.388 s selected / 0.374 s full

Insert Pick a color twice (EASY, color choices, index 0). Update the second ID to Pick a number (HARD, choices 1–4, index 3).

<p dir="rtl" lang="he">בדקתי שכאשר יש שתי שאלות זהות, רק השאלה שנבחרה לפי המזהה שלה משתנה. גם האפשרויות והתשובה הנכונה נבדקות.</p>

### UT-07 · `deleteRejectsLoggedOutSessionAndKeepsRow()`

Test lines [149–165](../src/test/java/Model/QuestionServiceMalakTest.java#L149-L165) · Service lines [79–88](../src/main/java/Model/QuestionService.java#L79-L88) · 0.678 s selected / 0.667 s full

Add Keep me (HARD, index 3), log out, then delete with the old session. Sign in again to check the row.

<p dir="rtl" lang="he">בדקתי שאחרי התנתקות אי אפשר למחוק שאלה בעזרת ההתחברות הקודמת. התחברתי מחדש כדי לוודא שהיא נשמרה.</p>

### UT-08 · `emptyBankExportsOnlyTheCompleteHeader()`

Test lines [167–179](../src/test/java/Model/QuestionServiceMalakTest.java#L167-L179) · Service lines [90–126](../src/main/java/Model/QuestionService.java#L90-L126) · 0.378 s selected / 0.351 s full

Call exportTsv(session, empty.tsv, false) with no questions. Compare every byte of the file.

<p dir="rtl" lang="he">בדקתי שייצוא מאגר ריק יוצר קובץ עם כותרת תקינה בלבד, כולל סימן הקידוד וסיום השורה.</p>

### UT-09 · `exportRejectsSqliteSidecarPaths()`

Test lines [181–197](../src/test/java/Model/QuestionServiceMalakTest.java#L181-L197) · Service lines [90–103](../src/main/java/Model/QuestionService.java#L90-L103) · 0.358 s selected / 0.387 s full

With overwrite enabled, export to bank.sqlite3-journal, bank.sqlite3-wal and bank.sqlite3-shm. Each exception must say “Choose a destination outside the database files.”

<p dir="rtl" lang="he">בדקתי שאי אפשר לייצא שאלות לקובצי העזר של מסד הנתונים גם כשמותר להחליף קובץ קיים.</p>

### UT-10 · `exportEscapesFullWidthFormulaPrefixesAndBom()`

Test lines [199–214](../src/test/java/Model/QuestionServiceMalakTest.java#L199-L214) · Service lines [90–126](../src/main/java/Model/QuestionService.java#L90-L126), [150–162](../src/main/java/Model/QuestionService.java#L150-L162) · 0.367 s selected / 0.358 s full

Export a MEDIUM question with prompt ＝2+3, choices ＋7, －8, ＠SUM and U+FEFF followed by note, and correct index 2.

<p dir="rtl" lang="he">בדקתי שהייצוא מוסיף גרש לפני סימנים מיוחדים בתחילת השאלה והתשובות, כדי שגיליון אלקטרוני יקרא אותם כטקסט.</p>

## Existing coverage and gaps

The original [QuestionServiceTest.java](../src/test/java/Model/QuestionServiceTest.java) has six tests. They cover seed integrity and deletion (39–60), schema migration (62–84), ordinary CRUD and search (86–108), invalid question construction and unauthenticated mutations (110–128), TSV quoting, overwrite and database protection (130–147), and the game's use of edited questions (149–170). Those tests are unchanged.

- `catalog` checks the session, treats null search as empty, trims and ignores case, and searches prompts and choices by literal substring. It counts all rows before applying the filters. UT-01–UT-04 cover ordering, literal symbols, empty matches, zero totals and read-only snapshots.
- `add`, `update` and `delete` require administrator access. Null question objects are rejected on insertion and update. Missing IDs on update or deletion raise `IllegalArgumentException`. [Question.java](../src/main/java/Model/Question.java#L13-L24) validates difficulty, nonblank prompt, four distinct nonblank choices and the index range. UT-05–UT-07 target service behavior for null insertion, duplicate content and a revoked session.
- `exportTsv` requires administrator access, protects the database and its companion files, and escapes formula-like cells. UT-08–UT-10 cover an empty export, the three companion paths and Unicode prefixes.

## Maven verification

Windows 11 · JDK 19.0.1 · Java release 17 · Maven 3.9.11 · JUnit Jupiter 5.11.4 · Surefire 3.5.2

- Selected class — **10 passed**, 0 failures, 0 errors, 0 skipped. Surefire took 4.704 s. Maven reported BUILD SUCCESS in 13.762 s.
- Complete suite — **330 passed**, 0 failures, 0 errors, 0 skipped, including all ten new tests and all six original tests. Maven reported BUILD SUCCESS in 1 min 21 s.
- Shuffled class — **10 passed**, 0 failures, 0 errors, 0 skipped. With seed 3, JUnit ran UT-07, UT-06, UT-02, UT-04, UT-01, UT-10, UT-09, UT-03, UT-05 and UT-08. Maven reported BUILD SUCCESS in 7.561 s.
- Swing tests ran with headless mode disabled. Each invocation overrode the project test database path with a different location under `target/malak-unit-tests`. The history warnings came from existing tests that supply an invalid CSV header.

To repeat the runs from the project root in PowerShell with the installed dependencies cached, use the following commands.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-19'
$maven = 'C:\Users\USER\tools\apache-maven-3.9.11\bin\mvn.cmd'
$common = @('--batch-mode', '--offline', "-Dmaven.repo.local=$env:USERPROFILE\.m2\repository", '-Djava.awt.headless=false')
& $maven @common "-Dludo.database=target/malak-unit-tests/$([guid]::NewGuid())/ludo.sqlite3" '-Dtest=Model.QuestionServiceMalakTest' test
& $maven @common "-Dludo.database=target/malak-unit-tests/$([guid]::NewGuid())/ludo.sqlite3" test
& $maven @common "-Dludo.database=target/malak-unit-tests/$([guid]::NewGuid())/ludo.sqlite3" '-Dtest=Model.QuestionServiceMalakTest' '-Djunit.jupiter.testmethod.order.default=org.junit.jupiter.api.MethodOrderer$Random' '-Djunit.jupiter.execution.order.random.seed=3' test
```
