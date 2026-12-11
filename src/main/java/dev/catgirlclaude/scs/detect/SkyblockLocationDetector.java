package dev.catgirlclaude.scs.detect;

import dev.catgirlclaude.scs.parser.SkyblockNametagParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Passively reads the client's sidebar Scoreboard and Tab List entries
 * to extract Hypixel SkyBlock sub-area (⏣ ...) and island (Area: ...).
 */
public final class SkyblockLocationDetector {

	public String detectArea(Minecraft client) {
		if (client == null || client.level == null) {
			return null;
		}
		Scoreboard scoreboard = client.level.getScoreboard();
		Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (sidebar == null) {
			return null;
		}
		for (PlayerScoreEntry entry : scoreboard.listPlayerScores(sidebar)) {
			if (entry.isHidden()) {
				continue;
			}
			PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
			String line = PlayerTeam.formatNameForTeam(team, entry.ownerName()).getString();
			String area = SkyblockNametagParser.extractAreaFromScoreboardLine(line);
			if (area != null) {
				return area;
			}
		}
		return null;
	}

	public String detectIsland(Minecraft client) {
		if (client == null) {
			return null;
		}
		ClientPacketListener connection = client.getConnection();
		if (connection == null) {
			return null;
		}
		for (PlayerInfo info : connection.getOnlinePlayers()) {
			Component tabDisplay = info.getTabListDisplayName();
			String line = tabDisplay != null ? tabDisplay.getString() : info.getProfile().name();
			String island = SkyblockNametagParser.extractIslandFromTabLine(line);
			if (island != null) {
				return island;
			}
		}
		return null;
	}
}
