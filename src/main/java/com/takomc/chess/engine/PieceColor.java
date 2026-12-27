package com.takomc.chess.engine;

public enum PieceColor {
    WHITE,
    BLACK;

    public PieceColor opposite() {
        return this == WHITE ? BLACK : WHITE;
    }

    public String displayName() {
        return this == WHITE ? "White" : "Black";
    }
}
