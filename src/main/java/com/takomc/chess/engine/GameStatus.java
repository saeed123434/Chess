package com.takomc.chess.engine;

public enum GameStatus {
    IN_PROGRESS(false, false, "In Progress"),
    CHECK(false, false, "Check!"),
    CHECKMATE_WHITE_WINS(true, false, "Checkmate — White Wins"),
    CHECKMATE_BLACK_WINS(true, false, "Checkmate — Black Wins"),
    STALEMATE(true, true, "Stalemate"),
    DRAW_FIFTY_MOVE(true, true, "Draw (50-Move Rule)"),
    DRAW_INSUFFICIENT_MATERIAL(true, true, "Draw (Insufficient Material)"),
    DRAW_REPETITION(true, true, "Draw (Threefold Repetition)");

    private final boolean gameOver;
    private final boolean draw;
    private final String label;

    GameStatus(boolean gameOver, boolean draw, String label) {
        this.gameOver = gameOver;
        this.draw = draw;
        this.label = label;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public boolean isDraw() {
        return draw;
    }

    public String getLabel() {
        return label;
    }

    public PieceColor getWinner() {
        return switch (this) {
            case CHECKMATE_WHITE_WINS -> PieceColor.WHITE;
            case CHECKMATE_BLACK_WINS -> PieceColor.BLACK;
            default -> null;
        };
    }
}
