package com.takomc.chess.engine;

public record Move(
        int from,
        int to,
        PieceType promotion,
        boolean castleKingside,
        boolean castleQueenside,
        boolean enPassant
) {
    public static Move normal(int from, int to) {
        return new Move(from, to, null, false, false, false);
    }

    public static Move promotion(int from, int to, PieceType promotion) {
        return new Move(from, to, promotion, false, false, false);
    }

    public static Move castleKingside(int from, int to) {
        return new Move(from, to, null, true, false, false);
    }

    public static Move castleQueenside(int from, int to) {
        return new Move(from, to, null, false, true, false);
    }

    public static Move enPassant(int from, int to) {
        return new Move(from, to, null, false, false, true);
    }

    public boolean isCastle() {
        return castleKingside || castleQueenside;
    }

    public boolean isPromotion() {
        return promotion != null;
    }

    public static String squareName(int sq) {
        if (sq < 0 || sq >= 64) {
            return "-";
        }
        int row = sq / 8;
        int col = sq % 8;
        char file = (char) ('a' + col);
        char rank = (char) ('8' - row);
        return "" + file + rank;
    }

    public static int parseSquare(String name) {
        if (name == null || name.length() != 2) {
            throw new IllegalArgumentException("Invalid square name: " + name);
        }
        char file = Character.toLowerCase(name.charAt(0));
        char rank = name.charAt(1);
        if (file < 'a' || file > 'h' || rank < '1' || rank > '8') {
            throw new IllegalArgumentException("Invalid square name: " + name);
        }
        int col = file - 'a';
        int row = '8' - rank;
        return row * 8 + col;
    }

    public String toUci() {
        String base = squareName(from) + squareName(to);
        return promotion == null ? base : base + promotion.getUciPromoChar();
    }

    public String toDisplay() {
        if (castleKingside) {
            return "O-O";
        }
        if (castleQueenside) {
            return "O-O-O";
        }
        String base = squareName(from) + " -> " + squareName(to);
        if (promotion != null) {
            return base + "=" + promotion.getSanLetter();
        }
        if (enPassant) {
            return base + " e.p.";
        }
        return base;
    }
}
