package com.takomc.chess;

import com.takomc.chess.ai.BotDifficulty;
import com.takomc.chess.gui.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class ChessCommand implements CommandExecutor, TabCompleter {

    private final ChessPlugin plugin;

    public ChessCommand(ChessPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("chess.admin")) {
                sender.sendMessage(TextUtil.prefixed("<#EF4444>You do not have permission to reload Chess.</#EF4444>"));
                return true;
            }
            plugin.reloadConfig();
            sender.sendMessage(TextUtil.prefixed("<#22C55E>Chess configuration reloaded!</#22C55E>"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.prefixed("<#EF4444>Only players can open the Chess GUI. Use /chess reload from console.</#EF4444>"));
            return true;
        }

        if (!player.hasPermission("chess.play")) {
            player.sendMessage(TextUtil.prefixed("<#EF4444>You do not have permission to play Chess.</#EF4444>"));
            return true;
        }

        if (args.length == 0) {
            if (plugin.getMatchManager().isInMatch(player.getUniqueId())) {
                plugin.getMatchManager().resumeMatch(player);
            } else {
                plugin.getMenuManager().openHub(player);
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "duel" -> {
                if (args.length < 2) {
                    plugin.getMenuManager().openDuelSelector(player, 0);
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null || !player.canSee(target)) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>Player '" + TextUtil.escapeMiniMessage(args[1]) + "' is not online.</#EF4444>"));
                    return true;
                }
                plugin.getMatchManager().sendDuelInvite(player, target);
            }
            case "accept" -> {
                if (args.length < 2) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>Usage: /chess accept <player></#EF4444>"));
                    return true;
                }
                plugin.getMatchManager().acceptDuel(player, args[1]);
            }
            case "deny" -> {
                if (args.length < 2) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>Usage: /chess deny <player></#EF4444>"));
                    return true;
                }
                plugin.getMatchManager().denyDuel(player, args[1]);
            }
            case "bot" -> {
                if (args.length < 2) {
                    plugin.getMenuManager().openBotDifficulty(player);
                    return true;
                }
                BotDifficulty diff = switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "easy" -> BotDifficulty.EASY;
                    case "medium", "med" -> BotDifficulty.MEDIUM;
                    case "hard" -> BotDifficulty.HARD;
                    case "master" -> BotDifficulty.MASTER;
                    default -> null;
                };
                if (diff == null) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>Choose bot tier: easy, medium, hard, or master.</#EF4444>"));
                    return true;
                }
                plugin.getMatchManager().startBotMatch(player, diff);
            }
            case "undo" -> plugin.getMatchManager().undoBotMove(player);
            case "spectate", "watch" -> {
                if (args.length < 2) {
                    plugin.getMenuManager().openSpectateSelector(player, 0);
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null || !player.canSee(target)) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>Player '" + TextUtil.escapeMiniMessage(args[1]) + "' is not online.</#EF4444>"));
                    return true;
                }
                plugin.getMatchManager().startSpectatingPlayer(player, target);
            }
            case "view", "mode" -> plugin.getMatchManager().switchBoardModeMidMatch(player);
            case "recenter" -> {
                if (!plugin.getMatchManager().recenter3dBoard(player)) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>You are not in an active Chess match.</#EF4444>"));
                }
            }
            case "draw" -> plugin.getMatchManager().offerOrAcceptDrawCommand(player);
            case "promote" -> {
                if (args.length < 2) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>Usage: /chess promote <queen|rook|bishop|knight></#EF4444>"));
                    return true;
                }
                plugin.getMatchManager().handlePromotionCommand(player, args[1]);
            }
            case "resume" -> {
                if (!plugin.getMatchManager().resumeMatch(player)) {
                    player.sendMessage(TextUtil.prefixed("<#94A3B8>You do not have an active Chess match. Opening Hub...</#94A3B8>"));
                    plugin.getMenuManager().openHub(player);
                }
            }
            case "resign" -> {
                if (!plugin.getMatchManager().resignMatch(player)) {
                    player.sendMessage(TextUtil.prefixed("<#EF4444>You are not currently in a Chess match.</#EF4444>"));
                }
            }
            default -> player.sendMessage(TextUtil.prefixed(
                    "<#94A3B8>Usage: <#F8FAFC>/chess <#64748B>| <#F8FAFC>/chess duel <player> <#64748B>| <#F8FAFC>/chess spectate [player] <#64748B>| <#F8FAFC>/chess view <#64748B>| <#F8FAFC>/chess resign"
            ));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> subs = new ArrayList<>(List.of("duel", "accept", "deny", "bot", "spectate", "view", "recenter", "draw", "undo", "resume", "resign"));
            if (sender.hasPermission("chess.admin")) {
                subs.add("reload");
            }
            subs.removeIf(s -> !s.startsWith(prefix));
            return subs;
        }

        if (args.length == 2 && sender instanceof Player player) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("duel")) {
                List<String> names = new ArrayList<>();
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getUniqueId().equals(player.getUniqueId())) continue;
                    if (!player.canSee(online)) continue;
                    if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        names.add(online.getName());
                    }
                }
                return names;
            }
            if (sub.equals("spectate") || sub.equals("watch")) {
                List<String> active = new ArrayList<>(plugin.getMatchManager().getActivePlayerNames());
                active.removeIf(n -> !n.toLowerCase(Locale.ROOT).startsWith(prefix));
                return active;
            }
            if (sub.equals("accept") || sub.equals("deny")) {
                List<String> challengers = new ArrayList<>(plugin.getMatchManager().getPendingChallengerNames(player.getUniqueId()));
                challengers.removeIf(n -> !n.toLowerCase(Locale.ROOT).startsWith(prefix));
                return challengers;
            }
            if (sub.equals("bot")) {
                List<String> tiers = new ArrayList<>(List.of("easy", "medium", "hard", "master"));
                tiers.removeIf(t -> !t.startsWith(prefix));
                return tiers;
            }
            if (sub.equals("promote")) {
                List<String> opts = new ArrayList<>(List.of("queen", "rook", "bishop", "knight"));
                opts.removeIf(o -> !o.startsWith(prefix));
                return opts;
            }
        }

        return Collections.emptyList();
    }
}
