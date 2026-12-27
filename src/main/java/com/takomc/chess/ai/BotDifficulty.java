package com.takomc.chess.ai;

public enum BotDifficulty {
    EASY("Easy", 600, 1, 0.35, 180, false, "<#22C55E>"),
    MEDIUM("Medium", 1000, 2, 0.12, 45, false, "<#FACC15>"),
    HARD("Hard", 1400, 3, 0.0, 10, true, "<#F97316>"),
    MASTER("Master", 1800, 4, 0.0, 0, true, "<#EF4444>");

    private final String displayName;
    private final int elo;
    private final int searchDepth;
    private final double blunderChance;
    private final int noiseCentipawns;
    private final boolean useQuiescence;
    private final String colorTag;

    BotDifficulty(
            String displayName,
            int elo,
            int searchDepth,
            double blunderChance,
            int noiseCentipawns,
            boolean useQuiescence,
            String colorTag
    ) {
        this.displayName = displayName;
        this.elo = elo;
        this.searchDepth = searchDepth;
        this.blunderChance = blunderChance;
        this.noiseCentipawns = noiseCentipawns;
        this.useQuiescence = useQuiescence;
        this.colorTag = colorTag;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getElo() {
        return elo;
    }

    public int getSearchDepth() {
        return searchDepth;
    }

    public double getBlunderChance() {
        return blunderChance;
    }

    public int getNoiseCentipawns() {
        return noiseCentipawns;
    }

    public boolean useQuiescence() {
        return useQuiescence;
    }

    public String getColorTag() {
        return colorTag;
    }
}
