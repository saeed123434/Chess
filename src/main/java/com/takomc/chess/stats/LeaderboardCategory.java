package com.takomc.chess.stats;

public enum LeaderboardCategory {
    ELO("Top Elo", "elo DESC, wins DESC"),
    BEST_STREAK("Top Win Streaks", "best_streak DESC, elo DESC"),
    WINS("Most Wins", "wins DESC, elo DESC");

    private final String title;
    private final String orderBySql;

    LeaderboardCategory(String title, String orderBySql) {
        this.title = title;
        this.orderBySql = orderBySql;
    }

    public String getTitle() {
        return title;
    }

    public String getOrderBySql() {
        return orderBySql;
    }

    public LeaderboardCategory next() {
        return switch (this) {
            case ELO -> BEST_STREAK;
            case BEST_STREAK -> WINS;
            case WINS -> ELO;
        };
    }
}
