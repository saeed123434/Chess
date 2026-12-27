package com.takomc.chess.match;

import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.PieceColor;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChessMatch {

    public record PendingPromotion(int from, int to) {
    }

    private final UUID matchId = UUID.randomUUID();
    private final UUID whiteUuid;
    private final UUID blackUuid; // null if bot match and bot is Black
    private final BotDifficulty botDifficulty; // null for PvP
    private final PieceColor botColor; // null for PvP

    private ChessBoard board = ChessBoard.initialPosition();
    private Move lastMove;
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    private int moveCounter = 0;

    public record HistoryEntry(ChessBoard boardBefore, Move moveBefore) {
    }
    private boolean ended = false;
    private boolean botThinking = false;
    private int turnTimeRemaining;

    private final Map<UUID, Inventory> topInventories = new HashMap<>();
    private final Map<UUID, Integer> selectedSquare = new HashMap<>();
    private final Map<UUID, PendingPromotion> pendingPromotions = new HashMap<>();
    private final Map<UUID, Long> resignConfirmUntil = new HashMap<>();
    private final Map<UUID, BukkitTask> closeGraceTasks = new HashMap<>();
    private final Map<UUID, BukkitTask> disconnectTasks = new HashMap<>();
    private final Set<UUID> spectators = new HashSet<>();
    private final Map<UUID, Inventory> spectatorInventories = new HashMap<>();
    private final Map<UUID, PieceColor> spectatorPerspectives = new HashMap<>();

    private UUID drawOfferedBy;

    public static ChessMatch pvp(UUID whiteUuid, UUID blackUuid, int turnTimeSeconds) {
        return new ChessMatch(whiteUuid, blackUuid, null, null, turnTimeSeconds);
    }

    public static ChessMatch vsBot(UUID humanUuid, PieceColor humanColor, BotDifficulty difficulty, int turnTimeSeconds) {
        UUID w = humanColor == PieceColor.WHITE ? humanUuid : null;
        UUID b = humanColor == PieceColor.BLACK ? humanUuid : null;
        return new ChessMatch(w, b, difficulty, humanColor.opposite(), turnTimeSeconds);
    }

    private ChessMatch(UUID whiteUuid, UUID blackUuid, BotDifficulty botDifficulty, PieceColor botColor, int turnTimeSeconds) {
        this.whiteUuid = whiteUuid;
        this.blackUuid = blackUuid;
        this.botDifficulty = botDifficulty;
        this.botColor = botColor;
        this.turnTimeRemaining = turnTimeSeconds;
    }

    public UUID getMatchId() {
        return matchId;
    }

    public UUID getWhiteUuid() {
        return whiteUuid;
    }

    public UUID getBlackUuid() {
        return blackUuid;
    }

    public boolean isBotMatch() {
        return botDifficulty != null;
    }

    public BotDifficulty getBotDifficulty() {
        return botDifficulty;
    }

    public PieceColor getBotColor() {
        return botColor;
    }

    public PieceColor getColorOf(UUID uuid) {
        if (uuid != null && uuid.equals(whiteUuid)) return PieceColor.WHITE;
        if (uuid != null && uuid.equals(blackUuid)) return PieceColor.BLACK;
        return null;
    }

    public UUID getPlayerUuid(PieceColor color) {
        return color == PieceColor.WHITE ? whiteUuid : blackUuid;
    }

    public UUID getOpponentUuid(UUID uuid) {
        if (uuid != null && uuid.equals(whiteUuid)) return blackUuid;
        if (uuid != null && uuid.equals(blackUuid)) return whiteUuid;
        return null;
    }

    public ChessBoard getBoard() {
        return board;
    }

    public void setBoard(ChessBoard board) {
        this.board = board;
    }

    public Move getLastMove() {
        return lastMove;
    }

    public void setLastMove(Move lastMove) {
        this.lastMove = lastMove;
    }

    public void pushHistory(ChessBoard beforeBoard, Move beforeLastMove) {
        history.push(new HistoryEntry(beforeBoard, beforeLastMove));
    }

    public boolean canUndoPlies(int plies) {
        return history.size() >= plies;
    }

    public boolean undoPlies(int plies) {
        if (history.size() < plies || plies <= 0) return false;
        HistoryEntry entry = null;
        for (int i = 0; i < plies; i++) {
            entry = history.pop();
        }
        if (entry != null) {
            this.board = entry.boardBefore();
            this.lastMove = entry.moveBefore();
            this.moveCounter++;
            clearSelectionState();
        }
        return true;
    }

    public int getMoveCounter() {
        return moveCounter;
    }

    public void incrementMoveCounter() {
        this.moveCounter++;
    }

    public boolean isEnded() {
        return ended;
    }

    public void markEnded() {
        this.ended = true;
    }

    public boolean isBotThinking() {
        return botThinking;
    }

    public void setBotThinking(boolean botThinking) {
        this.botThinking = botThinking;
    }

    public int getTurnTimeRemaining() {
        return turnTimeRemaining;
    }

    public void setTurnTimeRemaining(int turnTimeRemaining) {
        this.turnTimeRemaining = turnTimeRemaining;
    }

    public Inventory getTopInventory(UUID uuid) {
        return topInventories.get(uuid);
    }

    public void setTopInventory(UUID uuid, Inventory inv) {
        topInventories.put(uuid, inv);
    }

    public Integer getSelectedSquare(UUID uuid) {
        return selectedSquare.get(uuid);
    }

    public void setSelectedSquare(UUID uuid, Integer sq) {
        if (sq == null) {
            selectedSquare.remove(uuid);
        } else {
            selectedSquare.put(uuid, sq);
        }
    }

    public PendingPromotion getPendingPromotion(UUID uuid) {
        return pendingPromotions.get(uuid);
    }

    public void setPendingPromotion(UUID uuid, PendingPromotion promo) {
        if (promo == null) {
            pendingPromotions.remove(uuid);
        } else {
            pendingPromotions.put(uuid, promo);
        }
    }

    public void clearSelectionState() {
        selectedSquare.clear();
        pendingPromotions.clear();
    }

    public UUID getDrawOfferedBy() {
        return drawOfferedBy;
    }

    public void setDrawOfferedBy(UUID drawOfferedBy) {
        this.drawOfferedBy = drawOfferedBy;
    }

    public boolean isResignConfirmed(UUID uuid) {
        Long until = resignConfirmUntil.get(uuid);
        return until != null && System.currentTimeMillis() <= until;
    }

    public void armResignConfirm(UUID uuid, long durationMs) {
        resignConfirmUntil.put(uuid, System.currentTimeMillis() + durationMs);
    }

    public void clearResignConfirm(UUID uuid) {
        resignConfirmUntil.remove(uuid);
    }

    public void setCloseGraceTask(UUID uuid, BukkitTask task) {
        cancelCloseGraceTask(uuid);
        if (task != null) {
            closeGraceTasks.put(uuid, task);
        }
    }

    public void cancelCloseGraceTask(UUID uuid) {
        BukkitTask prev = closeGraceTasks.remove(uuid);
        if (prev != null) {
            prev.cancel();
        }
    }

    public void setDisconnectTask(UUID uuid, BukkitTask task) {
        cancelDisconnectTask(uuid);
        if (task != null) {
            disconnectTasks.put(uuid, task);
        }
    }

    public void cancelDisconnectTask(UUID uuid) {
        BukkitTask prev = disconnectTasks.remove(uuid);
        if (prev != null) {
            prev.cancel();
        }
    }

    public void cancelAllTimers() {
        for (BukkitTask t : closeGraceTasks.values()) t.cancel();
        for (BukkitTask t : disconnectTasks.values()) t.cancel();
        closeGraceTasks.clear();
        disconnectTasks.clear();
    }

    public void addSpectator(UUID specUuid, Inventory inv, PieceColor perspective) {
        spectators.add(specUuid);
        spectatorInventories.put(specUuid, inv);
        spectatorPerspectives.put(specUuid, perspective);
    }

    public void removeSpectator(UUID specUuid) {
        spectators.remove(specUuid);
        spectatorInventories.remove(specUuid);
        spectatorPerspectives.remove(specUuid);
    }

    public Set<UUID> getSpectators() {
        return Collections.unmodifiableSet(spectators);
    }

    public int getSpectatorCount() {
        return spectators.size();
    }

    public Inventory getSpectatorInventory(UUID specUuid) {
        return spectatorInventories.get(specUuid);
    }

    public PieceColor getSpectatorPerspective(UUID specUuid) {
        return spectatorPerspectives.getOrDefault(specUuid, PieceColor.WHITE);
    }

    public void flipSpectatorPerspective(UUID specUuid) {
        spectatorPerspectives.compute(specUuid, (k, v) -> v == null ? PieceColor.BLACK : v.opposite());
    }
}
