package com.takomc.chess.gui;

import com.takomc.chess.engine.PieceColor;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

public final class BoardHolder implements InventoryHolder {

    private final UUID matchId;
    private final UUID viewerUuid;
    private final boolean spectator;
    private PieceColor spectatorPerspective;
    private Inventory inventory;

    public BoardHolder(UUID matchId, UUID viewerUuid) {
        this(matchId, viewerUuid, false, PieceColor.WHITE);
    }

    public BoardHolder(UUID matchId, UUID viewerUuid, boolean spectator, PieceColor spectatorPerspective) {
        this.matchId = matchId;
        this.viewerUuid = viewerUuid;
        this.spectator = spectator;
        this.spectatorPerspective = spectatorPerspective;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public UUID getMatchId() {
        return matchId;
    }

    public UUID getViewerUuid() {
        return viewerUuid;
    }

    public boolean isSpectator() {
        return spectator;
    }

    public PieceColor getSpectatorPerspective() {
        return spectatorPerspective;
    }

    public void flipSpectatorPerspective() {
        this.spectatorPerspective = this.spectatorPerspective.opposite();
    }
}
