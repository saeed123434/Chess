package com.takomc.chess.tabletop;

import com.takomc.chess.engine.ChessBoard;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.MoveGenerator;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;
import com.takomc.chess.gui.BoardTheme;
import com.takomc.chess.gui.PieceRenderer;
import com.takomc.chess.gui.TextUtil;
import com.takomc.chess.match.ChessMatch;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TabletopBoardView {

    private static final float TILE_F = (float) TabletopGeometry.TILE_SIZE;
    private static final float HALF_TILE_F = TILE_F / 2f;
    private static final float FRAME_SPAN_F = (float) (TabletopGeometry.BOARD_SPAN + 0.30);
    private static final float HALF_FRAME_F = FRAME_SPAN_F / 2f;
    private static final Display.Brightness FULL_BRIGHT = new Display.Brightness(15, 15);

    private final UUID matchId;
    private final boolean sharedBoard;
    private final PieceColor boardPerspective;
    private final BoardTheme theme;
    private final World world;
    private final double centerX;
    private final double baseY;
    private final double centerZ;
    private final TabletopGeometry.CardinalFacing boardFacing;

    private final Set<UUID> viewers = new HashSet<>();
    private final Map<UUID, ArmorStand> seatsByViewer = new HashMap<>();
    private final Map<UUID, Integer> hoveredSquareByViewer = new HashMap<>();

    private BlockDisplay frameDisplay;
    private TextDisplay headerDisplay;
    private final List<TextDisplay> coordLabels = new ArrayList<>();
    private final BlockDisplay[] tileDisplays = new BlockDisplay[64];
    private final ItemDisplay[] pieceDisplays = new ItemDisplay[64];
    private final Material[] currentTileMaterials = new Material[64];
    private final float[] currentTileHeights = new float[64];
    private final Piece[] currentPieces = new Piece[64];
    private boolean spawned = false;

    public TabletopBoardView(
            UUID matchId,
            boolean sharedBoard,
            PieceColor boardPerspective,
            BoardTheme theme,
            Location anchorLoc,
            TabletopGeometry.CardinalFacing boardFacing
    ) {
        this.matchId = matchId;
        this.sharedBoard = sharedBoard;
        this.boardPerspective = boardPerspective;
        this.theme = theme == null ? BoardTheme.EMERALD : theme;
        this.world = anchorLoc.getWorld();
        this.boardFacing = boardFacing;
        if (sharedBoard) {
            this.centerX = anchorLoc.getX();
            this.centerZ = anchorLoc.getZ();
        } else {
            TabletopGeometry.Vec2 center = TabletopGeometry.boardCenter(anchorLoc.getX(), anchorLoc.getZ(), boardFacing);
            this.centerX = center.x();
            this.centerZ = center.z();
        }
        this.baseY = anchorLoc.getY() + TabletopGeometry.BOARD_HEIGHT_OFFSET;
    }

    public UUID getMatchId() {
        return matchId;
    }

    public boolean isSharedBoard() {
        return sharedBoard;
    }

    public Set<UUID> getViewers() {
        return Set.copyOf(viewers);
    }

    public boolean hasSeatEntity(UUID entityUuid) {
        for (ArmorStand seat : seatsByViewer.values()) {
            if (seat != null && seat.getUniqueId().equals(entityUuid)) {
                return true;
            }
        }
        return false;
    }

    public void spawn() {
        if (spawned || world == null) return;
        spawned = true;

        Location frameLoc = new Location(world, centerX, baseY - 0.06, centerZ);
        frameDisplay = world.spawn(frameLoc, BlockDisplay.class, bd -> {
            bd.setPersistent(false);
            bd.setBlock(theme.getFrame3d().createBlockData());
            bd.setBrightness(FULL_BRIGHT);
            bd.setTransformation(new Transformation(
                    new Vector3f(-HALF_FRAME_F, 0f, -HALF_FRAME_F),
                    new Quaternionf(0f, 0f, 0f, 1f),
                    new Vector3f(FRAME_SPAN_F, 0.06f, FRAME_SPAN_F),
                    new Quaternionf(0f, 0f, 0f, 1f)
            ));
        });

        spawnCoordinateRimLabels();

        TabletopGeometry.Vec2 hPos = TabletopGeometry.headerPosition(centerX, centerZ, boardFacing, sharedBoard);
        double headerY = sharedBoard ? baseY + 1.45 : baseY + 0.85;
        Location headerLoc = new Location(world, hPos.x(), headerY, hPos.z());
        headerDisplay = world.spawn(headerLoc, TextDisplay.class, td -> {
            td.setPersistent(false);
            td.setBillboard(Display.Billboard.CENTER);
            td.setBackgroundColor(Color.fromARGB(185, 15, 23, 42));
            td.setBrightness(FULL_BRIGHT);
            td.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf(0f, 0f, 0f, 1f),
                    new Vector3f(0.70f, 0.70f, 0.70f),
                    new Quaternionf(0f, 0f, 0f, 1f)
            ));
        });

        for (int sq = 0; sq < 64; sq++) {
            TabletopGeometry.Vec2 sqPos = TabletopGeometry.squareCenter(centerX, centerZ, boardFacing, sq, boardPerspective);
            Location tileLoc = new Location(world, sqPos.x(), baseY, sqPos.z());
            Material baseMat = baseTileMaterial(sq);
            currentTileMaterials[sq] = baseMat;
            currentTileHeights[sq] = 0.06f;

            tileDisplays[sq] = world.spawn(tileLoc, BlockDisplay.class, bd -> {
                bd.setPersistent(false);
                bd.setBlock(baseMat.createBlockData());
                bd.setBrightness(FULL_BRIGHT);
                bd.setTransformation(new Transformation(
                        new Vector3f(-HALF_TILE_F, 0f, -HALF_TILE_F),
                        new Quaternionf(0f, 0f, 0f, 1f),
                        new Vector3f(TILE_F, 0.06f, TILE_F),
                        new Quaternionf(0f, 0f, 0f, 1f)
                ));
            });
        }
    }

    public boolean seatPlayer(Player player, PieceColor viewerColor) {
        if (!spawned || world == null || player == null || !player.isOnline()) return false;
        UUID uid = player.getUniqueId();
        viewers.add(uid);
        removeSeat(uid);

        TabletopGeometry.SeatPose pose = TabletopGeometry.seatPose(
                centerX, baseY, centerZ, boardFacing, boardPerspective, viewerColor
        );

        // Ceiling safety: lower seat slightly if solid blocks sit directly above the seat
        double safeSeatY = computeSafeSeatY(pose.x(), pose.y(), pose.z());
        boolean lowCeiling = safeSeatY < pose.y() - 0.15;

        Location seatLoc = new Location(world, pose.x(), safeSeatY, pose.z(), pose.yaw(), pose.pitch());
        ArmorStand seat = world.spawn(seatLoc, ArmorStand.class, as -> {
            as.setPersistent(false);
            as.setInvisible(true);
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setSilent(true);
            as.setBasePlate(false);
            as.setArms(false);
            as.setCollidable(false);
            as.setCanPickupItems(false);
        });
        seatsByViewer.put(uid, seat);

        // Aim player camera right down at the board center, then mount
        player.teleport(seatLoc);
        player.setFallDistance(0f);
        seat.addPassenger(player);
        return lowCeiling;
    }

    public void removeViewer(UUID uid) {
        viewers.remove(uid);
        hoveredSquareByViewer.remove(uid);
        removeSeat(uid);
    }

    public void removeSeat(UUID uid) {
        ArmorStand seat = seatsByViewer.remove(uid);
        if (seat != null && !seat.isDead()) {
            seat.eject();
            seat.remove();
        }
    }

    public int raycastPlayer(Player player) {
        if (!spawned || player == null || !player.isOnline() || !world.equals(player.getWorld())) {
            return -1;
        }
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        return TabletopGeometry.raycastSquare(
                eye.getX(), eye.getY(), eye.getZ(),
                dir.getX(), dir.getY(), dir.getZ(),
                centerX, baseY + TabletopGeometry.BOARD_SURFACE_OFFSET, centerZ,
                boardFacing, boardPerspective
        );
    }

    /**
     * Updates live hover cursor for this viewer. Returns true if the hovered square changed.
     */
    public boolean updateHover(Player player, ChessMatch match, int turnLimitSeconds) {
        if (!spawned || player == null || !player.isOnline()) return false;
        UUID uid = player.getUniqueId();
        int newHover = raycastPlayer(player);
        Integer prev = hoveredSquareByViewer.get(uid);
        boolean changed = (prev == null ? -1 : prev) != newHover;
        if (newHover < 0) {
            hoveredSquareByViewer.remove(uid);
        } else {
            hoveredSquareByViewer.put(uid, newHover);
        }
        sendActionBarHud(player, match, newHover, turnLimitSeconds);
        return changed;
    }

    public void render(ChessMatch match, String headerTitle, int turnLimitSeconds) {
        if (!spawned || world == null) return;

        ChessBoard board = match.getBoard();
        PieceColor sideToMove = board.getSideToMove();
        UUID activeTurnPlayer = match.getPlayerUuid(sideToMove);

        // Show selection & legal moves for the player whose turn it is (if viewing this board)
        Integer selectedSq = (activeTurnPlayer != null && viewers.contains(activeTurnPlayer) && !match.isBotThinking())
                ? match.getSelectedSquare(activeTurnPlayer)
                : null;

        Map<Integer, Move> legalByDest = new HashMap<>();
        if (selectedSq != null && !match.isEnded()) {
            for (Move m : MoveGenerator.generateLegalMovesFrom(board, selectedSq)) {
                legalByDest.putIfAbsent(m.to(), m);
            }
        }

        // Hover square of the active-turn player (so opponent's hover doesn't distract)
        Integer activeHover = (activeTurnPlayer != null && viewers.contains(activeTurnPlayer) && !match.isBotThinking())
                ? hoveredSquareByViewer.get(activeTurnPlayer)
                : null;

        boolean whiteCheck = MoveGenerator.isInCheck(board, PieceColor.WHITE);
        boolean blackCheck = MoveGenerator.isInCheck(board, PieceColor.BLACK);
        Move lastMove = match.getLastMove();

        for (int sq = 0; sq < 64; sq++) {
            Piece piece = board.get(sq);
            boolean isSelected = selectedSq != null && selectedSq == sq;
            boolean isLegalDest = legalByDest.containsKey(sq);
            boolean isCapture = isLegalDest && piece != null && piece.color() != sideToMove;
            boolean isHovered = activeHover != null && activeHover == sq;
            boolean isHoveredOwnPiece = isHovered && piece != null && piece.color() == sideToMove;
            boolean isLastOrigin = lastMove != null && lastMove.from() == sq;
            boolean isLastDest = lastMove != null && lastMove.to() == sq;
            boolean isCheckedKing = (piece == Piece.WHITE_KING && whiteCheck)
                    || (piece == Piece.BLACK_KING && blackCheck);

            Material desiredMat = tileMaterialForState(
                    sq, isSelected, isLegalDest, isCapture, isHovered, isHoveredOwnPiece, isCheckedKing, isLastOrigin, isLastDest
            );
            float desiredHeight = (isSelected || isLegalDest || isCheckedKing || (isHovered && (isHoveredOwnPiece || isLegalDest)))
                    ? 0.095f
                    : 0.06f;

            if (tileDisplays[sq] != null && tileDisplays[sq].isValid()
                    && (currentTileMaterials[sq] != desiredMat || currentTileHeights[sq] != desiredHeight)) {
                if (currentTileMaterials[sq] != desiredMat) {
                    tileDisplays[sq].setBlock(desiredMat.createBlockData());
                    currentTileMaterials[sq] = desiredMat;
                }
                if (currentTileHeights[sq] != desiredHeight) {
                    tileDisplays[sq].setTransformation(new Transformation(
                            new Vector3f(-HALF_TILE_F, 0f, -HALF_TILE_F),
                            new Quaternionf(0f, 0f, 0f, 1f),
                            new Vector3f(TILE_F, desiredHeight, TILE_F),
                            new Quaternionf(0f, 0f, 0f, 1f)
                    ));
                    currentTileHeights[sq] = desiredHeight;
                }
            }

            if (currentPieces[sq] != piece || (piece != null && (pieceDisplays[sq] == null || !pieceDisplays[sq].isValid()))) {
                removeEntity(pieceDisplays[sq]);
                pieceDisplays[sq] = null;
                currentPieces[sq] = piece;

                if (piece != null) {
                    TabletopGeometry.Vec2 sqPos = TabletopGeometry.squareCenter(centerX, centerZ, boardFacing, sq, boardPerspective);
                    float scale = pieceScale(piece);
                    double yOffset = 0.08 + (scale * 0.50);
                    Location pieceLoc = new Location(world, sqPos.x(), baseY + yOffset, sqPos.z());
                    final Piece finalPiece = piece;
                    pieceDisplays[sq] = world.spawn(pieceLoc, ItemDisplay.class, id -> {
                        id.setPersistent(false);
                        id.setItemStack(PieceRenderer.renderDisplayPiece(finalPiece));
                        id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                        id.setBillboard(Display.Billboard.VERTICAL);
                        id.setBrightness(FULL_BRIGHT);
                        id.setTransformation(new Transformation(
                                new Vector3f(0f, 0f, 0f),
                                new Quaternionf(0f, 0f, 0f, 1f),
                                new Vector3f(scale, scale, scale),
                                new Quaternionf(0f, 0f, 0f, 1f)
                        ));
                    });
                }
            }
        }

        if (headerDisplay != null && headerDisplay.isValid()) {
            String turnStr = match.isBotThinking()
                    ? "<#38BDF8>🤖 Bot Thinking..."
                    : "<#22C55E><bold>Turn: " + sideToMove.displayName() + "</bold>";
            String timerStr = turnLimitSeconds > 0 ? TextUtil.formatSeconds(match.getTurnTimeRemaining()) : "∞";
            String checkStr = (whiteCheck || blackCheck) ? " <#EF4444><bold>⚠ CHECK!</bold>" : "";
            String lastStr = lastMove == null ? "Game Start" : lastMove.toDisplay();
            int specCount = match.getSpectatorCount();
            String specStr = specCount > 0 ? " <#475569>| <#A78BFA>👁 " + specCount : "";

            String matSummary = formatMaterialSummary(board);
            headerDisplay.text(TextUtil.mm(
                    "<#F59E0B><bold>♔ CHESS 3D</bold> <#475569>| <#F8FAFC>" + TextUtil.escapeMiniMessage(headerTitle) + "\n"
                            + turnStr + checkStr + " <#475569>| <#FACC15>⏱ " + timerStr
                            + " <#475569>| <#CBD5E1>" + lastStr + specStr
                            + (matSummary.isEmpty() ? "" : "\n" + matSummary)
            ));
        }
    }

    public void playMoveParticles(Move move, boolean isCapture, boolean isCheck) {
        if (!spawned || world == null || move == null) return;
        try {
            TabletopGeometry.Vec2 pos = TabletopGeometry.squareCenter(centerX, centerZ, boardFacing, move.to(), boardPerspective);
            Location loc = new Location(world, pos.x(), baseY + 0.28, pos.z());
            if (isCapture) {
                world.spawnParticle(Particle.CRIT, loc, 14, 0.12, 0.12, 0.12, 0.08);
            }
            if (move.isPromotion() || move.isCastle()) {
                world.spawnParticle(Particle.END_ROD, loc, 16, 0.14, 0.18, 0.14, 0.05);
            }
            if (isCheck) {
                world.spawnParticle(Particle.FLAME, loc, 10, 0.12, 0.15, 0.12, 0.03);
            }
        } catch (Throwable ignored) {
            // Non-critical particle safety
        }
    }

    public void playVictoryParticles() {
        if (!spawned || world == null) return;
        try {
            Location loc = new Location(world, centerX, baseY + 0.65, centerZ);
            world.spawnParticle(Particle.TOTEM, loc, 45, 0.85, 0.45, 0.85, 0.12);
        } catch (Throwable ignored) {
        }
    }

    private void spawnCoordinateRimLabels() {
        double labelY = baseY + 0.025;
        // File labels a-h along near edge (and far edge if shared board)
        for (int guiCol = 0; guiCol < 8; guiCol++) {
            int boardCol = boardPerspective == PieceColor.WHITE ? guiCol : (7 - guiCol);
            char fileChar = (char) ('a' + boardCol);
            spawnRimLabel(TabletopGeometry.fileLabelPosition(centerX, centerZ, boardFacing, guiCol, true), labelY, String.valueOf(fileChar));
            if (sharedBoard) {
                spawnRimLabel(TabletopGeometry.fileLabelPosition(centerX, centerZ, boardFacing, guiCol, false), labelY, String.valueOf(fileChar));
            }
        }
        // Rank labels 1-8 along left edge (and right edge if shared board)
        for (int guiRow = 0; guiRow < 8; guiRow++) {
            int boardRow = boardPerspective == PieceColor.WHITE ? guiRow : (7 - guiRow);
            char rankChar = (char) ('8' - boardRow);
            spawnRimLabel(TabletopGeometry.rankLabelPosition(centerX, centerZ, boardFacing, guiRow, true), labelY, String.valueOf(rankChar));
            if (sharedBoard) {
                spawnRimLabel(TabletopGeometry.rankLabelPosition(centerX, centerZ, boardFacing, guiRow, false), labelY, String.valueOf(rankChar));
            }
        }
    }

    private void spawnRimLabel(TabletopGeometry.Vec2 pos, double y, String text) {
        Location loc = new Location(world, pos.x(), y, pos.z());
        TextDisplay td = world.spawn(loc, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(true);
            d.setBrightness(FULL_BRIGHT);
            d.text(TextUtil.mm("<#CBD5E1><bold>" + text + "</bold>"));
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf(0f, 0f, 0f, 1f),
                    new Vector3f(0.42f, 0.42f, 0.42f),
                    new Quaternionf(0f, 0f, 0f, 1f)
            ));
        });
        coordLabels.add(td);
    }

    private static String formatMaterialSummary(ChessBoard board) {
        int white = 0;
        int black = 0;
        for (int sq = 0; sq < 64; sq++) {
            Piece p = board.get(sq);
            if (p == null || p.type() == PieceType.KING) continue;
            int pts = switch (p.type()) {
                case PAWN -> 1;
                case KNIGHT, BISHOP -> 3;
                case ROOK -> 5;
                case QUEEN -> 9;
                case KING -> 0;
            };
            if (p.color() == PieceColor.WHITE) white += pts;
            else black += pts;
        }
        int diff = white - black;
        if (diff == 0) return "<#64748B>Material: Even";
        if (diff > 0) return "<#F8FAFC>White <#22C55E>+" + diff;
        return "<#CBD5E1>Black <#22C55E>+" + (-diff);
    }

    public void sendActionBarHud(Player player, ChessMatch match, int hoveredSq, int turnLimitSeconds) {
        if (player == null || !player.isOnline()) return;
        UUID uid = player.getUniqueId();
        PieceColor myColor = match.getColorOf(uid);
        if (myColor == null) return;

        ChessBoard board = match.getBoard();
        boolean isMyTurn = !match.isEnded() && board.getSideToMove() == myColor && !match.isBotThinking();
        String timerStr = turnLimitSeconds > 0 ? TextUtil.formatSeconds(match.getTurnTimeRemaining()) : "∞";
        Integer sel = match.getSelectedSquare(uid);

        String hint;
        if (match.getPendingPromotion(uid) != null) {
            hint = "<#FACC15><bold>★ Click your promotion piece in chat!</bold>";
        } else if (match.isBotThinking()) {
            hint = "<#38BDF8>🤖 Bot is thinking...";
        } else if (!isMyTurn) {
            hint = "<#94A3B8>⏳ Opponent's turn (" + board.getSideToMove().displayName() + ")";
        } else if (sel != null) {
            Piece selPiece = board.get(sel);
            String selLabel = selPiece != null ? (selPiece.unicode() + " " + Move.squareName(sel)) : Move.squareName(sel);
            if (hoveredSq >= 0) {
                boolean isLegal = false;
                for (Move m : MoveGenerator.generateLegalMovesFrom(board, sel)) {
                    if (m.to() == hoveredSq) {
                        isLegal = true;
                        break;
                    }
                }
                if (isLegal) {
                    Piece target = board.get(hoveredSq);
                    hint = target != null
                            ? "<#EF4444><bold>⚔ Click to CAPTURE " + target.type().getDisplayName() + " on " + Move.squareName(hoveredSq) + "!</bold>"
                            : "<#22C55E><bold>✔ Click to move " + selLabel + " → " + Move.squareName(hoveredSq) + "</bold>";
                } else if (hoveredSq == sel) {
                    hint = "<#FACC15>★ " + selLabel + " selected <#94A3B8>(click again to deselect)";
                } else {
                    hint = "<#FACC15>Selected " + selLabel + " <#94A3B8>— aim at a green tile";
                }
            } else {
                hint = "<#FACC15>Selected " + selLabel + " <#94A3B8>— aim at a green tile";
            }
        } else if (hoveredSq >= 0) {
            Piece hoveredPiece = board.get(hoveredSq);
            if (hoveredPiece != null && hoveredPiece.color() == myColor) {
                hint = "<#38BDF8>▸ " + Move.squareName(hoveredSq) + ": " + hoveredPiece.unicode() + " "
                        + hoveredPiece.type().getDisplayName() + " <#22C55E>(Click to select)";
            } else if (hoveredPiece != null) {
                hint = "<#94A3B8>" + Move.squareName(hoveredSq) + ": " + hoveredPiece.color().displayName() + " " + hoveredPiece.type().getDisplayName();
            } else {
                hint = "<#94A3B8>Aiming at <#F8FAFC>" + Move.squareName(hoveredSq) + " <#64748B>— aim at one of your pieces";
            }
        } else {
            hint = "<#22C55E>Your Turn (" + myColor.displayName() + ") <#94A3B8>— Look at a piece and click";
        }

        player.sendActionBar(TextUtil.mm(hint + " <#475569>| <#F59E0B>⏱ " + timerStr));
    }

    public void despawn() {
        spawned = false;
        for (UUID uid : new HashSet<>(seatsByViewer.keySet())) {
            removeSeat(uid);
        }
        viewers.clear();
        hoveredSquareByViewer.clear();
        removeEntity(frameDisplay);
        removeEntity(headerDisplay);
        frameDisplay = null;
        headerDisplay = null;
        for (TextDisplay td : coordLabels) {
            removeEntity(td);
        }
        coordLabels.clear();
        for (int sq = 0; sq < 64; sq++) {
            removeEntity(tileDisplays[sq]);
            removeEntity(pieceDisplays[sq]);
            tileDisplays[sq] = null;
            pieceDisplays[sq] = null;
            currentPieces[sq] = null;
            currentTileMaterials[sq] = null;
            currentTileHeights[sq] = 0f;
        }
    }

    private double computeSafeSeatY(double x, double desiredSeatY, double z) {
        // Seated player head occupies roughly [seatY + 1.1, seatY + 2.95]
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        double maxEyeY = desiredSeatY + 2.95;
        for (int y = (int) Math.floor(baseY + 1.0); y <= (int) Math.ceil(maxEyeY); y++) {
            Block b = world.getBlockAt(bx, y, bz);
            if (!b.isPassable()) {
                // Clamp seat so player's head sits cleanly below the ceiling block
                return Math.max(baseY - 0.85, (y - 2.95));
            }
        }
        return desiredSeatY;
    }

    private Material baseTileMaterial(int sq) {
        boolean light = ((sq / 8) + (sq % 8)) % 2 == 0;
        return light ? theme.getLight3d() : theme.getDark3d();
    }

    private Material tileMaterialForState(
            int sq,
            boolean isSelected,
            boolean isLegalDest,
            boolean isCapture,
            boolean isHovered,
            boolean isHoveredOwnPiece,
            boolean isCheckedKing,
            boolean isLastOrigin,
            boolean isLastDest
    ) {
        if (isCheckedKing) return Material.RED_CONCRETE;
        if (isSelected) return Material.GOLD_BLOCK;
        if (isCapture && isHovered) return Material.ORANGE_CONCRETE;
        if (isCapture) return Material.RED_CONCRETE;
        if (isLegalDest && isHovered) return Material.EMERALD_BLOCK;
        if (isLegalDest) return Material.LIME_CONCRETE;
        if (isHoveredOwnPiece) return Material.LIGHT_BLUE_CONCRETE;
        if (isLastOrigin || isLastDest) return Material.YELLOW_CONCRETE;
        return baseTileMaterial(sq);
    }

    private static float pieceScale(Piece piece) {
        return switch (piece.type()) {
            case KING -> 0.40f;
            case QUEEN -> 0.37f;
            case ROOK, BISHOP, KNIGHT -> 0.32f;
            case PAWN -> 0.26f;
        };
    }

    private static void removeEntity(Entity e) {
        if (e != null && !e.isDead()) {
            e.remove();
        }
    }
}
