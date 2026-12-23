package com.siberanka.vibecore.hud;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

/**
 * One player's sidebar, on a scoreboard of its own so no other player and no
 * other objective is touched. The player's previous scoreboard comes back when
 * the sidebar is removed. When another plugin gives the player a different
 * scoreboard, that one is left alone.
 */
final class SidebarView {

    private static final String OBJECTIVE = "vibecore_hud";

    private final Player player;
    private final Scoreboard previous;
    private final Scoreboard board;
    private final Objective objective;
    private Component title;
    private List<Component> lines = List.of();

    SidebarView(Player player, Component title) {
        this.player = player;
        this.previous = player.getScoreboard();
        this.board = player.getServer().getScoreboardManager().getNewScoreboard();
        this.title = title;
        this.objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, title);
        objective.numberFormat(NumberFormat.blank());
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        player.setScoreboard(board);
    }

    /** Sends only what changed since the last update. */
    void update(Component newTitle, List<Component> newLines) {
        if (!newTitle.equals(title)) {
            objective.displayName(newTitle);
            title = newTitle;
        }
        boolean resized = newLines.size() != lines.size();
        for (int index = 0; index < newLines.size(); index++) {
            if (resized || !newLines.get(index).equals(lines.get(index))) {
                Score score = objective.getScore(entry(index));
                // the client sorts by score, highest first
                score.setScore(newLines.size() - index);
                score.customName(newLines.get(index));
            }
        }
        for (int index = newLines.size(); index < lines.size(); index++) {
            board.resetScores(entry(index));
        }
        lines = List.copyOf(newLines);
    }

    private static String entry(int index) {
        return "vibecore_line_" + index;
    }

    void close() {
        if (player.getScoreboard() == board) {
            player.setScoreboard(previous);
        }
    }
}
