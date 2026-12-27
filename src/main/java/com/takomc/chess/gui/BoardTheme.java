package com.takomc.chess.gui;

import org.bukkit.Material;

public enum BoardTheme {
    EMERALD(
            "Emerald Tournament",
            Material.SMOOTH_QUARTZ,
            Material.GREEN_CONCRETE,
            Material.POLISHED_DEEPSLATE,
            Material.WHITE_STAINED_GLASS_PANE,
            Material.GREEN_STAINED_GLASS_PANE,
            Material.EMERALD,
            "<#22C55E>"
    ),
    WALNUT(
            "Royal Walnut",
            Material.BIRCH_PLANKS,
            Material.DARK_OAK_PLANKS,
            Material.STRIPPED_DARK_OAK_WOOD,
            Material.WHITE_STAINED_GLASS_PANE,
            Material.BROWN_STAINED_GLASS_PANE,
            Material.DARK_OAK_PLANKS,
            "<#F59E0B>"
    ),
    OBSIDIAN(
            "Obsidian & Marble",
            Material.QUARTZ_BLOCK,
            Material.BLACK_CONCRETE,
            Material.CHISELED_POLISHED_BLACKSTONE,
            Material.LIGHT_GRAY_STAINED_GLASS_PANE,
            Material.BLACK_STAINED_GLASS_PANE,
            Material.OBSIDIAN,
            "<#A78BFA>"
    );

    private final String displayName;
    private final Material light3d;
    private final Material dark3d;
    private final Material frame3d;
    private final Material light2d;
    private final Material dark2d;
    private final Material icon;
    private final String accentTag;

    BoardTheme(
            String displayName,
            Material light3d,
            Material dark3d,
            Material frame3d,
            Material light2d,
            Material dark2d,
            Material icon,
            String accentTag
    ) {
        this.displayName = displayName;
        this.light3d = light3d;
        this.dark3d = dark3d;
        this.frame3d = frame3d;
        this.light2d = light2d;
        this.dark2d = dark2d;
        this.icon = icon;
        this.accentTag = accentTag;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getLight3d() {
        return light3d;
    }

    public Material getDark3d() {
        return dark3d;
    }

    public Material getFrame3d() {
        return frame3d;
    }

    public Material getLight2d() {
        return light2d;
    }

    public Material getDark2d() {
        return dark2d;
    }

    public Material getIcon() {
        return icon;
    }

    public String getAccentTag() {
        return accentTag;
    }

    public BoardTheme next() {
        return switch (this) {
            case EMERALD -> WALNUT;
            case WALNUT -> OBSIDIAN;
            case OBSIDIAN -> EMERALD;
        };
    }
}
