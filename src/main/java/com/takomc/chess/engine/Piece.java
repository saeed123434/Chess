package com.takomc.chess.engine;

public enum Piece {
    WHITE_PAWN(PieceColor.WHITE, PieceType.PAWN, 'P', '♙'),
    WHITE_KNIGHT(PieceColor.WHITE, PieceType.KNIGHT, 'N', '♘'),
    WHITE_BISHOP(PieceColor.WHITE, PieceType.BISHOP, 'B', '♗'),
    WHITE_ROOK(PieceColor.WHITE, PieceType.ROOK, 'R', '♖'),
    WHITE_QUEEN(PieceColor.WHITE, PieceType.QUEEN, 'Q', '♕'),
    WHITE_KING(PieceColor.WHITE, PieceType.KING, 'K', '♔'),

    BLACK_PAWN(PieceColor.BLACK, PieceType.PAWN, 'p', '♟'),
    BLACK_KNIGHT(PieceColor.BLACK, PieceType.KNIGHT, 'n', '♞'),
    BLACK_BISHOP(PieceColor.BLACK, PieceType.BISHOP, 'b', '♝'),
    BLACK_ROOK(PieceColor.BLACK, PieceType.ROOK, 'r', '♜'),
    BLACK_QUEEN(PieceColor.BLACK, PieceType.QUEEN, 'q', '♛'),
    BLACK_KING(PieceColor.BLACK, PieceType.KING, 'k', '♚');

    private final PieceColor color;
    private final PieceType type;
    private final char fenChar;
    private final char unicode;

    Piece(PieceColor color, PieceType type, char fenChar, char unicode) {
        this.color = color;
        this.type = type;
        this.fenChar = fenChar;
        this.unicode = unicode;
    }

    public PieceColor color() {
        return color;
    }

    public PieceType type() {
        return type;
    }

    public char fenChar() {
        return fenChar;
    }

    public char unicode() {
        return unicode;
    }

    public static Piece of(PieceColor color, PieceType type) {
        return switch (color) {
            case WHITE -> switch (type) {
                case PAWN -> WHITE_PAWN;
                case KNIGHT -> WHITE_KNIGHT;
                case BISHOP -> WHITE_BISHOP;
                case ROOK -> WHITE_ROOK;
                case QUEEN -> WHITE_QUEEN;
                case KING -> WHITE_KING;
            };
            case BLACK -> switch (type) {
                case PAWN -> BLACK_PAWN;
                case KNIGHT -> BLACK_KNIGHT;
                case BISHOP -> BLACK_BISHOP;
                case ROOK -> BLACK_ROOK;
                case QUEEN -> BLACK_QUEEN;
                case KING -> BLACK_KING;
            };
        };
    }

    public static Piece fromFenChar(char c) {
        return switch (c) {
            case 'P' -> WHITE_PAWN;
            case 'N' -> WHITE_KNIGHT;
            case 'B' -> WHITE_BISHOP;
            case 'R' -> WHITE_ROOK;
            case 'Q' -> WHITE_QUEEN;
            case 'K' -> WHITE_KING;
            case 'p' -> BLACK_PAWN;
            case 'n' -> BLACK_KNIGHT;
            case 'b' -> BLACK_BISHOP;
            case 'r' -> BLACK_ROOK;
            case 'q' -> BLACK_QUEEN;
            case 'k' -> BLACK_KING;
            default -> throw new IllegalArgumentException("Invalid FEN piece char: " + c);
        };
    }
}
