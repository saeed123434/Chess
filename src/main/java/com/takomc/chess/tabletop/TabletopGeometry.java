package com.takomc.chess.tabletop;

import com.takomc.chess.engine.PieceColor;

/**
 * Pure coordinate & ray-plane intersection math for the 3D Overhead Tabletop Chessboard.
 */
public final class TabletopGeometry {

    public static final double TILE_SIZE = 0.40;
    public static final double BOARD_SPAN = TILE_SIZE * 8.0; // 3.20 blocks
    public static final double BOARD_SURFACE_OFFSET = 0.06;
    public static final double FORWARD_DISTANCE = 2.00;
    public static final double BOARD_HEIGHT_OFFSET = 0.25;
    public static final double SEAT_BACK_OFFSET = 1.95;
    public static final double SEAT_Y_OFFSET = 0.10; // Normal ArmorStand passenger eyes sit ~2.85 above seatY -> ~55 deg overhead view
    public static final float OVERHEAD_PITCH = 55.0f;
    public static final double MAX_RAY_DISTANCE = 14.0;
    public static final double SHARED_BOARD_MAX_DIST_SQ = 16.0 * 16.0;

    public enum CardinalFacing {
        NORTH(0, -1, 1, 0, 180f),
        EAST(1, 0, 0, 1, -90f),
        SOUTH(0, 1, -1, 0, 0f),
        WEST(-1, 0, 0, -1, 90f);

        public final int fwdX;
        public final int fwdZ;
        public final int rightX;
        public final int rightZ;
        public final float yaw;

        CardinalFacing(int fwdX, int fwdZ, int rightX, int rightZ, float yaw) {
            this.fwdX = fwdX;
            this.fwdZ = fwdZ;
            this.rightX = rightX;
            this.rightZ = rightZ;
            this.yaw = yaw;
        }

        public CardinalFacing opposite() {
            return switch (this) {
                case NORTH -> SOUTH;
                case SOUTH -> NORTH;
                case EAST -> WEST;
                case WEST -> EAST;
            };
        }

        public static CardinalFacing fromYaw(float yaw) {
            float norm = ((yaw % 360f) + 360f) % 360f;
            if (norm >= 315f || norm < 45f) return SOUTH;
            if (norm < 135f) return WEST;
            if (norm < 225f) return NORTH;
            return EAST;
        }
    }

    public record Vec2(double x, double z) {
    }

    public record SeatPose(double x, double y, double z, float yaw, float pitch) {
    }

    private TabletopGeometry() {
    }

    public static Vec2 boardCenter(double playerX, double playerZ, CardinalFacing facing) {
        return new Vec2(
                playerX + facing.fwdX * FORWARD_DISTANCE,
                playerZ + facing.fwdZ * FORWARD_DISTANCE
        );
    }

    /**
     * Computes overhead seat pose for a player viewing a board anchored with {@code boardFacing}
     * and {@code boardPerspective}. When {@code viewerColor == boardPerspective}, the viewer sits
     * on the near (-fwd) side looking forward; otherwise they sit on the opposite (+fwd) side
     * looking back across the shared board.
     */
    public static SeatPose seatPose(
            double centerX,
            double baseY,
            double centerZ,
            CardinalFacing boardFacing,
            PieceColor boardPerspective,
            PieceColor viewerColor
    ) {
        boolean nearSide = (viewerColor == boardPerspective);
        int dirSign = nearSide ? -1 : 1;
        CardinalFacing lookFacing = nearSide ? boardFacing : boardFacing.opposite();
        double sx = centerX + boardFacing.fwdX * (dirSign * SEAT_BACK_OFFSET);
        double sz = centerZ + boardFacing.fwdZ * (dirSign * SEAT_BACK_OFFSET);
        double sy = baseY + SEAT_Y_OFFSET;
        return new SeatPose(sx, sy, sz, lookFacing.yaw, OVERHEAD_PITCH);
    }

    /**
     * Computes world (x, z) center for a board square (0..63).
     * guiRow 0 is farthest away along boardFacing; guiRow 7 is closest along -boardFacing.
     * guiCol 0 is leftmost; guiCol 7 is rightmost.
     */
    public static Vec2 squareCenter(
            double centerX,
            double centerZ,
            CardinalFacing boardFacing,
            int boardSq,
            PieceColor boardPerspective
    ) {
        int boardRow = boardSq / 8;
        int boardCol = boardSq % 8;
        int guiRow = boardPerspective == PieceColor.WHITE ? boardRow : (7 - boardRow);
        int guiCol = boardPerspective == PieceColor.WHITE ? boardCol : (7 - boardCol);

        double fwdOffset = (3.5 - guiRow) * TILE_SIZE;
        double rightOffset = (guiCol - 3.5) * TILE_SIZE;

        double x = centerX + boardFacing.fwdX * fwdOffset + boardFacing.rightX * rightOffset;
        double z = centerZ + boardFacing.fwdZ * fwdOffset + boardFacing.rightZ * rightOffset;
        return new Vec2(x, z);
    }

    /**
     * Intersects a player's eye ray with the horizontal board plane {@code y = surfaceY} and
     * returns the targeted board square (0..63), or -1 if off-board / looking upward / too far.
     */
    public static int raycastSquare(
            double eyeX,
            double eyeY,
            double eyeZ,
            double dirX,
            double dirY,
            double dirZ,
            double centerX,
            double surfaceY,
            double centerZ,
            CardinalFacing boardFacing,
            PieceColor boardPerspective
    ) {
        if (dirY >= -0.04) {
            return -1; // Looking level or upward — cannot intersect horizontal plane below
        }
        double t = (surfaceY - eyeY) / dirY;
        if (t <= 0.0 || t > MAX_RAY_DISTANCE) {
            return -1;
        }
        double hitX = eyeX + t * dirX;
        double hitZ = eyeZ + t * dirZ;
        double dx = hitX - centerX;
        double dz = hitZ - centerZ;

        double fwdProj = dx * boardFacing.fwdX + dz * boardFacing.fwdZ;
        double rightProj = dx * boardFacing.rightX + dz * boardFacing.rightZ;

        int guiCol = (int) Math.floor((rightProj / TILE_SIZE) + 4.0);
        int guiRow = (int) Math.floor(4.0 - (fwdProj / TILE_SIZE));
        if (guiCol < 0 || guiCol > 7 || guiRow < 0 || guiRow > 7) {
            return -1;
        }
        int boardRow = boardPerspective == PieceColor.WHITE ? guiRow : (7 - guiRow);
        int boardCol = boardPerspective == PieceColor.WHITE ? guiCol : (7 - guiCol);
        return boardRow * 8 + boardCol;
    }

    public static Vec2 headerPosition(double centerX, double centerZ, CardinalFacing facing, boolean sharedBoard) {
        if (sharedBoard) {
            // Centered directly above the middle of a shared opposing board so both players read it easily
            return new Vec2(centerX, centerZ);
        }
        double fwdOffset = 4.65 * TILE_SIZE;
        return new Vec2(
                centerX + facing.fwdX * fwdOffset,
                centerZ + facing.fwdZ * fwdOffset
        );
    }

    /**
     * World (x, z) position along the near/far frame rim for a file label (guiCol 0..7).
     */
    public static Vec2 fileLabelPosition(double centerX, double centerZ, CardinalFacing facing, int guiCol, boolean nearEdge) {
        double fwdOffset = (nearEdge ? -4.22 : 4.22) * TILE_SIZE;
        double rightOffset = (guiCol - 3.5) * TILE_SIZE;
        return new Vec2(
                centerX + facing.fwdX * fwdOffset + facing.rightX * rightOffset,
                centerZ + facing.fwdZ * fwdOffset + facing.rightZ * rightOffset
        );
    }

    /**
     * World (x, z) position along the left/right frame rim for a rank label (guiRow 0..7).
     */
    public static Vec2 rankLabelPosition(double centerX, double centerZ, CardinalFacing facing, int guiRow, boolean leftEdge) {
        double fwdOffset = (3.5 - guiRow) * TILE_SIZE;
        double rightOffset = (leftEdge ? -4.22 : 4.22) * TILE_SIZE;
        return new Vec2(
                centerX + facing.fwdX * fwdOffset + facing.rightX * rightOffset,
                centerZ + facing.fwdZ * fwdOffset + facing.rightZ * rightOffset
        );
    }
}
