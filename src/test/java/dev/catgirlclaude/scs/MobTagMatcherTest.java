package dev.catgirlclaude.scs;

import dev.catgirlclaude.scs.detect.MobTagMatcher;
import dev.catgirlclaude.scs.detect.MobTagMatcher.TagCandidate;
import dev.catgirlclaude.scs.parser.SkyblockNametagParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class MobTagMatcherTest {

	@Test
	void enforcesHorizontalAndVerticalBounds() {
		MobTagMatcher matcher = new MobTagMatcher();
		var validTag = SkyblockNametagParser.parse("[Lv85] Voidling Fanatic 750k/750k❤");

		// Enderman height ~2.9 => max dy = 2.9 + 1.6 = 4.5
		TagCandidate tooFarHoriz = new TagCandidate(101, 1.3, 2.0, 0.0, validTag);
		TagCandidate belowFeet = new TagCandidate(102, 0.0, -0.1, 0.0, validTag);
		TagCandidate tooHigh = new TagCandidate(103, 0.0, 4.6, 0.0, validTag);
		assertNull(matcher.findBestMatch(100, 0.0, 0.0, 0.0, 2.9, List.of(tooFarHoriz, belowFeet, tooHigh)));

		TagCandidate inRange = new TagCandidate(105, 0.8, 3.1, 0.6, validTag);
		TagCandidate matched = matcher.findBestMatch(100, 0.0, 0.0, 0.0, 2.9, List.of(tooFarHoriz, inRange));
		assertNotNull(matched);
		assertEquals(105, matched.entityId());
	}

	@Test
	void prefersClosestDistanceAndTieBreaksByMobIdPlusOne() {
		MobTagMatcher matcher = new MobTagMatcher();
		var tagA = SkyblockNametagParser.parse("[Lv85] Voidling Fanatic 750k/750k❤");
		var tagB = SkyblockNametagParser.parse("[Lv100] Voidling Extremist 8M/8M❤");

		// Same distance; entity ID 201 == mobId(200) + 1 must win tie-break
		TagCandidate otherId = new TagCandidate(205, 0.0, 3.1, 0.0, tagB);
		TagCandidate expectedTieWin = new TagCandidate(201, 0.0, 3.1, 0.0, tagA);
		TagCandidate winner = matcher.findBestMatch(200, 0.0, 0.0, 0.0, 2.9, List.of(otherId, expectedTieWin));
		assertNotNull(winner);
		assertEquals(201, winner.entityId());

		// Closer horizontal distance wins over entityId+1 when outside epsilon
		TagCandidate closer = new TagCandidate(210, 0.1, 3.1, 0.0, tagB);
		TagCandidate farther = new TagCandidate(201, 0.9, 3.1, 0.0, tagA);
		TagCandidate closerWinner = matcher.findBestMatch(200, 0.0, 0.0, 0.0, 2.9, List.of(farther, closer));
		assertNotNull(closerWinner);
		assertEquals(210, closerWinner.entityId());
	}
}
