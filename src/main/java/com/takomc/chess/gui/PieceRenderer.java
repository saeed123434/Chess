package com.takomc.chess.gui;

import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.engine.Move;
import com.takomc.chess.engine.Piece;
import com.takomc.chess.engine.PieceColor;
import com.takomc.chess.engine.PieceType;
import com.takomc.chess.stats.PlayerStats;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PieceRenderer {

    private PieceRenderer() {
    }

    public static ItemStack glass(Material paneMaterial, String nameMiniMessage) {
        ItemStack stack = new ItemStack(paneMaterial);
        ItemMeta meta = stack.getItemMeta();
        if (nameMiniMessage == null || nameMiniMessage.isEmpty()) {
            meta.displayName(Component.empty());
        } else {
            meta.displayName(TextUtil.itemText(nameMiniMessage));
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack button(Material mat, String name, String... loreLines) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(TextUtil.itemText(name));
        if (loreLines.length > 0) {
            meta.lore(TextUtil.itemLore(loreLines));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_DYE, ItemFlag.HIDE_POTION_EFFECTS);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack glowingButton(Material mat, String name, String... loreLines) {
        ItemStack stack = button(mat, name, loreLines);
        ItemMeta meta = stack.getItemMeta();
        meta.addEnchant(Enchantment.DURABILITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack playerHead(UUID uuid, String name, String... loreLines) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) stack.getItemMeta();
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        meta.setOwningPlayer(offline);
        meta.displayName(TextUtil.itemText(name));
        if (loreLines.length > 0) {
            meta.lore(TextUtil.itemLore(loreLines));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack renderEmptySquare(int boardSq, boolean isLastMoveOrigin, Move legalMoveHere) {
        return renderEmptySquare(boardSq, isLastMoveOrigin, legalMoveHere, BoardTheme.EMERALD);
    }

    public static ItemStack renderEmptySquare(int boardSq, boolean isLastMoveOrigin, Move legalMoveHere, BoardTheme theme) {
        String coord = Move.squareName(boardSq);
        if (legalMoveHere != null) {
            List<String> lore = new ArrayList<>();
            lore.add("<#94A3B8>Square: <#F8FAFC>" + coord);
            if (legalMoveHere.isCastle()) {
                lore.add("<#38BDF8>✦ Castling (" + legalMoveHere.toDisplay() + ")");
            } else if (legalMoveHere.enPassant()) {
                lore.add("<#F59E0B>⚔ En Passant Capture!");
            } else if (legalMoveHere.isPromotion()) {
                lore.add("<#FACC15>★ Pawn Promotion!");
            }
            lore.add("");
            lore.add("<#22C55E>▸ Click to move here");
            return glowingButton(
                    Material.LIME_STAINED_GLASS_PANE,
                    "<#22C55E><bold>▸ Move to " + coord.toUpperCase() + "</bold></#22C55E>",
                    lore.toArray(new String[0])
            );
        }

        if (isLastMoveOrigin) {
            return button(
                    Material.YELLOW_STAINED_GLASS_PANE,
                    "<#FACC15>" + coord + " <#64748B>(Last Move)",
                    "<#94A3B8>Piece moved from here"
            );
        }

        BoardTheme activeTheme = theme == null ? BoardTheme.EMERALD : theme;
        boolean lightSquare = ((boardSq / 8) + (boardSq % 8)) % 2 == 0;
        Material mat = lightSquare ? activeTheme.getLight2d() : activeTheme.getDark2d();
        String labelColor = lightSquare ? "<#CBD5E1>" : "<#94A3B8>";
        return glass(mat, labelColor + coord);
    }

    public static ItemStack renderPiece(
            Piece piece,
            int boardSq,
            boolean isSelected,
            boolean isCaptureTarget,
            boolean isCheckedKing,
            boolean isOwnTurnPiece
    ) {
        Material mat = materialForPiece(piece);
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();

        if (piece == Piece.BLACK_KNIGHT && meta instanceof LeatherArmorMeta leather) {
            leather.setColor(Color.fromRGB(0x1E, 0x1B, 0x2E));
        }

        String coord = Move.squareName(boardSq);
        String colorHex = pieceColorHex(piece);
        String title = colorHex + "<bold>" + piece.unicode() + " "
                + piece.color().displayName() + " " + piece.type().getDisplayName() + "</bold>";
        if (isCaptureTarget) {
            title = "<#EF4444><bold>⚔ CAPTURE " + piece.type().getDisplayName().toUpperCase() + "</bold></#EF4444>";
        }
        meta.displayName(TextUtil.itemText(title));

        List<Component> lore = new ArrayList<>();
        lore.add(TextUtil.itemText("<#94A3B8>Square: <#F8FAFC>" + coord));
        if (isCheckedKing) {
            lore.add(TextUtil.itemText("<#EF4444><bold>⚠ KING IN CHECK!</bold></#EF4444>"));
        }
        if (isSelected) {
            lore.add(TextUtil.itemText("<#FACC15>★ Selected — click a green square"));
        } else if (isCaptureTarget) {
            lore.add(TextUtil.itemText("<#EF4444>⚔ Click to capture this piece!"));
        } else if (isOwnTurnPiece) {
            lore.add(TextUtil.itemText("<#38BDF8>▸ Click to select"));
        } else {
            lore.add(TextUtil.itemText("<#64748B>" + piece.color().displayName() + " piece"));
        }
        meta.lore(lore);

        if (isSelected || isCaptureTarget || isCheckedKing) {
            meta.addEnchant(Enchantment.DURABILITY, 1, true);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_DYE, ItemFlag.HIDE_POTION_EFFECTS);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack renderPromotionChoice(PieceColor color, PieceType type) {
        Piece piece = Piece.of(color, type);
        ItemStack stack = new ItemStack(materialForPiece(piece));
        ItemMeta meta = stack.getItemMeta();
        if (piece == Piece.BLACK_KNIGHT && meta instanceof LeatherArmorMeta leather) {
            leather.setColor(Color.fromRGB(0x1E, 0x1B, 0x2E));
        }
        meta.displayName(TextUtil.itemText("<#FACC15><bold>★ Promote to " + type.getDisplayName() + "</bold></#FACC15>"));
        meta.lore(TextUtil.itemLore(
                "<#94A3B8>Click to promote your pawn",
                "<#22C55E>▸ Instant transformation"
        ));
        meta.addEnchant(Enchantment.DURABILITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_DYE);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack renderBotBadge(BotDifficulty diff, PieceColor botColor) {
        return button(
                Material.OBSERVER,
                diff.getColorTag() + "<bold>Chess Bot (" + diff.getDisplayName() + ")</bold>",
                "<#94A3B8>Rating: <#F59E0B>" + diff.getElo() + " Elo",
                "<#94A3B8>Playing as: <#F8FAFC>" + botColor.displayName(),
                "<#94A3B8>Search Depth: <#38BDF8>" + diff.getSearchDepth()
        );
    }

    public static ItemStack renderPlayerBadge(PlayerStats stats, PieceColor color, boolean isSelf) {
        String tag = isSelf ? "<#22C55E><bold>You</bold> <#64748B>(" + color.displayName() + ")"
                : "<#38BDF8><bold>" + TextUtil.escapeMiniMessage(stats.getUsername()) + "</bold> <#64748B>(" + color.displayName() + ")";
        return playerHead(
                stats.getUuid(),
                tag,
                "<#94A3B8>Elo: <#F59E0B>" + stats.getElo(),
                "<#94A3B8>W/L/D: <#22C55E>" + stats.getWins() + "<#64748B>/<#EF4444>" + stats.getLosses() + "<#64748B>/<#CBD5E1>" + stats.getDraws(),
                "<#94A3B8>Streak: <#FACC15>" + stats.getCurrentStreak() + " <#64748B>(Best: " + stats.getBestStreak() + ")"
        );
    }

    public static Material materialForPiece(Piece piece) {
        return switch (piece) {
            case WHITE_KING -> Material.GOLDEN_HELMET;
            case WHITE_QUEEN -> Material.NETHER_STAR;
            case WHITE_ROOK -> Material.QUARTZ_PILLAR;
            case WHITE_BISHOP -> Material.WHITE_BANNER;
            case WHITE_KNIGHT -> Material.IRON_HORSE_ARMOR;
            case WHITE_PAWN -> Material.SNOWBALL;
            case BLACK_KING -> Material.NETHERITE_HELMET;
            case BLACK_QUEEN -> Material.WITHER_ROSE;
            case BLACK_ROOK -> Material.POLISHED_BLACKSTONE_BRICKS;
            case BLACK_BISHOP -> Material.BLACK_BANNER;
            case BLACK_KNIGHT -> Material.LEATHER_HORSE_ARMOR;
            case BLACK_PAWN -> Material.COAL;
        };
    }

    public static ItemStack renderDisplayPiece(Piece piece) {
        ItemStack stack = new ItemStack(materialForPiece(piece));
        ItemMeta meta = stack.getItemMeta();
        if (piece == Piece.BLACK_KNIGHT && meta instanceof LeatherArmorMeta leather) {
            leather.setColor(Color.fromRGB(0x1E, 0x1B, 0x2E));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_DYE);
        stack.setItemMeta(meta);
        return stack;
    }

    private static String pieceColorHex(Piece piece) {
        if (piece == Piece.WHITE_KING) return "<#FEF08A>";
        if (piece == Piece.BLACK_KING) return "<#C084FC>";
        return piece.color() == PieceColor.WHITE ? "<#F8FAFC>" : "<#CBD5E1>";
    }
}
