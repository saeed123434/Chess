package com.takomc.chess;

import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.ai.ChessBotEngine;
import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.GameStatus;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.MoveGenerator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ChessBotEngineTest {

    @Test
    void findsMateInOneOnMediumHardMaster() {
        // White Rook on a1 delivers back-rank mate with Ra8#
        ChessBoard board = ChessBoard.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1");
        for (BotDifficulty diff : new BotDifficulty[]{BotDifficulty.MEDIUM, BotDifficulty.HARD, BotDifficulty.MASTER}) {
            Move chosen = ChessBotEngine.chooseMove(board, diff, new Random(42));
            assertNotNull(chosen, "Bot should return a move for " + diff);
            ChessBoard after = board.applyMove(chosen);
            assertEquals(GameStatus.CHECKMATE_WHITE_WINS, MoveGenerator.evaluateStatus(after),
                    "Expected " + diff + " to find Ra8# mate-in-1, but played " + chosen.toUci());
        }
    }

    @Test
    void findsMateInTwoOnHardAndMaster() {
        // White: Kg1, Qd7, Re1 vs Black: Kg8, pawns f7,g7,h7, Rf8? Simpler forced mate-in-2:
        // White: Kb6, Qa7, Rc1 vs Black: Ka8 -> 1. Qa6+ Kb8 2. Qb7# (or 1. Rc8#? Make a true mate-in-2!)
        // Classic Mate-in-2: White Kf6, Qd6 vs Black Kh8 -> 1. Qf8+ Kh7 2. Qg7#
        ChessBoard board = ChessBoard.fromFen("7k/8/3Q1K2/8/8/8/8/8 w - - 0 1");
        for (BotDifficulty diff : new BotDifficulty[]{BotDifficulty.HARD, BotDifficulty.MASTER}) {
            Move m1 = ChessBotEngine.chooseMove(board, diff, new Random(7));
            assertNotNull(m1);
            ChessBoard after1 = board.applyMove(m1);
            List<Move> blackReplies = MoveGenerator.generateLegalMoves(after1);
            assertFalse(blackReplies.isEmpty(), "Should not stalemate");
            for (Move reply : blackReplies) {
                ChessBoard afterReply = after1.applyMove(reply);
                Move m2 = ChessBotEngine.chooseMove(afterReply, diff, new Random(7));
                assertNotNull(m2);
                assertEquals(GameStatus.CHECKMATE_WHITE_WINS, MoveGenerator.evaluateStatus(afterReply.applyMove(m2)),
                        diff + " should force mate in 2 after " + m1.toUci() + " " + reply.toUci());
            }
        }
    }

    @Test
    void capturesFreeHangingQueen() {
        // White Rook on d1 can freely capture undefended Black Queen on d5
        ChessBoard board = ChessBoard.fromFen("6k1/5ppp/8/3q4/8/8/5PPP/3R2K1 w - - 0 1");
        Move chosen = ChessBotEngine.chooseMove(board, BotDifficulty.HARD, new Random(123));
        assertNotNull(chosen);
        assertEquals("d1d5", chosen.toUci(), "Bot should capture the undefended Queen on d5");
    }

    @Test
    void allDifficultiesReturnLegalMovePromptly() {
        ChessBoard start = ChessBoard.initialPosition();
        List<Move> legal = MoveGenerator.generateLegalMoves(start);
        for (BotDifficulty diff : BotDifficulty.values()) {
            long t0 = System.currentTimeMillis();
            Move chosen = ChessBotEngine.chooseMove(start, diff, new Random(99));
            long elapsed = System.currentTimeMillis() - t0;
            assertNotNull(chosen, diff + " returned null");
            assertTrue(legal.contains(chosen), diff + " returned illegal move " + chosen);
            assertTrue(elapsed < 3500L, diff + " exceeded search budget: " + elapsed + "ms");
        }
    }
}
