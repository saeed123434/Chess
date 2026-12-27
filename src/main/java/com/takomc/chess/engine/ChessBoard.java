package com.takomc.chess.engine;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class ChessBoard {

    public static final int CASTLE_WK = 1;
    public static final int CASTLE_WQ = 2;
    public static final int CASTLE_BK = 4;
    public static final int CASTLE_BQ = 8;

    public static final String INITIAL_FEN =
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private final Piece[] squares;
    private final PieceColor sideToMove;
    private final int castlingRights;
    private final int enPassantSquare;
    private final int halfMoveClock;
    private final int fullMoveNumber;
    private final Map<String, Integer> positionCounts;
    private final String positionKey;

    private ChessBoard(
            Piece[] squares,
            PieceColor sideToMove,
            int castlingRights,
            int enPassantSquare,
            int halfMoveClock,
            int fullMoveNumber,
            Map<String, Integer> previousCounts
    ) {
        this.squares = squares;
        this.sideToMove = sideToMove;
        this.castlingRights = castlingRights;
        this.enPassantSquare = enPassantSquare;
        this.halfMoveClock = halfMoveClock;
        this.fullMoveNumber = fullMoveNumber;
        this.positionKey = buildPositionKey(squares, sideToMove, castlingRights, enPassantSquare);
        Map<String, Integer> counts = previousCounts == null ? new HashMap<>() : new HashMap<>(previousCounts);
        counts.merge(this.positionKey, 1, Integer::sum);
        this.positionCounts = Collections.unmodifiableMap(counts);
    }

    public static ChessBoard initialPosition() {
        return fromFen(INITIAL_FEN);
    }

    public static ChessBoard fromFen(String fen) {
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 4) {
            throw new IllegalArgumentException("Invalid FEN: " + fen);
        }
        Piece[] board = new Piece[64];
        String[] ranks = parts[0].split("/");
        if (ranks.length != 8) {
            throw new IllegalArgumentException("Invalid FEN ranks: " + fen);
        }
        for (int row = 0; row < 8; row++) {
            int col = 0;
            String rankStr = ranks[row];
            for (int i = 0; i < rankStr.length(); i++) {
                char ch = rankStr.charAt(i);
                if (ch >= '1' && ch <= '8') {
                    col += (ch - '0');
                } else {
                    if (col >= 8) {
                        throw new IllegalArgumentException("Rank overflow in FEN: " + fen);
                    }
                    board[row * 8 + col] = Piece.fromFenChar(ch);
                    col++;
                }
            }
            if (col != 8) {
                throw new IllegalArgumentException("Rank width != 8 in FEN: " + fen);
            }
        }

        PieceColor side = parts[1].equals("w") ? PieceColor.WHITE : PieceColor.BLACK;

        int castling = 0;
        String castleStr = parts[2];
        if (!castleStr.equals("-")) {
            if (castleStr.indexOf('K') >= 0) castling |= CASTLE_WK;
            if (castleStr.indexOf('Q') >= 0) castling |= CASTLE_WQ;
            if (castleStr.indexOf('k') >= 0) castling |= CASTLE_BK;
            if (castleStr.indexOf('q') >= 0) castling |= CASTLE_BQ;
        }

        int ep = parts[3].equals("-") ? -1 : Move.parseSquare(parts[3]);
        int halfMove = parts.length >= 5 ? Integer.parseInt(parts[4]) : 0;
        int fullMove = parts.length >= 6 ? Integer.parseInt(parts[5]) : 1;

        return new ChessBoard(board, side, castling, ep, halfMove, fullMove, null);
    }

    public String toFen() {
        StringBuilder sb = new StringBuilder();
        for (int row = 0; row < 8; row++) {
            int empty = 0;
            for (int col = 0; col < 8; col++) {
                Piece p = squares[row * 8 + col];
                if (p == null) {
                    empty++;
                } else {
                    if (empty > 0) {
                        sb.append(empty);
                        empty = 0;
                    }
                    sb.append(p.fenChar());
                }
            }
            if (empty > 0) {
                sb.append(empty);
            }
            if (row < 7) {
                sb.append('/');
            }
        }
        sb.append(' ').append(sideToMove == PieceColor.WHITE ? 'w' : 'b').append(' ');
        if (castlingRights == 0) {
            sb.append('-');
        } else {
            if ((castlingRights & CASTLE_WK) != 0) sb.append('K');
            if ((castlingRights & CASTLE_WQ) != 0) sb.append('Q');
            if ((castlingRights & CASTLE_BK) != 0) sb.append('k');
            if ((castlingRights & CASTLE_BQ) != 0) sb.append('q');
        }
        sb.append(' ').append(enPassantSquare == -1 ? "-" : Move.squareName(enPassantSquare));
        sb.append(' ').append(halfMoveClock).append(' ').append(fullMoveNumber);
        return sb.toString();
    }

    public Piece get(int square) {
        return squares[square];
    }

    public PieceColor getSideToMove() {
        return sideToMove;
    }

    public int getCastlingRights() {
        return castlingRights;
    }

    public int getEnPassantSquare() {
        return enPassantSquare;
    }

    public int getHalfMoveClock() {
        return halfMoveClock;
    }

    public int getFullMoveNumber() {
        return fullMoveNumber;
    }

    public int getRepetitionCount() {
        return positionCounts.getOrDefault(positionKey, 1);
    }

    public int findKing(PieceColor color) {
        Piece target = Piece.of(color, PieceType.KING);
        for (int sq = 0; sq < 64; sq++) {
            if (squares[sq] == target) {
                return sq;
            }
        }
        return -1;
    }

    public ChessBoard applyMove(Move move) {
        Piece[] next = Arrays.copyOf(squares, 64);
        Piece moving = next[move.from()];
        if (moving == null) {
            throw new IllegalArgumentException("No piece on source square " + Move.squareName(move.from()));
        }
        Piece captured = next[move.to()];

        next[move.from()] = null;
        if (move.enPassant()) {
            int capSq = moving.color() == PieceColor.WHITE ? move.to() + 8 : move.to() - 8;
            captured = next[capSq];
            next[capSq] = null;
        }

        if (move.isPromotion()) {
            next[move.to()] = Piece.of(moving.color(), move.promotion());
        } else {
            next[move.to()] = moving;
        }

        if (move.castleKingside()) {
            if (moving.color() == PieceColor.WHITE) {
                next[63] = null; // h1
                next[61] = Piece.WHITE_ROOK; // f1
            } else {
                next[7] = null; // h8
                next[5] = Piece.BLACK_ROOK; // f8
            }
        } else if (move.castleQueenside()) {
            if (moving.color() == PieceColor.WHITE) {
                next[56] = null; // a1
                next[59] = Piece.WHITE_ROOK; // d1
            } else {
                next[0] = null; // a8
                next[3] = Piece.BLACK_ROOK; // d8
            }
        }

        int nextCastling = castlingRights;
        // King moves clear both rights for that side
        if (moving == Piece.WHITE_KING) {
            nextCastling &= ~(CASTLE_WK | CASTLE_WQ);
        } else if (moving == Piece.BLACK_KING) {
            nextCastling &= ~(CASTLE_BK | CASTLE_BQ);
        }
        // Rook moves OR rook captures on home corner squares clear that corner's castling right
        if (move.from() == 63 || move.to() == 63) nextCastling &= ~CASTLE_WK;
        if (move.from() == 56 || move.to() == 56) nextCastling &= ~CASTLE_WQ;
        if (move.from() == 7 || move.to() == 7) nextCastling &= ~CASTLE_BK;
        if (move.from() == 0 || move.to() == 0) nextCastling &= ~CASTLE_BQ;

        int nextEp = -1;
        if (moving.type() == PieceType.PAWN && Math.abs(move.to() - move.from()) == 16) {
            nextEp = (move.from() + move.to()) / 2;
        }

        boolean resetClock = moving.type() == PieceType.PAWN || captured != null;
        int nextHalf = resetClock ? 0 : halfMoveClock + 1;
        int nextFull = sideToMove == PieceColor.BLACK ? fullMoveNumber + 1 : fullMoveNumber;

        // If halfmove clock reset (irreversible move), previous positions cannot repeat
        Map<String, Integer> nextCounts = resetClock ? null : positionCounts;

        return new ChessBoard(
                next,
                sideToMove.opposite(),
                nextCastling,
                nextEp,
                nextHalf,
                nextFull,
                nextCounts
        );
    }

    private static String buildPositionKey(Piece[] board, PieceColor side, int castling, int ep) {
        StringBuilder sb = new StringBuilder(74);
        for (int sq = 0; sq < 64; sq++) {
            Piece p = board[sq];
            sb.append(p == null ? '.' : p.fenChar());
        }
        sb.append(side == PieceColor.WHITE ? 'w' : 'b');
        sb.append(castling);
        sb.append(':').append(ep);
        return sb.toString();
    }
}
