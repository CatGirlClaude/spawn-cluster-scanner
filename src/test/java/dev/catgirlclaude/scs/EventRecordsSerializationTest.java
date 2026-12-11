package dev.catgirlclaude.scs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.catgirlclaude.scs.session.EventRecords.CensusEvent;
import dev.catgirlclaude.scs.session.EventRecords.CensusMobEntry;
import dev.catgirlclaude.scs.session.EventRecords.DespawnEvent;
import dev.catgirlclaude.scs.session.EventRecords.NoteEvent;
import dev.catgirlclaude.scs.session.EventRecords.SessionEndEvent;
import dev.catgirlclaude.scs.session.EventRecords.SessionStartEvent;
import dev.catgirlclaude.scs.session.EventRecords.SpawnEvent;
import dev.catgirlclaude.scs.session.JsonlWriter;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventRecordsSerializationTest {

	@Test
	void serializesAllSixEventTypesCompactlyWithNullsAndUnescapedApostrophes() {
		double[] player = new double[]{-570.0, 7.0, -310.0};

		String startJson = JsonlWriter.toJsonLine(new SessionStartEvent(
				1733870000000L, "test", "The End", "Dragon's Nest", player));
		assertFalse(startJson.contains("\n"));
		assertTrue(startJson.contains("Dragon's Nest"));
		assertFalse(startJson.contains("\\u0027"));
		JsonObject startObj = JsonParser.parseString(startJson).getAsJsonObject();
		assertEquals("session_start", startObj.get("type").getAsString());

		String spawnJson = JsonlWriter.toJsonLine(new SpawnEvent(
				1733870001200L,
				12345L,
				"The End",
				"Void Sepulture",
				4821,
				"minecraft:enderman",
				"[Lv85] Voidling Fanatic 750k/750k❤",
				"Voidling Fanatic",
				85,
				750000L,
				750000L,
				true,
				List.of(),
				null,
				-572.5,
				7.0,
				-318.5,
				-570.0,
				7.0,
				-300.0,
				18.4,
				0.0,
				true,
				true
		));
		assertFalse(spawnJson.contains("\n"));
		assertTrue(spawnJson.contains("\"carriedBlock\":null"));
		JsonObject spawnObj = JsonParser.parseString(spawnJson).getAsJsonObject();
		assertEquals("spawn", spawnObj.get("type").getAsString());
		assertEquals(4821, spawnObj.get("entityId").getAsInt());
		assertTrue(spawnObj.get("carriedBlock").isJsonNull());
		assertEquals(-570.0, spawnObj.get("playerX").getAsDouble());

		String despawnJson = JsonlWriter.toJsonLine(new DespawnEvent(
				1733870012400L, 12569L, 4821, "Voidling Fanatic",
				-572.5, 7.0, -318.5, -570.1, 7.0, -315.8, 16.2, false));
		JsonObject despawnObj = JsonParser.parseString(despawnJson).getAsJsonObject();
		assertEquals("despawn", despawnObj.get("type").getAsString());
		assertFalse(despawnObj.get("likelyOutOfRange").getAsBoolean());

		Map<String, Integer> counts = new LinkedHashMap<>();
		counts.put("Voidling Fanatic [Lv85]", 14);
		String censusJson = JsonlWriter.toJsonLine(new CensusEvent(
				1733870005000L, "The End", "Void Sepulture", player, counts,
				List.of(new CensusMobEntry(4821, "minecraft:enderman", "Voidling Fanatic", 85, -572.5, 7.0, -318.5))));
		JsonObject censusObj = JsonParser.parseString(censusJson).getAsJsonObject();
		assertEquals("census", censusObj.get("type").getAsString());
		assertEquals(14, censusObj.getAsJsonObject("counts").get("Voidling Fanatic [Lv85]").getAsInt());

		String noteJson = JsonlWriter.toJsonLine(new NoteEvent(
				1733870006000L, "Dragon's Nest", player, "vantage point"));
		JsonObject noteObj = JsonParser.parseString(noteJson).getAsJsonObject();
		assertEquals("note", noteObj.get("type").getAsString());
		assertEquals("vantage point", noteObj.get("text").getAsString());

		String endJson = JsonlWriter.toJsonLine(new SessionEndEvent(
				1733870099000L, "manual", 42, 39));
		JsonObject endObj = JsonParser.parseString(endJson).getAsJsonObject();
		assertEquals("session_end", endObj.get("type").getAsString());
		assertEquals(42, endObj.get("totalSpawns").getAsInt());
		assertEquals(39, endObj.get("pureSpawns").getAsInt());
	}
}
