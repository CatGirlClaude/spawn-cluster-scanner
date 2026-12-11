package dev.catgirlclaude.scs.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.catgirlclaude.scs.session.EventRecords.CensusEvent;
import dev.catgirlclaude.scs.session.SessionManager;
import dev.catgirlclaude.scs.session.SessionManager.SessionSummary;
import dev.catgirlclaude.scs.session.SessionManager.StartResult;
import dev.catgirlclaude.scs.session.SessionManager.StatusSnapshot;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * Registers client-side /mobscan commands so they operate strictly locally
 * without interfering with Hypixel server commands.
 */
public final class MobScanCommands {
	private final SessionManager sessionManager;

	public MobScanCommands(SessionManager sessionManager) {
		this.sessionManager = sessionManager;
	}

	public void register(
			CommandDispatcher<FabricClientCommandSource> dispatcher,
			CommandBuildContext buildContext
	) {
		dispatcher.register(ClientCommands.literal("mobscan")
				.then(ClientCommands.literal("start")
						.executes(ctx -> handleStart(ctx.getSource(), null))
						.then(ClientCommands.argument("label", StringArgumentType.greedyString())
								.executes(ctx -> handleStart(ctx.getSource(),
										StringArgumentType.getString(ctx, "label")))))
				.then(ClientCommands.literal("stop")
						.executes(ctx -> handleStop(ctx.getSource())))
				.then(ClientCommands.literal("status")
						.executes(ctx -> handleStatus(ctx.getSource())))
				.then(ClientCommands.literal("note")
						.then(ClientCommands.argument("text", StringArgumentType.greedyString())
								.executes(ctx -> handleNote(ctx.getSource(),
										StringArgumentType.getString(ctx, "text")))))
				.then(ClientCommands.literal("snapshot")
						.executes(ctx -> handleSnapshot(ctx.getSource()))));
	}

	private int handleStart(FabricClientCommandSource source, String label) {
		StartResult result = sessionManager.startSession(source.getClient(), label);
		if (!result.started()) {
			source.sendError(Component.literal("[MobScan] " + result.message()));
			return 0;
		}
		StatusSnapshot status = sessionManager.getStatus(source.getClient());
		source.sendFeedback(Component.literal(String.format(
				"[MobScan] Recording STARTED | Island: %s | Area: %s",
				nullToUnknown(status.island()), nullToUnknown(status.area())))
				.withStyle(ChatFormatting.GREEN));
		source.sendFeedback(Component.literal("[MobScan] File: " + result.filePath().toAbsolutePath())
				.withStyle(ChatFormatting.GRAY));
		return 1;
	}

	private int handleStop(FabricClientCommandSource source) {
		SessionSummary summary = sessionManager.stopSession(source.getClient(), "manual", true);
		if (summary == null) {
			source.sendError(Component.literal("[MobScan] Recording is not active."));
			return 0;
		}
		return 1;
	}

	private int handleStatus(FabricClientCommandSource source) {
		StatusSnapshot status = sessionManager.getStatus(source.getClient());
		String state = status.recording() ? "ON" : "OFF";
		String motion = status.stationary() ? "STILL" : "MOVING";
		String elapsed = status.recording() ? SessionManager.formatDuration(status.elapsedMs()) : "0m 00s";
		source.sendFeedback(Component.literal(String.format(
				"[MobScan] Status: %s | Island: %s | Area: %s | Elapsed: %s | Spawns: %d (%d pure) | %s (%.2fb/s)",
				state,
				nullToUnknown(status.island()),
				nullToUnknown(status.area()),
				elapsed,
				status.totalSpawns(),
				status.pureSpawns(),
				motion,
				status.moved1s()))
				.withStyle(status.recording() ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		if (status.filePath() != null) {
			source.sendFeedback(Component.literal("[MobScan] File: " + status.filePath().toAbsolutePath())
					.withStyle(ChatFormatting.GRAY));
		}
		return 1;
	}

	private int handleNote(FabricClientCommandSource source, String text) {
		if (!sessionManager.isRecording()) {
			source.sendError(Component.literal("[MobScan] Recording is not active. Run /mobscan start first."));
			return 0;
		}
		if (sessionManager.writeNote(source.getClient(), text)) {
			source.sendFeedback(Component.literal("[MobScan] Note logged: " + text.trim())
					.withStyle(ChatFormatting.AQUA));
			return 1;
		}
		source.sendError(Component.literal("[MobScan] Note text cannot be blank."));
		return 0;
	}

	private int handleSnapshot(FabricClientCommandSource source) {
		if (!sessionManager.isRecording()) {
			source.sendError(Component.literal("[MobScan] Recording is not active. Run /mobscan start first."));
			return 0;
		}
		CensusEvent census = sessionManager.writeManualSnapshot(source.getClient());
		if (census == null) {
			source.sendError(Component.literal("[MobScan] Failed to capture snapshot."));
			return 0;
		}
		int totalLoaded = census.mobs != null ? census.mobs.size() : 0;
		StringBuilder countsText = new StringBuilder();
		if (census.counts != null && !census.counts.isEmpty()) {
			boolean first = true;
			for (Map.Entry<String, Integer> entry : census.counts.entrySet()) {
				if (!first) {
					countsText.append(", ");
				}
				countsText.append(entry.getKey()).append("=").append(entry.getValue());
				first = false;
			}
		} else {
			countsText.append("none");
		}
		source.sendFeedback(Component.literal(String.format(
				"[MobScan] Snapshot logged (%d loaded mobs): %s", totalLoaded, countsText))
				.withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static String nullToUnknown(String value) {
		return value != null && !value.isBlank() ? value : "Unknown";
	}
}
