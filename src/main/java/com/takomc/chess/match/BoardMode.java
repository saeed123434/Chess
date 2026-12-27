package com.takomc.chess.match;

public enum BoardMode {
    TABLETOP_3D("3D Tabletop"),
    GUI_2D("2D Chest GUI");

    private final String displayName;

    BoardMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BoardMode toggle() {
        return this == TABLETOP_3D ? GUI_2D : TABLETOP_3D;
    }

    public static BoardMode fromConfig(String raw) {
        if (raw == null) return TABLETOP_3D;
        return switch (raw.trim().toLowerCase()) {
            case "gui", "2d", "gui_2d", "chest" -> GUI_2D;
            default -> TABLETOP_3D;
        };
    }
}
