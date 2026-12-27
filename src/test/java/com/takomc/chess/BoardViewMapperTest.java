package com.takomc.chess;

import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;
import com.takomc.chess.gui.BoardViewMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoardViewMapperTest {

    @Test
    void bidirectionalMappingCoversAll64SquaresForBothPerspectives() {
        for (PieceColor perspective : PieceColor.values()) {
            boolean[] seen = new boolean[64];
            for (int sq = 0; sq < 64; sq++) {
                int raw = BoardViewMapper.toRawSlot(sq, perspective);
                assertTrue(raw >= 0 && raw < 72, "Raw slot out of board range: " + raw);
                assertNotEquals(8, raw % 9, "Board square should never land on column 8");
                int back = BoardViewMapper.toBoardSquare(raw, perspective);
                assertEquals(sq, back, "Roundtrip failed for sq=" + sq + " perspective=" + perspective);
                seen[back] = true;
            }
            for (int sq = 0; sq < 64; sq++) {
                assertTrue(seen[sq], "Square " + sq + " was not covered");
            }
        }
    }

    @Test
    void whiteAndBlackOrientationSpotsMatchExpectedCorners() {
        // White: a8 is top-left (raw 0), h1 is bottom-right of board (row 7, col 7 -> raw 70)
        assertEquals(0, BoardViewMapper.toRawSlot(Move.parseSquare("a8"), PieceColor.WHITE));
        assertEquals(70, BoardViewMapper.toRawSlot(Move.parseSquare("h1"), PieceColor.WHITE));

        // Black: h1 is top-left (raw 0), a8 is bottom-right of board (raw 70)
        assertEquals(0, BoardViewMapper.toRawSlot(Move.parseSquare("h1"), PieceColor.BLACK));
        assertEquals(70, BoardViewMapper.toRawSlot(Move.parseSquare("a8"), PieceColor.BLACK));
    }

    @Test
    void rejectsControlColumnAndBottomFillerRows() {
        int[] controlSlots = {8, 17, 26, 35, 44, 53, 62, 71};
        for (int s : controlSlots) {
            assertEquals(-1, BoardViewMapper.toBoardSquare(s, PieceColor.WHITE));
            assertEquals(-1, BoardViewMapper.toBoardSquare(s, PieceColor.BLACK));
        }
        for (int s = 72; s < 90; s++) {
            assertEquals(-1, BoardViewMapper.toBoardSquare(s, PieceColor.WHITE));
            assertEquals(-1, BoardViewMapper.toBoardSquare(s, PieceColor.BLACK));
        }
        assertEquals(-1, BoardViewMapper.toBoardSquare(-1, PieceColor.WHITE));
    }

    @Test
    void translatesRawSlotsToExactBukkitPlayerInventorySlots() {
        assertEquals(-1, BoardViewMapper.toPlayerInvSlot(0));
        assertEquals(-1, BoardViewMapper.toPlayerInvSlot(53));
        assertEquals(9, BoardViewMapper.toPlayerInvSlot(54));   // Row 1 col 0 of player storage
        assertEquals(17, BoardViewMapper.toPlayerInvSlot(62));  // Row 1 col 8 of player storage
        assertEquals(18, BoardViewMapper.toPlayerInvSlot(63));  // Row 2 col 0 of player storage
        assertEquals(26, BoardViewMapper.toPlayerInvSlot(71));  // Row 2 col 8 of player storage
        assertEquals(27, BoardViewMapper.toPlayerInvSlot(72));  // Row 3 col 0 (filler/promo)
        assertEquals(35, BoardViewMapper.toPlayerInvSlot(80));  // Row 3 col 8
        assertEquals(0, BoardViewMapper.toPlayerInvSlot(81));   // Hotbar slot 0
        assertEquals(8, BoardViewMapper.toPlayerInvSlot(89));   // Hotbar slot 8

        assertEquals(PieceType.QUEEN, BoardViewMapper.promotionTypeForRawSlot(BoardViewMapper.PROMO_QUEEN));
        assertEquals(PieceType.ROOK, BoardViewMapper.promotionTypeForRawSlot(BoardViewMapper.PROMO_ROOK));
        assertEquals(PieceType.BISHOP, BoardViewMapper.promotionTypeForRawSlot(BoardViewMapper.PROMO_BISHOP));
        assertEquals(PieceType.KNIGHT, BoardViewMapper.promotionTypeForRawSlot(BoardViewMapper.PROMO_KNIGHT));
        assertNull(BoardViewMapper.promotionTypeForRawSlot(73));
    }
}
