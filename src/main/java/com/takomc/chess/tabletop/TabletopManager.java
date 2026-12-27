package com.takomc.chess.tabletop;

import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.gui.BoardTheme;
import com.takomc.chess.gui.TextUtil;
import com.takomc.chess.match.ChessMatch;
import com.takomc.chess.match.MatchManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TabletopManager {

    private final Map<UUID, TabletopBoardView> boardByPlayer = new HashMap<>();
    private final Map<UUID, Location> savedReturnLocations = new HashMap<>();
    private final Set<UUID> suppressedDismounts = new HashSet<>();

    public boolean canShareBoard(Player white, Player black) {
        if (white == null || black == null || !white.isOnline() || !black.isOnline()) return false;
        if (!white.getWorld().equals(black.getWorld())) return false;
        return white.getLocation().distanceSquared(black.getLocation()) <= TabletopGeometry.SHARED_BOARD_MAX_DIST_SQ;
    }

    public void spawnSharedBoard(ChessMatch match, Player white, Player black, BoardTheme theme, String headerTitle, int turnLimitSeconds) {
        despawnForPlayer(white.getUniqueId(), true);
        despawnForPlayer(black.getUniqueId(), true);

        saveReturnLocation(white);
        saveReturnLocation(black);

        Location wLoc = white.getLocation();
        Location bLoc = black.getLocation();
        Location midpoint = new Location(
                wLoc.getWorld(),
                (wLoc.getX() + bLoc.getX()) * 0.5,
                Math.max(wLoc.getY(), bLoc.getY()),
                (wLoc.getZ() + bLoc.getZ()) * 0.5
        );
        TabletopGeometry.CardinalFacing facing = TabletopGeometry.CardinalFacing.fromYaw(wLoc.getYaw());

        TabletopBoardView shared = new TabletopBoardView(
                match.getMatchId(), true, PieceColor.WHITE, theme, midpoint, facing
        );
        shared.spawn();
        boardByPlayer.put(white.getUniqueId(), shared);
        boardByPlayer.put(black.getUniqueId(), shared);

        boolean lowW = shared.seatPlayer(white, PieceColor.WHITE);
        boolean lowB = shared.seatPlayer(black, PieceColor.BLACK);
        if (lowW) warnLowCeiling(white);
        if (lowB) warnLowCeiling(black);

        shared.render(match, headerTitle, turnLimitSeconds);
    }

    public void spawnSoloBoard(ChessMatch match, Player owner, BoardTheme theme, String headerTitle, int turnLimitSeconds) {
        UUID uid = owner.getUniqueId();
        PieceColor perspective = match.getColorOf(uid);
        if (perspective == null) return;

        // If owner was previously on a shared board, detach only them (leave opponent's view intact!)
        detachPlayerOnly(uid, true);
        saveReturnLocation(owner);

        Location loc = owner.getLocation();
        TabletopGeometry.CardinalFacing facing = TabletopGeometry.CardinalFacing.fromYaw(loc.getYaw());
        TabletopBoardView view = new TabletopBoardView(
                match.getMatchId(), false, perspective, theme, loc, facing
        );
        view.spawn();
        boardByPlayer.put(uid, view);

        boolean low = view.seatPlayer(owner, perspective);
        if (low) warnLowCeiling(owner);

        view.render(match, headerTitle, turnLimitSeconds);
    }

    public void playMoveParticlesForMatch(ChessMatch match, Move move, boolean isCapture, boolean isCheck) {
        for (TabletopBoardView v : uniqueBoardsForMatch(match)) {
            v.playMoveParticles(move, isCapture, isCheck);
        }
    }

    public void playVictoryParticlesForMatch(ChessMatch match) {
        for (TabletopBoardView v : uniqueBoardsForMatch(match)) {
            v.playVictoryParticles();
        }
    }

    private Set<TabletopBoardView> uniqueBoardsForMatch(ChessMatch match) {
        Set<TabletopBoardView> unique = new HashSet<>();
        if (match.getWhiteUuid() != null) {
            TabletopBoardView v = boardByPlayer.get(match.getWhiteUuid());
            if (v != null) unique.add(v);
        }
        if (match.getBlackUuid() != null) {
            TabletopBoardView v = boardByPlayer.get(match.getBlackUuid());
            if (v != null) unique.add(v);
        }
        return unique;
    }

    public boolean hasBoard(UUID playerUuid) {
        return boardByPlayer.containsKey(playerUuid);
    }

    public TabletopBoardView getBoard(UUID playerUuid) {
        return boardByPlayer.get(playerUuid);
    }

    public boolean isChessSeatEntity(UUID entityUuid) {
        for (TabletopBoardView view : new HashSet<>(boardByPlayer.values())) {
            if (view.hasSeatEntity(entityUuid)) {
                return true;
            }
        }
        return false;
    }

    public boolean isDismountSuppressed(UUID playerUuid) {
        return suppressedDismounts.contains(playerUuid);
    }

    public int raycastClickedSquare(Player player) {
        TabletopBoardView view = boardByPlayer.get(player.getUniqueId());
        if (view == null) return -1;
        return view.raycastPlayer(player);
    }

    public void handleManualDismount(Player player) {
        UUID uid = player.getUniqueId();
        TabletopBoardView view = boardByPlayer.get(uid);
        if (view == null) return;
        // Remove their seat and safely teleport them back to their saved ground spot
        view.removeSeat(uid);
        restoreReturnLocation(player);
        player.sendMessage(TextUtil.prefixed(
                "<#FACC15>Stood down from overhead view. "
                        + "<click:run_command:'/chess recenter'><#22C55E><bold>[Sit Overhead]</bold></#22C55E></click> "
                        + "<click:run_command:'/chess view'><#38BDF8><bold>[Switch to 2D GUI]</bold></#38BDF8></click>"
        ));
    }

    public void refreshForMatch(ChessMatch match, String headerTitle, int turnLimitSeconds) {
        Set<TabletopBoardView> unique = new HashSet<>();
        if (match.getWhiteUuid() != null) {
            TabletopBoardView v = boardByPlayer.get(match.getWhiteUuid());
            if (v != null) unique.add(v);
        }
        if (match.getBlackUuid() != null) {
            TabletopBoardView v = boardByPlayer.get(match.getBlackUuid());
            if (v != null) unique.add(v);
        }
        for (TabletopBoardView v : unique) {
            v.render(match, headerTitle, turnLimitSeconds);
        }
    }

    public void tickHoverAll(MatchManager matchManager, int turnLimitSeconds) {
        if (boardByPlayer.isEmpty()) return;
        Set<TabletopBoardView> dirtyBoards = new HashSet<>();
        Map<TabletopBoardView, ChessMatch> boardMatches = new HashMap<>();

        for (Map.Entry<UUID, TabletopBoardView> entry : boardByPlayer.entrySet()) {
            UUID uid = entry.getKey();
            TabletopBoardView view = entry.getValue();
            ChessMatch match = matchManager.getMatchById(view.getMatchId());
            if (match == null || match.isEnded()) continue;
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) continue;
            if (view.updateHover(p, match, turnLimitSeconds)) {
                dirtyBoards.add(view);
                boardMatches.put(view, match);
            }
        }

        for (TabletopBoardView dirty : dirtyBoards) {
            ChessMatch m = boardMatches.get(dirty);
            if (m != null) {
                dirty.render(m, matchManager.buildBoardHeaderTitle(m), turnLimitSeconds);
            }
        }
    }

    public void despawnForPlayer(UUID uid, boolean restoreGround) {
        detachPlayerOnly(uid, restoreGround);
    }

    public void despawnMatch(ChessMatch match) {
        if (match.getWhiteUuid() != null) detachPlayerOnly(match.getWhiteUuid(), true);
        if (match.getBlackUuid() != null) detachPlayerOnly(match.getBlackUuid(), true);
    }

    public void despawnAll() {
        for (UUID uid : new HashSet<>(boardByPlayer.keySet())) {
            detachPlayerOnly(uid, true);
        }
        for (UUID uid : new HashSet<>(savedReturnLocations.keySet())) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null) {
                restoreReturnLocation(p);
            }
        }
        savedReturnLocations.clear();
        boardByPlayer.clear();
    }

    private void detachPlayerOnly(UUID uid, boolean restoreGround) {
        TabletopBoardView view = boardByPlayer.remove(uid);
        suppressedDismounts.add(uid);
        try {
            if (view != null) {
                view.removeViewer(uid);
                if (view.getViewers().isEmpty()) {
                    view.despawn();
                }
            }
            if (restoreGround) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null) {
                    restoreReturnLocation(p);
                } else {
                    savedReturnLocations.remove(uid);
                }
            }
        } finally {
            suppressedDismounts.remove(uid);
        }
    }

    private void saveReturnLocation(Player player) {
        savedReturnLocations.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
    }

    private void restoreReturnLocation(Player player) {
        Location ret = savedReturnLocations.remove(player.getUniqueId());
        if (ret != null && player.isOnline() && ret.getWorld() != null) {
            player.setFallDistance(0f);
            player.teleport(ret);
        }
    }

    private void warnLowCeiling(Player player) {
        player.sendMessage(TextUtil.prefixed(
                "<#FACC15>Low ceiling detected above you — seat lowered. For the best overhead view, step into an open spot or use <#38BDF8>/chess view<#FACC15>."
        ));
    }
}
