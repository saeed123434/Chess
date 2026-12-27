# Chess

> Playable 3D Overhead & 2D GUI Chess minigame for Paper 1.20.1 with async Alpha-Beta Bot AI, Elo ratings, win streaks, live spectating, and SQLite leaderboards.

**Version:** `1.0.0` · **Platform:** `Paper 1.20+` · **Java:** `17+` · **Source Files:** `31 main / 5 test`

---

## How It Works

Players open a centralized `/chess` Hub GUI to duel online players, challenge a built-in async AI bot across 4 tiers, spectate active games, inspect personal stats, or browse multi-mode leaderboards. Matches default to an **Overhead 3D Tabletop** (`BlockDisplay` + `ItemDisplay` + `TextDisplay` + exact ray-plane intersection clicking with a 10 FPS hover cursor, zero inventory touched, and shared opposing seats when dueling nearby), with instant 1-click switching to a **2D Split-Inventory Chest GUI** backed by crash-safe inventory snapshots. A self-contained Java chess engine enforces all FIDE rules (Check, Checkmate, Stalemate, Castling, En Passant, 4-piece Promotion, 50-move, 3-fold repetition, insufficient material), while Elo ratings ($K=32$), win streaks, and leaderboards persist asynchronously in SQLite (`plugins/Chess/data.db`).

## Key Features

- **Centralized `/chess` Hub GUI:** Duel a Player, Challenge a Bot, Live Spectate, Personal Stats head, Leaderboards, Board Style toggle (3D / 2D), and 3 Board Themes (*Emerald*, *Royal Walnut*, *Obsidian & Marble*).
- **Overhead 3D Tabletop Mode:** `3.2 × 3.2` floating 3D chessboard with `a–h`/`1–8` rim labels, overhead camera seats for both players (shared opposing board when within 16 blocks), ray-plane clicking, live hover highlights, capture/check/victory particles, and zero inventory changes.
- **2D Chest GUI Mode:** Full 8×8 board across 54-slot chest + top 2 inventory rows (hotbar left untouched), column 8 controls, inline promotion bar, and crash-safe YAML inventory backup/restore.
- **Built-in Async Bot AI:** Negamax + Alpha-Beta Pruning + Piece-Square Tables + quiescence search across Easy (600), Medium (1000), Hard (1400), and Master (1800) tiers, plus `/chess undo` in unranked Bot games.
- **Live Spectating:** `/chess spectate [player]` with live move updates and White/Black perspective flipping.
- **Elo, Streaks & SQLite:** Standard Elo ($K=32$), automatic `current_streak`/`best_streak`, and 54-slot Leaderboard GUI toggling Top Elo, Top Win Streaks, and Most Wins.

## Commands

| Command | Usage | Description |
| :--- | :--- | :--- |
| `/chess` | `/chess [duel <player>|accept <player>|deny <player>|bot <tier>|spectate [player]|view|recenter|undo|resume|resign|reload]` | Open the Chess hub, spectate live matches, or manage duels and active games. |

## Permissions

| Permission Node | Default | Description |
| :--- | :---: | :--- |
| `chess.play` | `true` | Allows playing Chess, challenging bots, viewing stats, and viewing leaderboards. |
| `chess.admin` | `op` | Allows reloading Chess configuration. |

## Configuration & Integrations

- SQLite (`data.db` / WAL mode)
- `config.yml` sections: `elo`, `match`

## Build & Installation

```bash
mvn clean package
```

1. Copy the compiled JAR from `target/` into your server's `plugins/` folder.
2. Restart the server to generate default configuration files.

---

*Part of the **TakoMC / Sitako** custom Minecraft plugin suite.*
