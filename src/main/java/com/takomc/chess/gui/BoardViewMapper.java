package com.takomc.chess.gui;

import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;

/**
 * Pure coordinate translator between Minecraft's 54-slot Chest + 36-slot Player Inventory
 * unified view (raw slots 0..89) and the 8x8 chessboard (squares 0..63).
 */
public final class BoardViewMapper {

    public static final int CHEST_SIZE = 54;
    public static final int TOTAL_VIEW_SLOTS = 90;

    // Column 8 match controls (raw slots)
    public static final int CONTROL_TURN = 8;
    public static final int CONTROL_TIMER = 17;
    public static final int CONTROL_INFO = 26;
    public static final int CONTROL_DRAW = 35;
    public static final int CONTROL_RESIGN = 44;
    public static final int CONTROL_SEPARATOR = 53;
    public static final int CONTROL_OPPONENT = 62;
    public static final int CONTROL_SELF = 71;

    // Inline pawn promotion selector (Player Inventory Row 3: raw slots 72..80)
    public static final int PROMO_QUEEN = 74;
    public static final int PROMO_ROOK = 75;
    public static final int PROMO_BISHOP = 76;
    public static final int PROMO_KNIGHT = 77;

    // Row 3 utility controls when not promoting (raw slots 72..80 -> player inv 27..35)
    public static final int CONTROL_MATERIAL = 72;
    public static final int CONTROL_SPECTATORS = 76;
    public static final int CONTROL_SWITCH_3D = 80;

    private BoardViewMapper() {
    }

    /**
     * Converts a raw InventoryView slot (0..89) to a board square (0..63), or -1 if outside the 8x8 board.
     */
    public static int toBoardSquare(int rawSlot, PieceColor perspective) {
        if (rawSlot < 0 || rawSlot >= 72) {
            return -1;
        }
        int guiRow = rawSlot / 9;
        int guiCol = rawSlot % 9;
        if (guiCol == 8) {
            return -1;
        }
        int boardRow = perspective == PieceColor.WHITE ? guiRow : (7 - guiRow);
        int boardCol = perspective == PieceColor.WHITE ? guiCol : (7 - guiCol);
        return boardRow * 8 + boardCol;
    }

    /**
     * Converts a board square (0..63) to a raw InventoryView slot (0..71).
     */
    public static int toRawSlot(int boardSquare, PieceColor perspective) {
        if (boardSquare < 0 || boardSquare >= 64) {
            throw new IllegalArgumentException("Board square out of range: " + boardSquare);
        }
        int boardRow = boardSquare / 8;
        int boardCol = boardSquare % 8;
        int guiRow = perspective == PieceColor.WHITE ? boardRow : (7 - boardRow);
        int guiCol = perspective == PieceColor.WHITE ? boardCol : (7 - boardCol);
        return guiRow * 9 + guiCol;
    }

    /**
     * Converts a bottom-inventory raw slot (54..89) into PlayerInventory storage slot index (0..35).
     * Returns -1 for top-chest slots (0..53) or out-of-range slots.
     */
    public static int toPlayerInvSlot(int rawSlot) {
        if (rawSlot >= 54 && rawSlot <= 80) {
            return rawSlot - 45; // 54..80 -> 9..35
        }
        if (rawSlot >= 81 && rawSlot <= 89) {
            return rawSlot - 81; // 81..89 -> 0..8 (hotbar)
        }
        return -1;
    }

    public static PieceType promotionTypeForRawSlot(int rawSlot) {
        return switch (rawSlot) {
            case PROMO_QUEEN -> PieceType.QUEEN;
            case PROMO_ROOK -> PieceType.ROOK;
            case PROMO_BISHOP -> PieceType.BISHOP;
            case PROMO_KNIGHT -> PieceType.KNIGHT;
            default -> null;
        };
    }
}
