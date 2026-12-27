package com.takomc.chess;

import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.GameStatus;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.MoveGenerator;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChessEngineTest {

    private long perft(ChessBoard board, int depth) {
        if (depth == 0) return 1L;
        List<Move> moves = MoveGenerator.generateLegalMoves(board);
        if (depth == 1) return moves.size();
        long nodes = 0;
        for (Move m : moves) {
            nodes += perft(board.applyMove(m), depth - 1);
        }
        return nodes;
    }

    @Test
    void initialPerftDepth1To3MatchesStandardCounts() {
        ChessBoard start = ChessBoard.initialPosition();
        assertEquals(20L, perft(start, 1));
        assertEquals(400L, perft(start, 2));
        assertEquals(8902L, perft(start, 3));
    }

    @Test
    void castlingAllowedWhenClearAndSafe() {
        ChessBoard b = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
        List<Move> kingMoves = MoveGenerator.generateLegalMovesFrom(b, Move.parseSquare("e1"));
        assertTrue(kingMoves.stream().anyMatch(Move::castleKingside), "White should be able to castle kingside");
        assertTrue(kingMoves.stream().anyMatch(Move::castleQueenside), "White should be able to castle queenside");

        Move castleK = kingMoves.stream().filter(Move::castleKingside).findFirst().orElseThrow();
        ChessBoard after = b.applyMove(castleK);
        assertEquals(Piece.WHITE_KING, after.get(Move.parseSquare("g1")));
        assertEquals(Piece.WHITE_ROOK, after.get(Move.parseSquare("f1")));
        assertNull(after.get(Move.parseSquare("h1")));
        assertEquals(0, after.getCastlingRights() & (ChessBoard.CASTLE_WK | ChessBoard.CASTLE_WQ));
    }

    @Test
    void castlingBlockedInCheckThroughCheckIntoCheckAndAfterRookCapture() {
        // King in check from black rook on e8
        ChessBoard inCheck = ChessBoard.fromFen("4r2k/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        assertTrue(MoveGenerator.generateLegalMovesFrom(inCheck, Move.parseSquare("e1")).stream().noneMatch(Move::isCastle));

        // Passing through check on f1 (black rook on f8)
        ChessBoard throughCheck = ChessBoard.fromFen("5r1k/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        List<Move> moves = MoveGenerator.generateLegalMovesFrom(throughCheck, Move.parseSquare("e1"));
        assertTrue(moves.stream().noneMatch(Move::castleKingside));
        assertTrue(moves.stream().anyMatch(Move::castleQueenside));

        // Landing in check on g1 (black rook on g8)
        ChessBoard intoCheck = ChessBoard.fromFen("6rk/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        assertTrue(MoveGenerator.generateLegalMovesFrom(intoCheck, Move.parseSquare("e1")).stream().noneMatch(Move::castleKingside));

        // Capturing Black's h8 rook clears Black's kingside castling right
        ChessBoard capRook = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/4K2R w KQkq - 0 1");
        ChessBoard afterCap = capRook.applyMove(Move.normal(Move.parseSquare("h1"), Move.parseSquare("h8")));
        assertEquals(0, afterCap.getCastlingRights() & ChessBoard.CASTLE_BK);
        assertNotEquals(0, afterCap.getCastlingRights() & ChessBoard.CASTLE_BQ);
    }

    @Test
    void enPassantCaptureAndHorizontalPinRejection() {
        // Normal legal en passant: White pawn on e5 captures Black pawn just double-pushed to d5 (ep d6)
        ChessBoard epBoard = ChessBoard.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1");
        List<Move> pawnMoves = MoveGenerator.generateLegalMovesFrom(epBoard, Move.parseSquare("e5"));
        Move epMove = pawnMoves.stream().filter(Move::enPassant).findFirst().orElse(null);
        assertNotNull(epMove, "En passant should be legal");
        ChessBoard afterEp = epBoard.applyMove(epMove);
        assertEquals(Piece.WHITE_PAWN, afterEp.get(Move.parseSquare("d6")));
        assertNull(afterEp.get(Move.parseSquare("d5")), "Captured pawn on d5 must be removed");

        // Horizontal discovered check pin: White King on a5, White pawn e5, Black pawn d5, Black Rook h5 -> EP illegal!
        ChessBoard pinnedEp = ChessBoard.fromFen("4k3/8/8/K2pP2r/8/8/8/8 w - d6 0 1");
        List<Move> pinnedMoves = MoveGenerator.generateLegalMovesFrom(pinnedEp, Move.parseSquare("e5"));
        assertTrue(pinnedMoves.stream().noneMatch(Move::enPassant), "En passant exposing King on rank 5 must be rejected");
    }

    @Test
    void pawnPromotionGeneratesAllFourPieceTypes() {
        ChessBoard promo = ChessBoard.fromFen("7k/P7/8/8/8/8/8/4K3 w - - 0 1");
        List<Move> moves = MoveGenerator.generateLegalMovesFrom(promo, Move.parseSquare("a7"));
        assertEquals(4, moves.size());
        assertTrue(moves.stream().anyMatch(m -> m.promotion() == PieceType.QUEEN));
        assertTrue(moves.stream().anyMatch(m -> m.promotion() == PieceType.ROOK));
        assertTrue(moves.stream().anyMatch(m -> m.promotion() == PieceType.BISHOP));
        assertTrue(moves.stream().anyMatch(m -> m.promotion() == PieceType.KNIGHT));

        Move knightPromo = moves.stream().filter(m -> m.promotion() == PieceType.KNIGHT).findFirst().orElseThrow();
        ChessBoard after = promo.applyMove(knightPromo);
        assertEquals(Piece.WHITE_KNIGHT, after.get(Move.parseSquare("a8")));
    }

    @Test
    void detectsCheckmateStalemateFiftyMoveRepetitionAndInsufficientMaterial() {
        // Fool's mate (Black wins)
        ChessBoard foolsMate = ChessBoard.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3");
        assertEquals(GameStatus.CHECKMATE_BLACK_WINS, MoveGenerator.evaluateStatus(foolsMate));

        // Back-rank checkmate (White wins)
        ChessBoard backRank = ChessBoard.fromFen("R5k1/5ppp/8/8/8/8/8/4K3 b - - 1 1");
        assertEquals(GameStatus.CHECKMATE_WHITE_WINS, MoveGenerator.evaluateStatus(backRank));

        // Stalemate
        ChessBoard stalemate = ChessBoard.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1");
        assertEquals(GameStatus.STALEMATE, MoveGenerator.evaluateStatus(stalemate));

        // 50-move draw
        ChessBoard fifty = ChessBoard.fromFen("4k3/8/8/8/8/8/4R3/4K3 w - - 100 60");
        assertEquals(GameStatus.DRAW_FIFTY_MOVE, MoveGenerator.evaluateStatus(fifty));

        // Insufficient material (K+B vs K)
        ChessBoard insuf = ChessBoard.fromFen("4k3/8/8/8/8/8/4B3/4K3 w - - 0 1");
        assertEquals(GameStatus.DRAW_INSUFFICIENT_MATERIAL, MoveGenerator.evaluateStatus(insuf));

        // Threefold repetition via Knight shuffling
        ChessBoard rep = ChessBoard.initialPosition();
        for (int i = 0; i < 2; i++) {
            rep = rep.applyMove(Move.normal(Move.parseSquare("g1"), Move.parseSquare("f3")));
            rep = rep.applyMove(Move.normal(Move.parseSquare("g8"), Move.parseSquare("f6")));
            rep = rep.applyMove(Move.normal(Move.parseSquare("f3"), Move.parseSquare("g1")));
            rep = rep.applyMove(Move.normal(Move.parseSquare("f6"), Move.parseSquare("g8")));
        }
        assertEquals(GameStatus.DRAW_REPETITION, MoveGenerator.evaluateStatus(rep));
    }
}
