package Model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameHistoryCsvStoreTest {
    private static final String HEADER = "gameID,difficulty,timestamp(DD/MM/YYYY; HH:MM:SS),"
            + "1st_place_name,2nd_place_name,3rd_place_name,4rd_place_name,game_duration(HH:MM:SS)";
    private static final LocalDateTime FINISHED_AT = LocalDateTime.of(2026, 10, 19, 12, 1);

    @TempDir Path directory;

    @Test
    void missingFileLoadsAsEmptyHistory() throws IOException {
        assertTrue(store().load().isEmpty());
        assertFalse(Files.exists(file()));
    }

    @Test
    void firstSaveCreatesTheOfficialHeaderAndOneRecord() throws IOException {
        store().save(entry(1, "Mor", "Noy"));

        assertEquals(List.of(HEADER, "1,hard,19/10/2026;12:01:00,Mor,Noy,,,01:05:04"),
                Files.readAllLines(file()));
    }

    @Test
    void twoPlayersLeaveThirdAndFourthPlaceEmpty() throws IOException {
        GameHistoryEntry result = entry(2, "Noy", "Mor");
        store().save(result);

        assertEquals(List.of(result), store().load());
        assertTrue(Files.readAllLines(file()).get(1).endsWith(",Noy,Mor,,,01:05:04"));
    }

    @Test
    void threePlayersLeaveFourthPlaceEmpty() throws IOException {
        GameHistoryEntry result = entry(3, "Noy", "Mor", "Safa");
        store().save(result);

        assertEquals(List.of(result), store().load());
        assertTrue(Files.readAllLines(file()).get(1).endsWith(",Noy,Mor,Safa,,01:05:04"));
    }

    @Test
    void fourPlayersReloadInFinishingOrder() throws IOException {
        GameHistoryEntry result = entry(4, "Muhammed", "Safa", "Noy", "Mor");
        store().save(result);

        assertEquals(List.of(result), store().load());
    }

    @Test
    void writesDifficultyTimestampAndDurationInOfficialFormat() throws IOException {
        LocalDateTime finish = LocalDateTime.of(2026, 12, 20, 23, 59, 7);
        store().save(new GameHistoryEntry(9, Difficulty.MEDIUM, finish, List.of("Safa", "Mor"), 7_208));

        assertEquals("9,medium,20/12/2026;23:59:07,Safa,Mor,,,02:00:08",
                Files.readAllLines(file()).get(1));
    }

    @Test
    void namesWithHebrewCommasQuotesAndLineBreaksRoundTrip() throws IOException {
        GameHistoryEntry result = entry(5, "תריזא", "Noy, Jr.", "Safa \"Ace\"", "First\nLast");
        store().save(result);

        assertTrue(Files.readString(file()).contains("\"Noy, Jr.\",\"Safa \"\"Ace\"\"\""));
        assertEquals(List.of(result), store().load());
    }

    @Test
    void savingIdenticalResultTwiceKeepsOneRecord() throws IOException {
        GameHistoryEntry result = entry(6, "Mor", "Noy");
        store().save(result);
        byte[] original = Files.readAllBytes(file());
        store().save(result);

        assertArrayEquals(original, Files.readAllBytes(file()));
        assertEquals(List.of(result), store().load());
    }

    @Test
    void differentIdsKeepOtherwiseIdenticalGames() throws IOException {
        GameHistoryEntry first = entry(7, "Mor", "Noy");
        GameHistoryEntry second = entry(8, "Mor", "Noy");
        store().save(first);
        store().save(second);

        assertEquals(List.of(first, second), store().load());
    }

    @Test
    void assignsNewIdsAfterExistingGamesAcrossStoreInstances() throws IOException {
        store().save(entry(4, "Mor", "Noy"));
        store().saveCompletedGame(Difficulty.HARD, FINISHED_AT, List.of("Mor", "Noy"), 3_904);
        store().saveCompletedGame(Difficulty.HARD, FINISHED_AT, List.of("Mor", "Noy"), 3_904);

        assertEquals(List.of(entry(4, "Mor", "Noy"), entry(5, "Mor", "Noy"), entry(6, "Mor", "Noy")),
                store().load());
    }

    @Test
    void unexpectedHeaderRejectsSaveWithoutChangingFile() throws IOException {
        Files.writeString(file(), "gameID,unexpected\n1,original\n");
        byte[] original = Files.readAllBytes(file());

        assertThrows(IOException.class, () -> store().save(entry(1, "Mor", "Noy")));
        assertArrayEquals(original, Files.readAllBytes(file()));
    }

    @Test
    void existingIdWithDifferentResultRejectsSaveWithoutChangingFile() throws IOException {
        GameHistoryEntry originalResult = entry(1, "Mor", "Noy");
        store().save(originalResult);
        byte[] original = Files.readAllBytes(file());

        assertThrows(IOException.class, () -> store().save(entry(1, "Noy", "Mor")));
        assertArrayEquals(original, Files.readAllBytes(file()));
        assertEquals(List.of(originalResult), store().load());
    }

    @Test
    void readsOfficialSampleIncludingTrailingTimestampSpace() throws IOException {
        Files.writeString(file(), HEADER + "\r\n"
                + "1,hard,19/10/2026;12:01:00 ,Mor,Noy,Safa,Muhammed,01:05:04\r\n");

        assertEquals(List.of(entry(1, "Mor", "Noy", "Safa", "Muhammed")), store().load());
    }

    private GameHistoryCsvStore store() {
        return new GameHistoryCsvStore(file());
    }

    private Path file() {
        return directory.resolve("game-history.csv");
    }

    private static GameHistoryEntry entry(long id, String... rankings) {
        return new GameHistoryEntry(id, Difficulty.HARD, FINISHED_AT, List.of(rankings), 3_904);
    }
}
