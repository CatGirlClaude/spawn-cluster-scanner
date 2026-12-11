package dev.catgirlclaude.scs.session;

import dev.catgirlclaude.scs.detect.MobTagMatcher;
import dev.catgirlclaude.scs.detect.MobTagMatcher.TagCandidate;
import dev.catgirlclaude.scs.detect.PlayerMovementTracker;
import dev.catgirlclaude.scs.detect.SkyblockLocationDetector;
import dev.catgirlclaude.scs.parser.SkyblockNametagParser;
import dev.catgirlclaude.scs.parser.SkyblockNametagParser.ParsedNametag;
import dev.catgirlclaude.scs.session.EventRecords.CensusEvent;
import dev.catgirlclaude.scs.session.EventRecords.CensusMobEntry;
import dev.catgirlclaude.scs.session.EventRecords.DespawnEvent;
import dev.catgirlclaude.scs.session.EventRecords.NoteEvent;
import dev.catgirlclaude.scs.session.EventRecords.SessionEndEvent;
import dev.catgirlclaude.scs.session.EventRecords.SessionStartEvent;
import dev.catgirlclaude.scs.session.EventRecords.SpawnEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Coordinates capture sessions, delayed SkyBlock nametag resolution,
 * periodic censuses, and automatic stop on disconnects or island/world transitions.
 * Recording is strictly OFF by default until started manually via /mobscan start.
 */
public final class SessionManager {
	public static final int NAMETAG_TIMEOUT_TICKS = 15;
	public static final int CENSUS_INTERVAL_TICKS = 100;
	public static final double OUT_OF_RANGE_DESPAWN_DIST = 52.0;

	private static final DateTimeFormatter FILE_TS_FORMAT =
			DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private final PlayerMovementTracker movementTracker = new PlayerMovementTracker();
	private final SkyblockLocationDetector locationDetector = new SkyblockLocationDetector();
	private final MobTagMatcher tagMatcher = new MobTagMatcher();

	private long clientTick = 0L;
	private ActiveSession activeSession = null;

	public record StartResult(boolean started, String message, Path filePath) {
	}

	public record SessionSummary(
			Path filePath,
			long durationMs,
			String reason,
			int totalSpawns,
			int pureSpawns,
			Map<String, Integer> mobCounts
	) {
	}

	public record StatusSnapshot(
			boolean recording,
			String island,
			String area,
			long elapsedMs,
			int totalSpawns,
			int pureSpawns,
			boolean stationary,
			double moved1s,
			Path filePath
	) {
	}

	private static final class PendingMob {
		final int entityId;
		final String entityType;
		final String island;
		final String area;
		final double x;
		final double y;
		final double z;
		final long spawnTs;
		final long spawnTick;
		final double playerX;
		final double playerY;
		final double playerZ;
		final double playerDist;
		final double playerMoved1s;
		final boolean stationary;
		String carriedBlock;

		PendingMob(
				int entityId,
				String entityType,
				String island,
				String area,
				double x,
				double y,
				double z,
				long spawnTs,
				long spawnTick,
				double playerX,
				double playerY,
				double playerZ,
				double playerDist,
				double playerMoved1s,
				boolean stationary,
				String carriedBlock
		) {
			this.entityId = entityId;
			this.entityType = entityType;
			this.island = island;
			this.area = area;
			this.x = x;
			this.y = y;
			this.z = z;
			this.spawnTs = spawnTs;
			this.spawnTick = spawnTick;
			this.playerX = playerX;
			this.playerY = playerY;
			this.playerZ = playerZ;
			this.playerDist = playerDist;
			this.playerMoved1s = playerMoved1s;
			this.stationary = stationary;
			this.carriedBlock = carriedBlock;
		}
	}

	private static final class LoggedMob {
		final int entityId;
		final String entityType;
		final String name;
		final Integer level;
		final double spawnX;
		final double spawnY;
		final double spawnZ;

		LoggedMob(
				int entityId,
				String entityType,
				String name,
				Integer level,
				double spawnX,
				double spawnY,
				double spawnZ
		) {
			this.entityId = entityId;
			this.entityType = entityType;
			this.name = name;
			this.level = level;
			this.spawnX = spawnX;
			this.spawnY = spawnY;
			this.spawnZ = spawnZ;
		}
	}

	private static final class ActiveSession {
		final ClientLevel level;
		final JsonlWriter writer;
		final String label;
		final long startTs;
		final Set<Integer> preExisting = new HashSet<>();
		final Map<Integer, PendingMob> pendingSpawns = new LinkedHashMap<>();
		final Map<Integer, LoggedMob> loggedSpawns = new HashMap<>();
		final Map<String, Integer> mobTypeCounts = new TreeMap<>();

		String sessionIsland;
		String lastArea;
		int totalSpawns = 0;
		int pureSpawns = 0;
		int ticksSinceLastCensus = 0;

		ActiveSession(
				ClientLevel level,
				JsonlWriter writer,
				String label,
				String sessionIsland,
				String lastArea,
				long startTs
		) {
			this.level = level;
			this.writer = writer;
			this.label = label;
			this.sessionIsland = sessionIsland;
			this.lastArea = lastArea;
			this.startTs = startTs;
		}
	}

	public boolean isRecording() {
		return activeSession != null;
	}

	public PlayerMovementTracker getMovementTracker() {
		return movementTracker;
	}

	public StartResult startSession(Minecraft client, String label) {
		if (activeSession != null) {
			return new StartResult(false, "MobScan is already recording.", activeSession.writer.getPath());
		}
		if (client == null || client.level == null || client.player == null) {
			return new StartResult(false, "Cannot start MobScan outside a world.", null);
		}

		ClientLevel level = client.level;
		String island = locationDetector.detectIsland(client);
		String area = locationDetector.detectArea(client);

		String cleanLabel = (label != null && !label.isBlank()) ? label.trim() : null;
		String suffixInput = cleanLabel != null
				? cleanLabel
				: (island != null ? island : (area != null ? area : "unknown"));
		String safeSuffix = SkyblockNametagParser.sanitizeFilenameSegment(suffixInput);
		String tsPart = FILE_TS_FORMAT.format(LocalDateTime.now());
		Path dir = client.gameDirectory.toPath().resolve("mobscanner");
		Path filePath = resolveUniquePath(dir, tsPart + "_" + safeSuffix);

		JsonlWriter writer;
		try {
			writer = new JsonlWriter(filePath);
		} catch (IOException e) {
			return new StartResult(false, "Failed to open log file: " + e.getMessage(), null);
		}

		long now = System.currentTimeMillis();
		ActiveSession session = new ActiveSession(level, writer, cleanLabel, island, area, now);
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof Mob) {
				session.preExisting.add(entity.getId());
			}
		}

		this.activeSession = session;
		session.writer.writeEvent(new SessionStartEvent(
				now,
				cleanLabel,
				island,
				area,
				playerPos(client.player)
		));
		writeCensus(client, session, island, area);

		return new StartResult(true, "MobScan started", filePath);
	}

	private static Path resolveUniquePath(Path dir, String baseName) {
		Path candidate = dir.resolve(baseName + ".jsonl");
		int counter = 2;
		while (Files.exists(candidate)) {
			candidate = dir.resolve(baseName + "_" + counter + ".jsonl");
			counter++;
		}
		return candidate;
	}

	public SessionSummary stopSession(Minecraft client, String reason, boolean notifyChat) {
		return stopSession(client, reason, notifyChat, null);
	}

	private SessionSummary stopSession(
			Minecraft client,
			String reason,
			boolean notifyChat,
			String customBanner
	) {
		ActiveSession session = this.activeSession;
		if (session == null) {
			return null;
		}

		if ("manual".equals(reason) && session.level != null && !session.pendingSpawns.isEmpty()) {
			List<TagCandidate> candidates = tagMatcher.collectCandidates(session.level);
			List<PendingMob> toResolve = new ArrayList<>(session.pendingSpawns.values());
			for (PendingMob pending : toResolve) {
				Entity liveEntity = session.level.getEntity(pending.entityId);
				if (liveEntity instanceof Mob liveMob) {
					if (pending.carriedBlock == null) {
						pending.carriedBlock = readCarriedBlock(liveMob);
					}
					TagCandidate match = tagMatcher.findBestMatch(liveMob, candidates);
					if (match != null) {
						emitSpawn(session, pending, match.parsed(), true, true);
						session.pendingSpawns.remove(pending.entityId);
					}
				}
			}
			session.pendingSpawns.clear();
		} else {
			session.pendingSpawns.clear();
		}

		long now = System.currentTimeMillis();
		session.writer.writeEvent(new SessionEndEvent(
				now,
				reason,
				session.totalSpawns,
				session.pureSpawns
		));
		session.writer.close();

		SessionSummary summary = new SessionSummary(
				session.writer.getPath(),
				Math.max(0L, now - session.startTs),
				reason,
				session.totalSpawns,
				session.pureSpawns,
				Collections.unmodifiableMap(new TreeMap<>(session.mobTypeCounts))
		);
		this.activeSession = null;

		if (notifyChat) {
			sendSummaryToChat(client, summary, customBanner);
		}
		return summary;
	}

	public void onEntityLoad(Entity entity, ClientLevel level, Minecraft client) {
		ActiveSession session = this.activeSession;
		if (session == null || level != session.level || !(entity instanceof Mob mob)) {
			return;
		}
		int id = mob.getId();
		if (session.preExisting.contains(id)
				|| session.pendingSpawns.containsKey(id)
				|| session.loggedSpawns.containsKey(id)) {
			return;
		}

		double x = mob.getX();
		double y = mob.getY();
		double z = mob.getZ();
		long spawnTs = System.currentTimeMillis();
		long spawnTick = this.clientTick;

		double playerX = 0.0;
		double playerY = 0.0;
		double playerZ = 0.0;
		double playerDist = 0.0;
		LocalPlayer player = client != null ? client.player : null;
		if (player != null) {
			playerX = player.getX();
			playerY = player.getY();
			playerZ = player.getZ();
			playerDist = distance(x, y, z, playerX, playerY, playerZ);
		}

		String entityType = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
		String island = locationDetector.detectIsland(client);
		if (island == null) {
			island = session.sessionIsland;
		}
		String area = locationDetector.detectArea(client);
		if (area == null) {
			area = session.lastArea;
		}

		PendingMob pending = new PendingMob(
				id,
				entityType,
				island,
				area,
				x,
				y,
				z,
				spawnTs,
				spawnTick,
				playerX,
				playerY,
				playerZ,
				playerDist,
				movementTracker.getMoved1s(),
				movementTracker.isStationary(),
				readCarriedBlock(mob)
		);
		session.pendingSpawns.put(id, pending);
	}

	public void onEntityUnload(Entity entity, ClientLevel level, Minecraft client) {
		ActiveSession session = this.activeSession;
		if (session == null || level != session.level || entity == null) {
			return;
		}
		int id = entity.getId();
		session.preExisting.remove(id);

		PendingMob pending = session.pendingSpawns.remove(id);
		if (pending != null) {
			ParsedNametag parsed = null;
			boolean resolved = false;
			if (entity instanceof Mob mob) {
				if (pending.carriedBlock == null) {
					pending.carriedBlock = readCarriedBlock(mob);
				}
				List<TagCandidate> candidates = tagMatcher.collectCandidates(level);
				TagCandidate match = tagMatcher.findBestMatch(mob, candidates);
				if (match != null) {
					parsed = match.parsed();
					resolved = true;
				}
			}
			emitSpawn(session, pending, parsed, resolved, false);
			String mobName = parsed != null ? parsed.name() : null;
			emitDespawn(session, id, mobName, pending.x, pending.y, pending.z, entity, client);
			return;
		}

		LoggedMob logged = session.loggedSpawns.remove(id);
		if (logged != null) {
			emitDespawn(session, id, logged.name, logged.spawnX, logged.spawnY, logged.spawnZ, entity, client);
		}
	}

	public void onClientTick(Minecraft client) {
		movementTracker.tick(client);
		clientTick++;

		ActiveSession session = this.activeSession;
		if (session == null) {
			return;
		}

		if (client == null || client.level == null || client.player == null) {
			stopSession(client, "disconnect", true, "[MobScan] Disconnected — recording auto-stopped.");
			return;
		}

		if (client.level != session.level) {
			stopSession(client, "world_change", true, "[MobScan] World/dimension changed — recording auto-stopped.");
			return;
		}

		String currentIsland = locationDetector.detectIsland(client);
		String currentArea = locationDetector.detectArea(client);
		if (currentArea != null) {
			session.lastArea = currentArea;
		}
		if (currentIsland != null) {
			if (session.sessionIsland == null) {
				session.sessionIsland = currentIsland;
			} else if (!currentIsland.equals(session.sessionIsland)) {
				String banner = "[MobScan] Island changed (" + session.sessionIsland + " -> "
						+ currentIsland + ") — recording auto-stopped.";
				stopSession(client, "island_change", true, banner);
				return;
			}
		}

		if (!session.pendingSpawns.isEmpty()) {
			List<TagCandidate> candidates = tagMatcher.collectCandidates(session.level);
			List<PendingMob> snapshot = new ArrayList<>(session.pendingSpawns.values());
			for (PendingMob pending : snapshot) {
				Entity liveEntity = session.level.getEntity(pending.entityId);
				Mob liveMob = liveEntity instanceof Mob m ? m : null;
				if (liveMob != null && pending.carriedBlock == null) {
					pending.carriedBlock = readCarriedBlock(liveMob);
				}

				TagCandidate match = liveMob != null ? tagMatcher.findBestMatch(liveMob, candidates) : null;
				if (match != null) {
					emitSpawn(session, pending, match.parsed(), true, true);
					session.pendingSpawns.remove(pending.entityId);
				} else if (liveMob == null || (clientTick - pending.spawnTick) >= NAMETAG_TIMEOUT_TICKS) {
					emitSpawn(session, pending, null, false, liveMob != null);
					session.pendingSpawns.remove(pending.entityId);
				}
			}
		}

		session.ticksSinceLastCensus++;
		if (session.ticksSinceLastCensus >= CENSUS_INTERVAL_TICKS) {
			String censusIsland = currentIsland != null ? currentIsland : session.sessionIsland;
			String censusArea = currentArea != null ? currentArea : session.lastArea;
			writeCensus(client, session, censusIsland, censusArea);
			session.ticksSinceLastCensus = 0;
		}
	}

	public void onWorldChange(Minecraft client, ClientLevel newLevel) {
		movementTracker.reset();
		ActiveSession session = this.activeSession;
		if (session != null && newLevel != session.level) {
			stopSession(client, "world_change", true, "[MobScan] World/dimension changed — recording auto-stopped.");
		}
	}

	public void onDisconnect(Minecraft client) {
		movementTracker.reset();
		if (activeSession != null) {
			stopSession(client, "disconnect", true, "[MobScan] Disconnected — recording auto-stopped.");
		}
	}

	public void onClientStopping(Minecraft client) {
		movementTracker.reset();
		if (activeSession != null) {
			stopSession(client, "disconnect", false, null);
		}
	}

	public boolean writeNote(Minecraft client, String text) {
		ActiveSession session = this.activeSession;
		if (session == null || text == null || text.isBlank()) {
			return false;
		}
		String area = locationDetector.detectArea(client);
		if (area == null) {
			area = session.lastArea;
		}
		double[] player = client != null ? playerPos(client.player) : new double[]{0.0, 0.0, 0.0};
		return session.writer.writeEvent(new NoteEvent(
				System.currentTimeMillis(),
				area,
				player,
				text.trim()
		));
	}

	public CensusEvent writeManualSnapshot(Minecraft client) {
		ActiveSession session = this.activeSession;
		if (session == null || client == null || client.level == null || client.player == null) {
			return null;
		}
		String island = locationDetector.detectIsland(client);
		if (island == null) {
			island = session.sessionIsland;
		}
		String area = locationDetector.detectArea(client);
		if (area == null) {
			area = session.lastArea;
		}
		return writeCensus(client, session, island, area);
	}

	public StatusSnapshot getStatus(Minecraft client) {
		String island = locationDetector.detectIsland(client);
		String area = locationDetector.detectArea(client);
		ActiveSession session = this.activeSession;
		if (session == null) {
			return new StatusSnapshot(
					false,
					island,
					area,
					0L,
					0,
					0,
					movementTracker.isStationary(),
					movementTracker.getMoved1s(),
					null
			);
		}
		return new StatusSnapshot(
				true,
				island != null ? island : session.sessionIsland,
				area != null ? area : session.lastArea,
				Math.max(0L, System.currentTimeMillis() - session.startTs),
				session.totalSpawns,
				session.pureSpawns,
				movementTracker.isStationary(),
				movementTracker.getMoved1s(),
				session.writer.getPath()
		);
	}

	private void emitSpawn(
			ActiveSession session,
			PendingMob pending,
			ParsedNametag parsed,
			boolean tagResolved,
			boolean keepTracked
	) {
		String rawTag = parsed != null ? parsed.rawTag() : null;
		String name = parsed != null ? parsed.name() : null;
		Integer level = parsed != null ? parsed.level() : null;
		Long currentHp = parsed != null ? parsed.currentHp() : null;
		Long maxHp = parsed != null ? parsed.maxHp() : null;
		boolean isFullHp = parsed != null && parsed.isFullHp();
		List<String> modifiers = parsed != null ? parsed.modifiers() : List.of();

		session.writer.writeEvent(new SpawnEvent(
				pending.spawnTs,
				pending.spawnTick,
				pending.island,
				pending.area,
				pending.entityId,
				pending.entityType,
				rawTag,
				name,
				level,
				currentHp,
				maxHp,
				isFullHp,
				modifiers,
				pending.carriedBlock,
				pending.x,
				pending.y,
				pending.z,
				pending.playerX,
				pending.playerY,
				pending.playerZ,
				pending.playerDist,
				pending.playerMoved1s,
				pending.stationary,
				tagResolved
		));

		session.totalSpawns++;
		if (pending.stationary) {
			session.pureSpawns++;
		}
		String countKey = formatCountKey(name, level, pending.entityType);
		session.mobTypeCounts.merge(countKey, 1, Integer::sum);

		if (keepTracked) {
			session.loggedSpawns.put(pending.entityId, new LoggedMob(
					pending.entityId,
					pending.entityType,
					name,
					level,
					pending.x,
					pending.y,
					pending.z
			));
		}
	}

	private void emitDespawn(
			ActiveSession session,
			int entityId,
			String name,
			double spawnX,
			double spawnY,
			double spawnZ,
			Entity entity,
			Minecraft client
	) {
		double lastX = entity.getX();
		double lastY = entity.getY();
		double lastZ = entity.getZ();
		double playerDist = 0.0;
		LocalPlayer player = client != null ? client.player : null;
		if (player != null) {
			playerDist = distance(lastX, lastY, lastZ, player.getX(), player.getY(), player.getZ());
		}
		boolean likelyOutOfRange = playerDist > OUT_OF_RANGE_DESPAWN_DIST;
		session.writer.writeEvent(new DespawnEvent(
				System.currentTimeMillis(),
				this.clientTick,
				entityId,
				name,
				spawnX,
				spawnY,
				spawnZ,
				lastX,
				lastY,
				lastZ,
				playerDist,
				likelyOutOfRange
		));
	}

	private CensusEvent writeCensus(
			Minecraft client,
			ActiveSession session,
			String island,
			String area
	) {
		List<TagCandidate> candidates = tagMatcher.collectCandidates(session.level);
		Map<String, Integer> counts = new TreeMap<>();
		List<CensusMobEntry> mobs = new ArrayList<>();

		for (Entity entity : session.level.entitiesForRendering()) {
			if (!(entity instanceof Mob mob)) {
				continue;
			}
			int id = mob.getId();
			String entityType = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();

			String name = null;
			Integer level = null;
			LoggedMob logged = session.loggedSpawns.get(id);
			if (logged != null && logged.name != null) {
				name = logged.name;
				level = logged.level;
			} else {
				TagCandidate match = tagMatcher.findBestMatch(mob, candidates);
				if (match != null) {
					name = match.parsed().name();
					level = match.parsed().level();
				}
			}

			String key = formatCountKey(name, level, entityType);
			counts.merge(key, 1, Integer::sum);
			mobs.add(new CensusMobEntry(
					id,
					entityType,
					name,
					level,
					mob.getX(),
					mob.getY(),
					mob.getZ()
			));
		}

		CensusEvent event = new CensusEvent(
				System.currentTimeMillis(),
				island,
				area,
				client != null ? playerPos(client.player) : new double[]{0.0, 0.0, 0.0},
				counts,
				mobs
		);
		session.writer.writeEvent(event);
		return event;
	}

	private static String formatCountKey(String name, Integer level, String entityType) {
		if (name != null && !name.isBlank()) {
			return level != null ? (name + " [Lv" + level + "]") : name;
		}
		return entityType != null ? entityType : "unknown";
	}

	private static String readCarriedBlock(Mob mob) {
		if (mob instanceof EnderMan enderman) {
			BlockState state = enderman.getCarriedBlock();
			if (state != null && !state.isAir()) {
				return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
			}
		}
		return null;
	}

	private static double[] playerPos(LocalPlayer player) {
		if (player == null) {
			return new double[]{0.0, 0.0, 0.0};
		}
		return new double[]{player.getX(), player.getY(), player.getZ()};
	}

	private static double distance(double x1, double y1, double z1, double x2, double y2, double z2) {
		double dx = x1 - x2;
		double dy = y1 - y2;
		double dz = z1 - z2;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	public static void sendChatMessage(Minecraft client, Component message) {
		if (client == null || message == null || client.gui == null || client.gui.hud == null) {
			return;
		}
		if (client.gui.hud.getChat() != null) {
			client.gui.hud.getChat().addClientSystemMessage(message);
		}
	}

	private static void sendSummaryToChat(Minecraft client, SessionSummary summary, String customBanner) {
		if (customBanner != null) {
			sendChatMessage(client, Component.literal(customBanner).withStyle(ChatFormatting.YELLOW));
		}
		String durationStr = formatDuration(summary.durationMs());
		sendChatMessage(client, Component.literal(
				String.format("[MobScan] Stopped (%s) | Duration: %s | Spawns: %d (%d pure)",
						summary.reason(), durationStr, summary.totalSpawns(), summary.pureSpawns()))
				.withStyle(ChatFormatting.AQUA));
		sendChatMessage(client, Component.literal(
				"[MobScan] File: " + summary.filePath().toAbsolutePath())
				.withStyle(ChatFormatting.GRAY));
		if (!summary.mobCounts().isEmpty()) {
			StringBuilder sb = new StringBuilder("[MobScan] Counts: ");
			boolean first = true;
			for (Map.Entry<String, Integer> entry : summary.mobCounts().entrySet()) {
				if (!first) {
					sb.append(", ");
				}
				sb.append(entry.getKey()).append("=").append(entry.getValue());
				first = false;
			}
			sendChatMessage(client, Component.literal(sb.toString()).withStyle(ChatFormatting.WHITE));
		}
	}

	public static String formatDuration(long durationMs) {
		long totalSeconds = Math.max(0L, durationMs / 1000L);
		long hours = totalSeconds / 3600L;
		long minutes = (totalSeconds % 3600L) / 60L;
		long seconds = totalSeconds % 60L;
		if (hours > 0) {
			return String.format("%dh %02dm %02ds", hours, minutes, seconds);
		}
		return String.format("%dm %02ds", minutes, seconds);
	}
}
