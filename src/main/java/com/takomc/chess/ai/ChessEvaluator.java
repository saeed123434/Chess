package com.takomc.chess.ai;

import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;

public final class ChessEvaluator {

    // Piece-Square Tables from White's perspective (index 0 = a8, index 63 = h1)
    private static final int[] PAWN_PST = {
             0,  0,  0,  0,  0,  0,  0,  0,
            50, 50, 50, 50, 50, 50, 50, 50,
            10, 10, 20, 30, 30, 20, 10, 10,
             5,  5, 10, 25, 25, 10,  5,  5,
             0,  0,  0, 20, 20,  0,  0,  0,
             5, -5,-10,  0,  0,-10, -5,  5,
             5, 10, 10,-20,-20, 10, 10,  5,
             0,  0,  0,  0,  0,  0,  0,  0
    };

    private static final int[] KNIGHT_PST = {
            -50,-40,-30,-30,-30,-30,-40,-50,
            -40,-20,  0,  0,  0,  0,-20,-40,
            -30,  0, 10, 15, 15, 10,  0,-30,
            -30,  5, 15, 20, 20, 15,  5,-30,
            -30,  0, 15, 20, 20, 15,  0,-30,
            -30,  5, 10, 15, 15, 10,  5,-30,
            -40,-20,  0,  5,  5,  0,-20,-40,
            -50,-40,-30,-30,-30,-30,-40,-50
    };

    private static final int[] BISHOP_PST = {
            -20,-10,-10,-10,-10,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5, 10, 10,  5,  0,-10,
            -10,  5,  5, 10, 10,  5,  5,-10,
            -10,  0, 10, 10, 10, 10,  0,-10,
            -10, 10, 10, 10, 10, 10, 10,-10,
            -10,  5,  0,  0,  0,  0,  5,-10,
            -20,-10,-10,-10,-10,-10,-10,-20
    };

    private static final int[] ROOK_PST = {
              0,  0,  0,  0,  0,  0,  0,  0,
              5, 10, 10, 10, 10, 10, 10,  5,
             -5,  0,  0,  0,  0,  0,  0, -5,
             -5,  0,  0,  0,  0,  0,  0, -5,
             -5,  0,  0,  0,  0,  0,  0, -5,
             -5,  0,  0,  0,  0,  0,  0, -5,
             -5,  0,  0,  0,  0,  0,  0, -5,
              0,  0,  0,  5,  5,  0,  0,  0
    };

    private static final int[] QUEEN_PST = {
            -20,-10,-10, -5, -5,-10,-10,-20,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -10,  0,  5,  5,  5,  5,  0,-10,
             -5,  0,  5,  5,  5,  5,  0, -5,
              0,  0,  5,  5,  5,  5,  0, -5,
            -10,  5,  5,  5,  5,  5,  0,-10,
            -10,  0,  5,  0,  0,  0,  0,-10,
            -20,-10,-10, -5, -5,-10,-10,-20
    };

    private static final int[] KING_MID_PST = {
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -20,-30,-30,-40,-40,-30,-30,-20,
            -10,-20,-20,-20,-20,-20,-20,-10,
             20, 20,  0,  0,  0,  0, 20, 20,
             20, 30, 10,  0,  0, 10, 30, 20
    };

    private static final int[] KING_END_PST = {
            -50,-40,-30,-20,-20,-30,-40,-50,
            -30,-20,-10,  0,  0,-10,-20,-30,
            -30,-10, 20, 30, 30, 20,-10,-30,
            -30,-10, 30, 40, 40, 30,-10,-30,
            -30,-10, 30, 40, 40, 30,-10,-30,
            -30,-10, 20, 30, 30, 20,-10,-30,
            -30,-30,  0,  0,  0,  0,-30,-30,
            -50,-30,-30,-30,-30,-30,-30,-50
    };

    private ChessEvaluator() {
    }

    /**
     * Evaluates the position in centipawns from the side-to-move's perspective.
     */
    public static int evaluate(ChessBoard board) {
        int whiteMaterial = 0;
        int blackMaterial = 0;
        int whiteBishops = 0;
        int blackBishops = 0;

        for (int sq = 0; sq < 64; sq++) {
            Piece p = board.get(sq);
            if (p == null || p.type() == PieceType.KING) continue;
            if (p.color() == PieceColor.WHITE) {
                whiteMaterial += p.type().getValue();
                if (p.type() == PieceType.BISHOP) whiteBishops++;
            } else {
                blackMaterial += p.type().getValue();
                if (p.type() == PieceType.BISHOP) blackBishops++;
            }
        }

        boolean endgame = (whiteMaterial + blackMaterial) <= 2600;
        int whiteScore = whiteMaterial + (whiteBishops >= 2 ? 30 : 0);
        int blackScore = blackMaterial + (blackBishops >= 2 ? 30 : 0);

        for (int sq = 0; sq < 64; sq++) {
            Piece p = board.get(sq);
            if (p == null) continue;
            int idx = p.color() == PieceColor.WHITE ? sq : mirrorVertical(sq);
            int pst = getPstValue(p.type(), idx, endgame);
            if (p.color() == PieceColor.WHITE) {
                whiteScore += pst;
            } else {
                blackScore += pst;
            }
        }

        int raw = whiteScore - blackScore;
        return board.getSideToMove() == PieceColor.WHITE ? raw : -raw;
    }

    private static int mirrorVertical(int sq) {
        int row = sq / 8;
        int col = sq % 8;
        return (7 - row) * 8 + col;
    }

    private static int getPstValue(PieceType type, int idx, boolean endgame) {
        return switch (type) {
            case PAWN -> PAWN_PST[idx];
            case KNIGHT -> KNIGHT_PST[idx];
            case BISHOP -> BISHOP_PST[idx];
            case ROOK -> ROOK_PST[idx];
            case QUEEN -> QUEEN_PST[idx];
            case KING -> endgame ? KING_END_PST[idx] : KING_MID_PST[idx];
        };
    }
}
