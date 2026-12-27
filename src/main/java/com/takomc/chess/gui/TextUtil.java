package com.takomc.chess.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.List;

public final class TextUtil {

    public static final String PREFIX = "<#F59E0B><bold>♔ CHESS</bold></#F59E0B> <#475569>»</#475569> ";
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private TextUtil() {
    }

    public static Component mm(String input) {
        return MM.deserialize(input);
    }

    public static Component prefixed(String input) {
        return MM.deserialize(PREFIX + input);
    }

    public static Component itemText(String input) {
        return MM.deserialize(input).decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> itemLore(String... lines) {
        List<Component> result = new ArrayList<>(lines.length);
        for (String line : lines) {
            result.add(itemText(line));
        }
        return result;
    }

    public static String formatSeconds(int seconds) {
        if (seconds < 0) return "∞";
        int mins = seconds / 60;
        int secs = seconds % 60;
        return String.format("%d:%02d", mins, secs);
    }

    public static String escapeMiniMessage(String raw) {
        if (raw == null) return "";
        return MM.escapeTags(raw);
    }
}
