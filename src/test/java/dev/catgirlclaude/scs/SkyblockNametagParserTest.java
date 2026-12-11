package dev.catgirlclaude.scs;

import dev.catgirlclaude.scs.parser.SkyblockNametagParser;
import dev.catgirlclaude.scs.parser.SkyblockNametagParser.ParsedNametag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkyblockNametagParserTest {

	@Test
	void parsesPlainAndFormattedVoidlingFanatic() {
		ParsedNametag plain = SkyblockNametagParser.parse("[Lv85] Voidling Fanatic 750k/750k❤");
		assertEquals("[Lv85] Voidling Fanatic 750k/750k❤", plain.rawTag());
		assertEquals(85, plain.level());
		assertEquals("Voidling Fanatic", plain.name());
		assertEquals(750_000L, plain.currentHp());
		assertEquals(750_000L, plain.maxHp());
		assertTrue(plain.isFullHp());
		assertEquals(List.of(), plain.modifiers());
		assertTrue(plain.isLikelyMobTag());

		ParsedNametag colored = SkyblockNametagParser.parse("§8[§7Lv85§8] §cVoidling Fanatic §a750k§f/§a750k§c❤");
		assertEquals("[Lv85] Voidling Fanatic 750k/750k❤", colored.rawTag());
		assertEquals(85, colored.level());
		assertEquals("Voidling Fanatic", colored.name());
		assertEquals(750_000L, colored.currentHp());
		assertEquals(750_000L, colored.maxHp());
		assertTrue(colored.isFullHp());
		assertEquals(List.of(), colored.modifiers());
	}

	@Test
	void parsesMillionsBillionsCommasAndEndMobs() {
		ParsedNametag extremist = SkyblockNametagParser.parse("[Lv100] Voidling Extremist 8M/8M❤");
		assertEquals(100, extremist.level());
		assertEquals("Voidling Extremist", extremist.name());
		assertEquals(8_000_000L, extremist.currentHp());
		assertEquals(8_000_000L, extremist.maxHp());
		assertTrue(extremist.isFullHp());

		ParsedNametag zealot = SkyblockNametagParser.parse("[Lv55] Zealot 13,000/13,000❤");
		assertEquals(55, zealot.level());
		assertEquals("Zealot", zealot.name());
		assertEquals(13_000L, zealot.currentHp());
		assertEquals(13_000L, zealot.maxHp());
		assertTrue(zealot.isFullHp());

		ParsedNametag bruiser = SkyblockNametagParser.parse("[Lv70] Zealot Bruiser 65,000/65,000❤");
		assertEquals("Zealot Bruiser", bruiser.name());
		assertEquals(65_000L, bruiser.maxHp());

		ParsedNametag obsidian = SkyblockNametagParser.parse("[Lv55] Obsidian Defender 10,000/10,000❤");
		assertEquals("Obsidian Defender", obsidian.name());

		ParsedNametag watcher = SkyblockNametagParser.parse("[Lv55] Watcher 9,500/9,500❤");
		assertEquals("Watcher", watcher.name());

		ParsedNametag billion = SkyblockNametagParser.parse("[Lv500] Voidgloom Seraph 1.5B/1.5B❤");
		assertEquals(1_500_000_000L, billion.currentHp());
		assertEquals(1_500_000_000L, billion.maxHp());

		ParsedNametag fractionalK = SkyblockNametagParser.parse("[Lv10] Graveyard Zombie 1.5k/2.5k❤");
		assertEquals(1_500L, fractionalK.currentHp());
		assertEquals(2_500L, fractionalK.maxHp());
		assertFalse(fractionalK.isFullHp());
	}

	@Test
	void checksIsFullHpOnePercentTolerance() {
		ParsedNametag withinOnePercent = SkyblockNametagParser.parse("[Lv85] Voidling Fanatic 749k/750k❤");
		assertTrue(withinOnePercent.isFullHp());

		ParsedNametag outsideOnePercent = SkyblockNametagParser.parse("[Lv85] Voidling Fanatic 740k/750k❤");
		assertFalse(outsideOnePercent.isFullHp());

		ParsedNametag smallMobWithinOne = SkyblockNametagParser.parse("[Lv1] Zombie 9/10❤");
		assertTrue(smallMobWithinOne.isFullHp());

		ParsedNametag smallMobOutsideOne = SkyblockNametagParser.parse("[Lv1] Zombie 8/10❤");
		assertFalse(smallMobOutsideOne.isFullHp());
	}

	@Test
	void detectsRunicAndCorruptedModifiersFromTextAndFormatting() {
		ParsedNametag runicText = SkyblockNametagParser.parse("[Lv85] Runic Voidling Fanatic 3M/3M❤");
		assertEquals("Voidling Fanatic", runicText.name());
		assertEquals(List.of("runic"), runicText.modifiers());

		ParsedNametag runicBracket = SkyblockNametagParser.parse("[Lv85] [Runic] Voidling Fanatic 3M/3M❤");
		assertEquals("Voidling Fanatic", runicBracket.name());
		assertEquals(List.of("runic"), runicBracket.modifiers());

		ParsedNametag runicColor = SkyblockNametagParser.parse("§5[§dLv85§5] §5Voidling Fanatic §d3M§5/§d3M§c❤");
		assertEquals(85, runicColor.level());
		assertEquals("Voidling Fanatic", runicColor.name());
		assertEquals(3_000_000L, runicColor.maxHp());
		assertEquals(List.of("runic"), runicColor.modifiers());

		ParsedNametag corruptedFormatted = SkyblockNametagParser.parse(
				"§8[§7Lv85§8] §5§ka§r §5Corrupted Voidling Fanatic §5§ka §a2.2M§f/§a2.2M§c❤");
		assertEquals(85, corruptedFormatted.level());
		assertEquals("Voidling Fanatic", corruptedFormatted.name());
		assertEquals(2_200_000L, corruptedFormatted.currentHp());
		assertEquals(2_200_000L, corruptedFormatted.maxHp());
		assertEquals(List.of("corrupted"), corruptedFormatted.modifiers());

		ParsedNametag styleFlagCorrupted = SkyblockNametagParser.parse(
				"[Lv85] Voidling Fanatic 2.2M/2.2M❤", true, false);
		assertEquals(List.of("corrupted"), styleFlagCorrupted.modifiers());

		ParsedNametag stacked = SkyblockNametagParser.parse(
				"§5[§dLv85§5] §5§ka§r §5Runic Corrupted Voidling Fanatic §5§ka §d8.8M§5/§d8.8M§c❤");
		assertEquals("Voidling Fanatic", stacked.name());
		assertEquals(List.of("runic", "corrupted"), stacked.modifiers());
	}

	@Test
	void rejectsNonMobTags() {
		ParsedNametag damageIndicator = SkyblockNametagParser.parse("§f✧ §e142,390 §f✧");
		assertNull(damageIndicator.level());
		assertNull(damageIndicator.maxHp());
		assertFalse(damageIndicator.isLikelyMobTag());

		ParsedNametag petTag = SkyblockNametagParser.parse("§8[§7Lv100§8] §6Steve's Golden Dragon");
		assertEquals(100, petTag.level());
		assertNull(petTag.maxHp());
		assertFalse(petTag.isLikelyMobTag());
	}

	@Test
	void extractsScoreboardAreaTabIslandAndSanitizesFilenames() {
		assertEquals("Void Sepulture",
				SkyblockNametagParser.extractAreaFromScoreboardLine(" §7⏣ §5Void Sepulture"));
		assertEquals("Dragon's Nest",
				SkyblockNametagParser.extractAreaFromScoreboardLine("§7⏣ §dDragon's Nest"));
		assertNull(SkyblockNametagParser.extractAreaFromScoreboardLine("§7Purse: §61,234,567"));

		assertEquals("The End",
				SkyblockNametagParser.extractIslandFromTabLine("§b§lArea: §r§7The End"));
		assertEquals("Crimson Isle",
				SkyblockNametagParser.extractIslandFromTabLine("Area: Crimson Isle"));
		assertNull(SkyblockNametagParser.extractIslandFromTabLine("Server: mini123A"));

		assertEquals("void_sepulture", SkyblockNametagParser.sanitizeFilenameSegment("  void sepulture!  "));
		assertEquals("Dragons_Nest", SkyblockNametagParser.sanitizeFilenameSegment("Dragon's Nest"));
		assertEquals("unknown", SkyblockNametagParser.sanitizeFilenameSegment("   "));
	}
}
