package com.takomc.chess;

import com.takomc.chess.stats.EloCalculator;
import com.takomc.chess.stats.LeaderboardCategory;
import com.takomc.chess.stats.PlayerStats;
import com.takomc.chess.stats.StatsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class EloAndStatsTest {

    @Test
    void standardEloFormulaWithK32() {
        assertEquals(16, EloCalculator.calculateDelta(1000, 1000, 1.0, 32));
        assertEquals(-16, EloCalculator.calculateDelta(1000, 1000, 0.0, 32));
        assertEquals(0, EloCalculator.calculateDelta(1000, 1000, 0.5, 32));

        // Upset win (1000 beats 1400) yields large gain; expected win yields small gain
        int upsetGain = EloCalculator.calculateDelta(1000, 1400, 1.0, 32);
        int expectedGain = EloCalculator.calculateDelta(1400, 1000, 1.0, 32);
        assertTrue(upsetGain >= 28, "Expected upset gain >= 28, got " + upsetGain);
        assertTrue(expectedGain <= 4, "Expected favorite gain <= 4, got " + expectedGain);

        // Floor clamp
        assertEquals(100, EloCalculator.applyDelta(105, -20, 100));
    }

    @Test
    void streaksIncrementUpdateBestAndResetOnLoss() {
        PlayerStats s = PlayerStats.fresh(UUID.randomUUID(), "Alice", 1000);
        s.recordWin(1016);
        s.recordWin(1032);
        s.recordWin(1048);
        assertEquals(3, s.getCurrentStreak());
        assertEquals(3, s.getBestStreak());
        assertEquals(3, s.getWins());

        // Draw keeps current streak intact
        s.recordDraw(1048);
        assertEquals(3, s.getCurrentStreak());
        assertEquals(1, s.getDraws());

        // Loss resets current streak to 0 while keeping best streak
        s.recordLoss(1032);
        assertEquals(0, s.getCurrentStreak());
        assertEquals(3, s.getBestStreak());
        assertEquals(1, s.getLosses());
    }

    @Test
    void sqliteRepositoryPersistsAndRanksAllLeaderboardCategories(@TempDir Path tempDir) throws Exception {
        File dbFile = tempDir.resolve("data.db").toFile();
        StatsRepository repo = new StatsRepository(dbFile, 1000, Logger.getLogger("ChessTest"));
        try {
            UUID aliceId = UUID.randomUUID();
            UUID bobId = UUID.randomUUID();
            UUID carolId = UUID.randomUUID();

            // Alice: highest Elo (1450), 5 wins, best streak 2
            PlayerStats alice = new PlayerStats(aliceId, "Alice", 1450, 5, 1, 0, 2, 2, 2);
            // Bob: highest Best Streak (9), Elo 1200, 9 wins
            PlayerStats bob = new PlayerStats(bobId, "Bob", 1200, 9, 4, 1, 0, 1, 9);
            // Carol: most Wins (15), Elo 1150, best streak 4
            PlayerStats carol = new PlayerStats(carolId, "Carol", 1150, 15, 10, 2, 5, 0, 4);

            repo.saveAsync(alice).get(5, TimeUnit.SECONDS);
            repo.saveAsync(bob).get(5, TimeUnit.SECONDS);
            repo.saveAsync(carol).get(5, TimeUnit.SECONDS);

            // Verify reload from SQLite
            PlayerStats loadedAlice = repo.loadOrCreateAsync(aliceId, "Alice").get(5, TimeUnit.SECONDS);
            assertEquals(1450, loadedAlice.getElo());
            assertEquals(5, loadedAlice.getWins());
            assertEquals(2, loadedAlice.getBotWins());

            // Verify Top Elo ordering: Alice -> Bob -> Carol
            List<PlayerStats> byElo = repo.fetchTopAsync(LeaderboardCategory.ELO, 10).get(5, TimeUnit.SECONDS);
            assertEquals(3, byElo.size());
            assertEquals("Alice", byElo.get(0).getUsername());
            assertEquals("Bob", byElo.get(1).getUsername());
            assertEquals("Carol", byElo.get(2).getUsername());

            // Verify Top Win Streaks ordering: Bob (9) -> Carol (4) -> Alice (2)
            List<PlayerStats> byStreak = repo.fetchTopAsync(LeaderboardCategory.BEST_STREAK, 10).get(5, TimeUnit.SECONDS);
            assertEquals("Bob", byStreak.get(0).getUsername());
            assertEquals("Carol", byStreak.get(1).getUsername());
            assertEquals("Alice", byStreak.get(2).getUsername());

            // Verify Most Wins ordering: Carol (15) -> Bob (9) -> Alice (5)
            List<PlayerStats> byWins = repo.fetchTopAsync(LeaderboardCategory.WINS, 10).get(5, TimeUnit.SECONDS);
            assertEquals("Carol", byWins.get(0).getUsername());
            assertEquals("Bob", byWins.get(1).getUsername());
            assertEquals("Alice", byWins.get(2).getUsername());
        } finally {
            repo.shutdown();
        }
        assertTrue(dbFile.exists(), "SQLite data.db should exist");
    }
}
