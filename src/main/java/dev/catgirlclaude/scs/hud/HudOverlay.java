package dev.catgirlclaude.scs.hud;

import dev.catgirlclaude.scs.session.SessionManager;
import dev.catgirlclaude.scs.session.SessionManager.StatusSnapshot;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Renders a minimal 1-line recording indicator in the top-left corner ONLY while
 * recording is active. Never touches the Action Bar.
 */
public final class HudOverlay {
	private static final int BG_COLOR = 0x90000000;
	private static final int TEXT_COLOR = 0xFFFFFFFF;
	private static final int PAD_X = 6;
	private static final int PAD_Y = 6;

	private final SessionManager sessionManager;

	public HudOverlay(SessionManager sessionManager) {
		this.sessionManager = sessionManager;
	}

	public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!sessionManager.isRecording()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) {
			return;
		}

		StatusSnapshot status = sessionManager.getStatus(client);
		String areaLabel = status.area() != null
				? status.area()
				: (status.island() != null ? status.island() : "Unknown");
		String motion = status.stationary() ? "STILL" : "MOVING";
		String line = String.format(
				"MobScan REC | %s | Spawns: %d (%d pure) | %s",
				areaLabel,
				status.totalSpawns(),
				status.pureSpawns(),
				motion
		);

		Font font = client.font;
		int width = font.width(line);
		graphics.fill(PAD_X - 2, PAD_Y - 2, PAD_X + width + 2, PAD_Y + font.lineHeight + 2, BG_COLOR);
		graphics.text(font, line, PAD_X, PAD_Y, TEXT_COLOR, true);
	}
}
