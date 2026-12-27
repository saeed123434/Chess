package com.takomc.chess;

import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.gui.BoardTheme;
import com.takomc.chess.match.ChessMatch;
import com.takomc.chess.tabletop.TabletopGeometry;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TabletopGeometryTest {

    @Test
    void cardinalFacingMapsYawCorrectly() {
        assertEquals(TabletopGeometry.CardinalFacing.SOUTH, TabletopGeometry.CardinalFacing.fromYaw(0f));
        assertEquals(TabletopGeometry.CardinalFacing.WEST, TabletopGeometry.CardinalFacing.fromYaw(90f));
        assertEquals(TabletopGeometry.CardinalFacing.NORTH, TabletopGeometry.CardinalFacing.fromYaw(180f));
        assertEquals(TabletopGeometry.CardinalFacing.NORTH, TabletopGeometry.CardinalFacing.fromYaw(-180f));
        assertEquals(TabletopGeometry.CardinalFacing.EAST, TabletopGeometry.CardinalFacing.fromYaw(-90f));
        assertEquals(TabletopGeometry.CardinalFacing.EAST, TabletopGeometry.CardinalFacing.fromYaw(270f));
    }

    @Test
    void whiteAndBlackPerspectivesPlaceOwnBackRankClosestToPlayer() {
        TabletopGeometry.CardinalFacing north = TabletopGeometry.CardinalFacing.NORTH;
        TabletopGeometry.Vec2 center = TabletopGeometry.boardCenter(0.0, 0.0, north);
        assertEquals(0.0, center.x(), 1e-6);
        assertEquals(-TabletopGeometry.FORWARD_DISTANCE, center.z(), 1e-6);

        TabletopGeometry.Vec2 wE1 = TabletopGeometry.squareCenter(center.x(), center.z(), north, Move.parseSquare("e1"), PieceColor.WHITE);
        TabletopGeometry.Vec2 wE8 = TabletopGeometry.squareCenter(center.x(), center.z(), north, Move.parseSquare("e8"), PieceColor.WHITE);
        assertTrue(wE1.z() > wE8.z(), "White's rank 1 must be closer to player than rank 8");

        TabletopGeometry.Vec2 wA1 = TabletopGeometry.squareCenter(center.x(), center.z(), north, Move.parseSquare("a1"), PieceColor.WHITE);
        TabletopGeometry.Vec2 wH1 = TabletopGeometry.squareCenter(center.x(), center.z(), north, Move.parseSquare("h1"), PieceColor.WHITE);
        assertTrue(wA1.x() < wH1.x(), "White's a-file must be left of h-file");

        TabletopGeometry.Vec2 bE8 = TabletopGeometry.squareCenter(center.x(), center.z(), north, Move.parseSquare("e8"), PieceColor.BLACK);
        TabletopGeometry.Vec2 bE1 = TabletopGeometry.squareCenter(center.x(), center.z(), north, Move.parseSquare("e1"), PieceColor.BLACK);
        assertTrue(bE8.z() > bE1.z(), "Black's rank 8 must be closer to player than rank 1");
    }

    @Test
    void all64SquaresHaveUniqueNonOverlappingCoordinates() {
        TabletopGeometry.CardinalFacing east = TabletopGeometry.CardinalFacing.EAST;
        TabletopGeometry.Vec2 center = TabletopGeometry.boardCenter(10.0, -5.0, east);
        TabletopGeometry.Vec2[] pts = new TabletopGeometry.Vec2[64];
        for (int sq = 0; sq < 64; sq++) {
            pts[sq] = TabletopGeometry.squareCenter(center.x(), center.z(), east, sq, PieceColor.WHITE);
        }
        for (int i = 0; i < 64; i++) {
            for (int j = i + 1; j < 64; j++) {
                double dist = Math.hypot(pts[i].x() - pts[j].x(), pts[i].z() - pts[j].z());
                assertTrue(dist >= TabletopGeometry.TILE_SIZE - 1e-6,
                        "Squares " + i + " and " + j + " overlap: dist=" + dist);
            }
        }
    }

    @Test
    void raycastHitsEveryExactSquareFromBothOpposingOverheadSeatsAcrossAllDirections() {
        double cx = 12.5;
        double baseY = 64.25;
        double surfaceY = baseY + TabletopGeometry.BOARD_SURFACE_OFFSET;
        double cz = -30.0;

        for (TabletopGeometry.CardinalFacing facing : TabletopGeometry.CardinalFacing.values()) {
            // Shared board has boardPerspective = WHITE; White sits on near side, Black sits on opposite side
            TabletopGeometry.SeatPose whiteSeat = TabletopGeometry.seatPose(cx, baseY, cz, facing, PieceColor.WHITE, PieceColor.WHITE);
            TabletopGeometry.SeatPose blackSeat = TabletopGeometry.seatPose(cx, baseY, cz, facing, PieceColor.WHITE, PieceColor.BLACK);

            // Seats must be on opposite sides of the center
            assertEquals(facing.yaw, whiteSeat.yaw(), 1e-4);
            assertEquals(facing.opposite().yaw, blackSeat.yaw(), 1e-4);
            assertEquals(TabletopGeometry.OVERHEAD_PITCH, whiteSeat.pitch(), 1e-4);

            for (TabletopGeometry.SeatPose seat : new TabletopGeometry.SeatPose[]{whiteSeat, blackSeat}) {
                double eyeX = seat.x();
                double eyeY = seat.y() + 2.75; // realistic passenger eye height above seat
                double eyeZ = seat.z();

                for (int sq = 0; sq < 64; sq++) {
                    TabletopGeometry.Vec2 target = TabletopGeometry.squareCenter(cx, cz, facing, sq, PieceColor.WHITE);
                    double dx = target.x() - eyeX;
                    double dy = surfaceY - eyeY;
                    double dz = target.z() - eyeZ;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);

                    int hit = TabletopGeometry.raycastSquare(
                            eyeX, eyeY, eyeZ,
                            dx / len, dy / len, dz / len,
                            cx, surfaceY, cz,
                            facing, PieceColor.WHITE
                    );
                    assertEquals(sq, hit, "Raycast missed square " + Move.squareName(sq) + " facing=" + facing);
                }
            }
        }
    }

    @Test
    void raycastRejectsUpwardAndOffBoardRays() {
        double cx = 0.0, surfaceY = 64.0, cz = 0.0;
        // Looking straight up
        assertEquals(-1, TabletopGeometry.raycastSquare(0, 67, 2, 0, 0.5, -0.5, cx, surfaceY, cz,
                TabletopGeometry.CardinalFacing.NORTH, PieceColor.WHITE));
        // Looking far off-board (10 blocks to the right)
        assertEquals(-1, TabletopGeometry.raycastSquare(0, 67, 2, 0.9, -0.3, 0, cx, surfaceY, cz,
                TabletopGeometry.CardinalFacing.NORTH, PieceColor.WHITE));
    }

    @Test
    void rimLabelsSitOutsideBoardAndThemesCycleAndUndoRestoresPosition() {
        TabletopGeometry.CardinalFacing north = TabletopGeometry.CardinalFacing.NORTH;
        TabletopGeometry.Vec2 nearA = TabletopGeometry.fileLabelPosition(0, 0, north, 0, true);
        TabletopGeometry.Vec2 farA = TabletopGeometry.fileLabelPosition(0, 0, north, 0, false);
        assertTrue(nearA.z() > TabletopGeometry.BOARD_SPAN / 2.0, "Near file label should sit outside board south edge");
        assertTrue(farA.z() < -TabletopGeometry.BOARD_SPAN / 2.0, "Far file label should sit outside board north edge");

        assertEquals(BoardTheme.WALNUT, BoardTheme.EMERALD.next());
        assertEquals(BoardTheme.OBSIDIAN, BoardTheme.WALNUT.next());
        assertEquals(BoardTheme.EMERALD, BoardTheme.OBSIDIAN.next());

        ChessMatch m = ChessMatch.vsBot(UUID.randomUUID(), PieceColor.WHITE, BotDifficulty.EASY, 60);
        String startFen = m.getBoard().toFen();
        Move e4 = Move.normal(Move.parseSquare("e2"), Move.parseSquare("e4"));
        Move e5 = Move.normal(Move.parseSquare("e7"), Move.parseSquare("e5"));
        m.pushHistory(m.getBoard(), m.getLastMove());
        m.setBoard(m.getBoard().applyMove(e4));
        m.setLastMove(e4);
        m.pushHistory(m.getBoard(), m.getLastMove());
        m.setBoard(m.getBoard().applyMove(e5));
        m.setLastMove(e5);

        assertTrue(m.canUndoPlies(2));
        assertTrue(m.undoPlies(2));
        assertEquals(startFen, m.getBoard().toFen());
        assertNull(m.getLastMove());
    }
}
