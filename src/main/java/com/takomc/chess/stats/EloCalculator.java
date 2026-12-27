package com.takomc.chess.stats;

public final class EloCalculator {

    private EloCalculator() {
    }

    /**
     * Standard Elo rating change: round(K * (score - expected)).
     *
     * @param playerElo   player's current rating
     * @param opponentElo opponent's current rating
     * @param score       1.0 for win, 0.5 for draw, 0.0 for loss
     * @param kFactor     K-factor (default 32)
     * @return integer Elo delta
     */
    public static int calculateDelta(int playerElo, int opponentElo, double score, int kFactor) {
        double expected = 1.0 / (1.0 + Math.pow(10.0, (opponentElo - playerElo) / 400.0));
        return (int) Math.round(kFactor * (score - expected));
    }

    public static int applyDelta(int currentElo, int delta, int minElo) {
        return Math.max(minElo, currentElo + delta);
    }
}
