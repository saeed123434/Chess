package com.takomc.chess.engine;

import java.util.ArrayList;
import java.util.List;

public final class MoveGenerator {

    private static final int[][] KNIGHT_OFFSETS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };

    private static final int[][] KING_OFFSETS = {
            {-1, -1}, {-1, 0}, {-1, 1},
            {0, -1},           {0, 1},
            {1, -1},  {1, 0},  {1, 1}
    };

    private static final int[][] ORTHO_DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final int[][] DIAG_DIRS = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
    private static final PieceType[] PROMO_TYPES = {
            PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT
    };

    private MoveGenerator() {
    }

    public static boolean isSquareAttacked(ChessBoard board, int sq, PieceColor byColor) {
        int row = sq / 8;
        int col = sq % 8;

        // Pawn attacks: a White pawn attacks up-left/up-right (from row+1), Black attacks down-left/down-right (from row-1)
        int pawnSrcRow = byColor == PieceColor.WHITE ? row + 1 : row - 1;
        if (pawnSrcRow >= 0 && pawnSrcRow < 8) {
            Piece enemyPawn = Piece.of(byColor, PieceType.PAWN);
            if (col > 0 && board.get(pawnSrcRow * 8 + (col - 1)) == enemyPawn) return true;
            if (col < 7 && board.get(pawnSrcRow * 8 + (col + 1)) == enemyPawn) return true;
        }

        // Knight attacks
        Piece enemyKnight = Piece.of(byColor, PieceType.KNIGHT);
        for (int[] off : KNIGHT_OFFSETS) {
            int r = row + off[0];
            int c = col + off[1];
            if (r >= 0 && r < 8 && c >= 0 && c < 8 && board.get(r * 8 + c) == enemyKnight) {
                return true;
            }
        }

        // King attacks
        Piece enemyKing = Piece.of(byColor, PieceType.KING);
        for (int[] off : KING_OFFSETS) {
            int r = row + off[0];
            int c = col + off[1];
            if (r >= 0 && r < 8 && c >= 0 && c < 8 && board.get(r * 8 + c) == enemyKing) {
                return true;
            }
        }

        // Orthogonal rays (Rook / Queen)
        Piece enemyRook = Piece.of(byColor, PieceType.ROOK);
        Piece enemyQueen = Piece.of(byColor, PieceType.QUEEN);
        for (int[] dir : ORTHO_DIRS) {
            int r = row + dir[0];
            int c = col + dir[1];
            while (r >= 0 && r < 8 && c >= 0 && c < 8) {
                Piece p = board.get(r * 8 + c);
                if (p != null) {
                    if (p == enemyRook || p == enemyQueen) return true;
                    break;
                }
                r += dir[0];
                c += dir[1];
            }
        }

        // Diagonal rays (Bishop / Queen)
        Piece enemyBishop = Piece.of(byColor, PieceType.BISHOP);
        for (int[] dir : DIAG_DIRS) {
            int r = row + dir[0];
            int c = col + dir[1];
            while (r >= 0 && r < 8 && c >= 0 && c < 8) {
                Piece p = board.get(r * 8 + c);
                if (p != null) {
                    if (p == enemyBishop || p == enemyQueen) return true;
                    break;
                }
                r += dir[0];
                c += dir[1];
            }
        }

        return false;
    }

    public static boolean isInCheck(ChessBoard board, PieceColor color) {
        int kingSq = board.findKing(color);
        if (kingSq == -1) {
            return false;
        }
        return isSquareAttacked(board, kingSq, color.opposite());
    }

    public static List<Move> generateLegalMoves(ChessBoard board) {
        List<Move> pseudo = new ArrayList<>(48);
        PieceColor side = board.getSideToMove();
        for (int sq = 0; sq < 64; sq++) {
            Piece p = board.get(sq);
            if (p != null && p.color() == side) {
                generatePseudoMovesForSquare(board, sq, p, pseudo);
            }
        }
        return filterLegal(board, pseudo, side);
    }

    public static List<Move> generateLegalMovesFrom(ChessBoard board, int fromSq) {
        if (fromSq < 0 || fromSq >= 64) {
            return List.of();
        }
        Piece p = board.get(fromSq);
        if (p == null || p.color() != board.getSideToMove()) {
            return List.of();
        }
        List<Move> pseudo = new ArrayList<>(28);
        generatePseudoMovesForSquare(board, fromSq, p, pseudo);
        return filterLegal(board, pseudo, p.color());
    }

    public static GameStatus evaluateStatus(ChessBoard board) {
        List<Move> legal = generateLegalMoves(board);
        boolean inCheck = isInCheck(board, board.getSideToMove());
        if (legal.isEmpty()) {
            if (inCheck) {
                return board.getSideToMove() == PieceColor.WHITE
                        ? GameStatus.CHECKMATE_BLACK_WINS
                        : GameStatus.CHECKMATE_WHITE_WINS;
            }
            return GameStatus.STALEMATE;
        }
        if (board.getHalfMoveClock() >= 100) {
            return GameStatus.DRAW_FIFTY_MOVE;
        }
        if (board.getRepetitionCount() >= 3) {
            return GameStatus.DRAW_REPETITION;
        }
        if (isInsufficientMaterial(board)) {
            return GameStatus.DRAW_INSUFFICIENT_MATERIAL;
        }
        return inCheck ? GameStatus.CHECK : GameStatus.IN_PROGRESS;
    }

    public static boolean isInsufficientMaterial(ChessBoard board) {
        int whiteMinor = 0;
        int blackMinor = 0;
        int whiteBishopColor = -1;
        int blackBishopColor = -1;
        int whiteBishops = 0;
        int blackBishops = 0;

        for (int sq = 0; sq < 64; sq++) {
            Piece p = board.get(sq);
            if (p == null || p.type() == PieceType.KING) continue;
            if (p.type() == PieceType.PAWN || p.type() == PieceType.ROOK || p.type() == PieceType.QUEEN) {
                return false;
            }
            int sqColor = ((sq / 8) + (sq % 8)) % 2;
            if (p.color() == PieceColor.WHITE) {
                whiteMinor++;
                if (p.type() == PieceType.BISHOP) {
                    whiteBishops++;
                    whiteBishopColor = sqColor;
                }
            } else {
                blackMinor++;
                if (p.type() == PieceType.BISHOP) {
                    blackBishops++;
                    blackBishopColor = sqColor;
                }
            }
        }

        // K vs K, K+minor vs K
        if (whiteMinor == 0 && blackMinor == 0) return true;
        if (whiteMinor == 1 && blackMinor == 0) return true;
        if (whiteMinor == 0 && blackMinor == 1) return true;
        // K+B vs K+B with bishops on same square color
        return whiteMinor == 1 && blackMinor == 1 && whiteBishops == 1 && blackBishops == 1
                && whiteBishopColor == blackBishopColor;
    }

    private static List<Move> filterLegal(ChessBoard board, List<Move> pseudo, PieceColor movingColor) {
        List<Move> legal = new ArrayList<>(pseudo.size());
        for (Move m : pseudo) {
            ChessBoard after = board.applyMove(m);
            if (!isInCheck(after, movingColor)) {
                legal.add(m);
            }
        }
        return legal;
    }

    private static void generatePseudoMovesForSquare(ChessBoard board, int sq, Piece piece, List<Move> out) {
        int row = sq / 8;
        int col = sq % 8;
        switch (piece.type()) {
            case PAWN -> generatePawnMoves(board, sq, row, col, piece.color(), out);
            case KNIGHT -> generateStepMoves(board, sq, row, col, piece.color(), KNIGHT_OFFSETS, out);
            case BISHOP -> generateSliderMoves(board, sq, row, col, piece.color(), DIAG_DIRS, out);
            case ROOK -> generateSliderMoves(board, sq, row, col, piece.color(), ORTHO_DIRS, out);
            case QUEEN -> {
                generateSliderMoves(board, sq, row, col, piece.color(), ORTHO_DIRS, out);
                generateSliderMoves(board, sq, row, col, piece.color(), DIAG_DIRS, out);
            }
            case KING -> {
                generateStepMoves(board, sq, row, col, piece.color(), KING_OFFSETS, out);
                generateCastlingMoves(board, sq, piece.color(), out);
            }
        }
    }

    private static void generatePawnMoves(ChessBoard board, int sq, int row, int col, PieceColor color, List<Move> out) {
        int dir = color == PieceColor.WHITE ? -1 : 1;
        int startRow = color == PieceColor.WHITE ? 6 : 1;
        int promoRow = color == PieceColor.WHITE ? 0 : 7;

        int nextRow = row + dir;
        if (nextRow < 0 || nextRow >= 8) return;

        // Forward 1
        int oneStep = nextRow * 8 + col;
        if (board.get(oneStep) == null) {
            addPawnMove(sq, oneStep, nextRow == promoRow, out);
            // Forward 2 from start rank
            if (row == startRow) {
                int twoStep = (row + 2 * dir) * 8 + col;
                if (board.get(twoStep) == null) {
                    out.add(Move.normal(sq, twoStep));
                }
            }
        }

        // Diagonal captures & En Passant
        int epSq = board.getEnPassantSquare();
        for (int dc : new int[]{-1, 1}) {
            int tc = col + dc;
            if (tc < 0 || tc >= 8) continue;
            int targetSq = nextRow * 8 + tc;
            Piece target = board.get(targetSq);
            if (target != null && target.color() != color) {
                addPawnMove(sq, targetSq, nextRow == promoRow, out);
            } else if (targetSq == epSq) {
                out.add(Move.enPassant(sq, targetSq));
            }
        }
    }

    private static void addPawnMove(int from, int to, boolean isPromo, List<Move> out) {
        if (isPromo) {
            for (PieceType pt : PROMO_TYPES) {
                out.add(Move.promotion(from, to, pt));
            }
        } else {
            out.add(Move.normal(from, to));
        }
    }

    private static void generateStepMoves(ChessBoard board, int sq, int row, int col, PieceColor color, int[][] offsets, List<Move> out) {
        for (int[] off : offsets) {
            int r = row + off[0];
            int c = col + off[1];
            if (r < 0 || r >= 8 || c < 0 || c >= 8) continue;
            int targetSq = r * 8 + c;
            Piece target = board.get(targetSq);
            if (target == null || target.color() != color) {
                out.add(Move.normal(sq, targetSq));
            }
        }
    }

    private static void generateSliderMoves(ChessBoard board, int sq, int row, int col, PieceColor color, int[][] dirs, List<Move> out) {
        for (int[] dir : dirs) {
            int r = row + dir[0];
            int c = col + dir[1];
            while (r >= 0 && r < 8 && c >= 0 && c < 8) {
                int targetSq = r * 8 + c;
                Piece target = board.get(targetSq);
                if (target == null) {
                    out.add(Move.normal(sq, targetSq));
                } else {
                    if (target.color() != color) {
                        out.add(Move.normal(sq, targetSq));
                    }
                    break;
                }
                r += dir[0];
                c += dir[1];
            }
        }
    }

    private static void generateCastlingMoves(ChessBoard board, int kingSq, PieceColor color, List<Move> out) {
        int rights = board.getCastlingRights();
        PieceColor enemy = color.opposite();

        if (color == PieceColor.WHITE && kingSq == 60) { // e1
            if ((rights & ChessBoard.CASTLE_WK) != 0
                    && board.get(63) == Piece.WHITE_ROOK
                    && board.get(61) == null && board.get(62) == null
                    && !isSquareAttacked(board, 60, enemy)
                    && !isSquareAttacked(board, 61, enemy)
                    && !isSquareAttacked(board, 62, enemy)) {
                out.add(Move.castleKingside(60, 62));
            }
            if ((rights & ChessBoard.CASTLE_WQ) != 0
                    && board.get(56) == Piece.WHITE_ROOK
                    && board.get(59) == null && board.get(58) == null && board.get(57) == null
                    && !isSquareAttacked(board, 60, enemy)
                    && !isSquareAttacked(board, 59, enemy)
                    && !isSquareAttacked(board, 58, enemy)) {
                out.add(Move.castleQueenside(60, 58));
            }
        } else if (color == PieceColor.BLACK && kingSq == 4) { // e8
            if ((rights & ChessBoard.CASTLE_BK) != 0
                    && board.get(7) == Piece.BLACK_ROOK
                    && board.get(5) == null && board.get(6) == null
                    && !isSquareAttacked(board, 4, enemy)
                    && !isSquareAttacked(board, 5, enemy)
                    && !isSquareAttacked(board, 6, enemy)) {
                out.add(Move.castleKingside(4, 6));
            }
            if ((rights & ChessBoard.CASTLE_BQ) != 0
                    && board.get(0) == Piece.BLACK_ROOK
                    && board.get(3) == null && board.get(2) == null && board.get(1) == null
                    && !isSquareAttacked(board, 4, enemy)
                    && !isSquareAttacked(board, 3, enemy)
                    && !isSquareAttacked(board, 2, enemy)) {
                out.add(Move.castleQueenside(4, 2));
            }
        }
    }
}
