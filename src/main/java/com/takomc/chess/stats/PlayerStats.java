package com.takomc.chess.stats;

import java.util.UUID;

public final class PlayerStats {

    private final UUID uuid;
    private String username;
    private int elo;
    private int wins;
    private int losses;
    private int draws;
    private int botWins;
    private int currentStreak;
    private int bestStreak;

    public PlayerStats(
            UUID uuid,
            String username,
            int elo,
            int wins,
            int losses,
            int draws,
            int botWins,
            int currentStreak,
            int bestStreak
    ) {
        this.uuid = uuid;
        this.username = username == null ? "Unknown" : username;
        this.elo = elo;
        this.wins = wins;
        this.losses = losses;
        this.draws = draws;
        this.botWins = botWins;
        this.currentStreak = currentStreak;
        this.bestStreak = bestStreak;
    }

    public static PlayerStats fresh(UUID uuid, String username, int startingElo) {
        return new PlayerStats(uuid, username, startingElo, 0, 0, 0, 0, 0, 0);
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        if (username != null && !username.isBlank()) {
            this.username = username;
        }
    }

    public int getElo() {
        return elo;
    }

    public void setElo(int elo) {
        this.elo = elo;
    }

    public int getWins() {
        return wins;
    }

    public int getLosses() {
        return losses;
    }

    public int getDraws() {
        return draws;
    }

    public int getBotWins() {
        return botWins;
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public int getBestStreak() {
        return bestStreak;
    }

    public void recordWin(int newElo) {
        this.elo = newElo;
        this.wins++;
        this.currentStreak++;
        if (this.currentStreak > this.bestStreak) {
            this.bestStreak = this.currentStreak;
        }
    }

    public void recordLoss(int newElo) {
        this.elo = newElo;
        this.losses++;
        this.currentStreak = 0;
    }

    public void recordDraw(int newElo) {
        this.elo = newElo;
        this.draws++;
    }

    public void incrementBotWins() {
        this.botWins++;
    }

    public int getTotalGames() {
        return wins + losses + draws;
    }

    public double getWinRatePercent() {
        int total = getTotalGames();
        return total == 0 ? 0.0 : (wins * 100.0) / total;
    }

    public PlayerStats copy() {
        return new PlayerStats(uuid, username, elo, wins, losses, draws, botWins, currentStreak, bestStreak);
    }
}
