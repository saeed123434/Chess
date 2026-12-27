package com.takomc.chess.ai;

import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.MoveGenerator;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

public final class ChessBotEngine {

    private static final int MATE_SCORE = 1_000_000;
    private static final int MAX_Q_DEPTH = 4;
    private static final long MAX_SEARCH_MS = 2_500L;

    private ChessBotEngine() {
    }

    public static Move chooseMove(ChessBoard board, BotDifficulty difficulty, Random rng) {
        List<Move> legalMoves = MoveGenerator.generateLegalMoves(board);
        if (legalMoves.isEmpty()) {
            return null;
        }
        if (legalMoves.size() == 1) {
            return legalMoves.get(0);
        }

        // Easy blunder chance: pick a random legal move directly
        if (difficulty == BotDifficulty.EASY && rng.nextDouble() < difficulty.getBlunderChance()) {
            return legalMoves.get(rng.nextInt(legalMoves.size()));
        }

        orderMoves(board, legalMoves);

        long deadlineNanos = System.nanoTime() + MAX_SEARCH_MS * 1_000_000L;
        int depth = difficulty.getSearchDepth();
        boolean useQuiescence = difficulty.useQuiescence();

        List<ScoredMove> scored = new ArrayList<>(legalMoves.size());
        int alpha = -MATE_SCORE * 2;
        int beta = MATE_SCORE * 2;

        for (Move move : legalMoves) {
            ChessBoard next = board.applyMove(move);
            int score;
            if (next.getHalfMoveClock() >= 100 || next.getRepetitionCount() >= 3 || MoveGenerator.isInsufficientMaterial(next)) {
                score = 0;
            } else {
                int searchAlpha = difficulty.getNoiseCentipawns() > 0
                        ? Math.max(-MATE_SCORE * 2, alpha - difficulty.getNoiseCentipawns() * 2 - 1)
                        : alpha;
                score = -negamax(next, depth - 1, -beta, -searchAlpha, 1, useQuiescence, deadlineNanos);
            }
            if (score > alpha) {
                alpha = score;
            }
            int rankedScore = score;
            if (difficulty.getNoiseCentipawns() > 0 && Math.abs(score) < MATE_SCORE - 1000) {
                rankedScore += rng.nextInt(difficulty.getNoiseCentipawns() * 2 + 1) - difficulty.getNoiseCentipawns();
            }
            scored.add(new ScoredMove(move, rankedScore));
            if (System.nanoTime() >= deadlineNanos && !scored.isEmpty()) {
                break;
            }
        }

        scored.sort(Comparator.comparingInt(ScoredMove::score).reversed());

        // Medium occasional slight inaccuracy: pick from top 3 if no forced mate is on the board
        if (difficulty == BotDifficulty.MEDIUM
                && scored.size() >= 3
                && Math.abs(scored.get(0).score()) < MATE_SCORE - 1000
                && rng.nextDouble() < difficulty.getBlunderChance()) {
            return scored.get(rng.nextInt(Math.min(3, scored.size()))).move();
        }

        return scored.get(0).move();
    }

    private static int negamax(
            ChessBoard board,
            int depth,
            int alpha,
            int beta,
            int ply,
            boolean useQuiescence,
            long deadlineNanos
    ) {
        if (board.getHalfMoveClock() >= 100 || board.getRepetitionCount() >= 3 || MoveGenerator.isInsufficientMaterial(board)) {
            return 0;
        }

        List<Move> moves = MoveGenerator.generateLegalMoves(board);
        if (moves.isEmpty()) {
            if (MoveGenerator.isInCheck(board, board.getSideToMove())) {
                return -(MATE_SCORE - ply);
            }
            return 0; // stalemate
        }

        if (depth <= 0 || System.nanoTime() >= deadlineNanos) {
            if (useQuiescence && System.nanoTime() < deadlineNanos) {
                return quiescence(board, alpha, beta, 0, deadlineNanos);
            }
            return ChessEvaluator.evaluate(board);
        }

        orderMoves(board, moves);

        int best = -MATE_SCORE * 2;
        for (Move move : moves) {
            ChessBoard next = board.applyMove(move);
            int score = -negamax(next, depth - 1, -beta, -alpha, ply + 1, useQuiescence, deadlineNanos);
            if (score > best) {
                best = score;
            }
            if (score > alpha) {
                alpha = score;
            }
            if (alpha >= beta) {
                break;
            }
        }
        return best;
    }

    private static int quiescence(ChessBoard board, int alpha, int beta, int qDepth, long deadlineNanos) {
        int best = ChessEvaluator.evaluate(board);
        if (best >= beta) {
            return best;
        }
        if (best > alpha) {
            alpha = best;
        }
        if (qDepth >= MAX_Q_DEPTH || System.nanoTime() >= deadlineNanos) {
            return best;
        }

        List<Move> allMoves = MoveGenerator.generateLegalMoves(board);
        List<Move> tactical = new ArrayList<>();
        for (Move m : allMoves) {
            if (board.get(m.to()) != null || m.enPassant() || m.isPromotion()) {
                tactical.add(m);
            }
        }
        if (tactical.isEmpty()) {
            return best;
        }
        orderMoves(board, tactical);

        for (Move m : tactical) {
            ChessBoard next = board.applyMove(m);
            int score = -quiescence(next, -beta, -alpha, qDepth + 1, deadlineNanos);
            if (score > best) {
                best = score;
            }
            if (score >= beta) {
                return best;
            }
            if (score > alpha) {
                alpha = score;
            }
        }
        return best;
    }

    private static void orderMoves(ChessBoard board, List<Move> moves) {
        moves.sort((a, b) -> Integer.compare(scoreMoveForOrdering(board, b), scoreMoveForOrdering(board, a)));
    }

    private static int scoreMoveForOrdering(ChessBoard board, Move m) {
        int score = 0;
        Piece victim = board.get(m.to());
        Piece attacker = board.get(m.from());
        if (victim != null && attacker != null) {
            score += 10 * victim.type().getValue() - attacker.type().getValue();
        } else if (m.enPassant()) {
            score += 10 * PieceType.PAWN.getValue() - PieceType.PAWN.getValue();
        }
        if (m.isPromotion()) {
            score += m.promotion().getValue() * 8;
        }
        if (m.isCastle()) {
            score += 60;
        }
        return score;
    }

    private record ScoredMove(Move move, int score) {
    }
}
