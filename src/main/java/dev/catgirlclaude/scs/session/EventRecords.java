package dev.catgirlclaude.scs.session;

import java.util.List;
import java.util.Map;

/**
 * Plain POJO models serialized to compact single-line JSONL records via Gson.
 * Uses explicit final fields (rather than Java records) for straightforward Gson compatibility.
 */
public final class EventRecords {
	private EventRecords() {
	}

	public static final class SessionStartEvent {
		public final String type = "session_start";
		public final long ts;
		public final String label;
		public final String island;
		public final String area;
		public final double[] player;

		public SessionStartEvent(long ts, String label, String island, String area, double[] player) {
			this.ts = ts;
			this.label = label;
			this.island = island;
			this.area = area;
			this.player = player;
		}
	}

	public static final class SpawnEvent {
		public final String type = "spawn";
		public final long ts;
		public final long tick;
		public final String island;
		public final String area;
		public final int entityId;
		public final String entityType;
		public final String rawTag;
		public final String name;
		public final Integer level;
		public final Long currentHp;
		public final Long maxHp;
		public final boolean isFullHp;
		public final List<String> modifiers;
		public final String carriedBlock;
		public final double x;
		public final double y;
		public final double z;
		public final double playerX;
		public final double playerY;
		public final double playerZ;
		public final double playerDist;
		public final double playerMoved1s;
		public final boolean stationary;
		public final boolean tagResolved;

		public SpawnEvent(
				long ts,
				long tick,
				String island,
				String area,
				int entityId,
				String entityType,
				String rawTag,
				String name,
				Integer level,
				Long currentHp,
				Long maxHp,
				boolean isFullHp,
				List<String> modifiers,
				String carriedBlock,
				double x,
				double y,
				double z,
				double playerX,
				double playerY,
				double playerZ,
				double playerDist,
				double playerMoved1s,
				boolean stationary,
				boolean tagResolved
		) {
			this.ts = ts;
			this.tick = tick;
			this.island = island;
			this.area = area;
			this.entityId = entityId;
			this.entityType = entityType;
			this.rawTag = rawTag;
			this.name = name;
			this.level = level;
			this.currentHp = currentHp;
			this.maxHp = maxHp;
			this.isFullHp = isFullHp;
			this.modifiers = modifiers;
			this.carriedBlock = carriedBlock;
			this.x = x;
			this.y = y;
			this.z = z;
			this.playerX = playerX;
			this.playerY = playerY;
			this.playerZ = playerZ;
			this.playerDist = playerDist;
			this.playerMoved1s = playerMoved1s;
			this.stationary = stationary;
			this.tagResolved = tagResolved;
		}
	}

	public static final class DespawnEvent {
		public final String type = "despawn";
		public final long ts;
		public final long tick;
		public final int entityId;
		public final String name;
		public final double spawnX;
		public final double spawnY;
		public final double spawnZ;
		public final double lastX;
		public final double lastY;
		public final double lastZ;
		public final double playerDist;
		public final boolean likelyOutOfRange;

		public DespawnEvent(
				long ts,
				long tick,
				int entityId,
				String name,
				double spawnX,
				double spawnY,
				double spawnZ,
				double lastX,
				double lastY,
				double lastZ,
				double playerDist,
				boolean likelyOutOfRange
		) {
			this.ts = ts;
			this.tick = tick;
			this.entityId = entityId;
			this.name = name;
			this.spawnX = spawnX;
			this.spawnY = spawnY;
			this.spawnZ = spawnZ;
			this.lastX = lastX;
			this.lastY = lastY;
			this.lastZ = lastZ;
			this.playerDist = playerDist;
			this.likelyOutOfRange = likelyOutOfRange;
		}
	}

	public static final class CensusMobEntry {
		public final int entityId;
		public final String entityType;
		public final String name;
		public final Integer level;
		public final double x;
		public final double y;
		public final double z;

		public CensusMobEntry(
				int entityId,
				String entityType,
				String name,
				Integer level,
				double x,
				double y,
				double z
		) {
			this.entityId = entityId;
			this.entityType = entityType;
			this.name = name;
			this.level = level;
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}

	public static final class CensusEvent {
		public final String type = "census";
		public final long ts;
		public final String island;
		public final String area;
		public final double[] player;
		public final Map<String, Integer> counts;
		public final List<CensusMobEntry> mobs;

		public CensusEvent(
				long ts,
				String island,
				String area,
				double[] player,
				Map<String, Integer> counts,
				List<CensusMobEntry> mobs
		) {
			this.ts = ts;
			this.island = island;
			this.area = area;
			this.player = player;
			this.counts = counts;
			this.mobs = mobs;
		}
	}

	public static final class NoteEvent {
		public final String type = "note";
		public final long ts;
		public final String area;
		public final double[] player;
		public final String text;

		public NoteEvent(long ts, String area, double[] player, String text) {
			this.ts = ts;
			this.area = area;
			this.player = player;
			this.text = text;
		}
	}

	public static final class SessionEndEvent {
		public final String type = "session_end";
		public final long ts;
		public final String reason;
		public final int totalSpawns;
		public final int pureSpawns;

		public SessionEndEvent(long ts, String reason, int totalSpawns, int pureSpawns) {
			this.ts = ts;
			this.reason = reason;
			this.totalSpawns = totalSpawns;
			this.pureSpawns = pureSpawns;
		}
	}
}
