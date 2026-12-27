package com.takomc.chess.engine;

public enum PieceType {
    PAWN(100, "Pawn", 'P', '♟'),
    KNIGHT(320, "Knight", 'N', '♞'),
    BISHOP(330, "Bishop", 'B', '♝'),
    ROOK(500, "Rook", 'R', '♜'),
    QUEEN(900, "Queen", 'Q', '♛'),
    KING(20000, "King", 'K', '♚');

    private final int value;
    private final String displayName;
    private final char sanLetter;
    private final char symbol;

    PieceType(int value, String displayName, char sanLetter, char symbol) {
        this.value = value;
        this.displayName = displayName;
        this.sanLetter = sanLetter;
        this.symbol = symbol;
    }

    public int getValue() {
        return value;
    }

    public String getDisplayName() {
        return displayName;
    }

    public char getSanLetter() {
        return sanLetter;
    }

    public char getSymbol() {
        return symbol;
    }

    public char getUciPromoChar() {
        return Character.toLowerCase(sanLetter);
    }
}
