package dev.catgirlclaude.scs;

import dev.catgirlclaude.scs.detect.PlayerMovementTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerMovementTrackerTest {

	@Test
	void detectsStationaryAndTinyJitter() {
		PlayerMovementTracker tracker = new PlayerMovementTracker();
		tracker.recordPosition(10.0, 64.0, 20.0);
		assertEquals(0.0, tracker.getMoved1s(), 1e-9);
		assertTrue(tracker.isStationary());

		// Tiny jitter totaling < 0.25 blocks
		tracker.recordPosition(10.05, 64.0, 20.05);
		tracker.recordPosition(10.0, 64.0, 20.0);
		assertTrue(tracker.getMoved1s() < PlayerMovementTracker.STATIONARY_THRESHOLD);
		assertTrue(tracker.isStationary());
	}

	@Test
	void detectsWalkingStrafingAndWindowDecay() {
		PlayerMovementTracker tracker = new PlayerMovementTracker();
		tracker.recordPosition(0.0, 64.0, 0.0);

		// Walk 0.2 blocks/tick for 5 ticks => 1.0 block total
		for (int i = 1; i <= 5; i++) {
			tracker.recordPosition(i * 0.2, 64.0, 0.0);
		}
		assertEquals(1.0, tracker.getMoved1s(), 1e-6);
		assertFalse(tracker.isStationary());

		// Stand still for 20 ticks so the rolling window clears completely
		for (int i = 0; i < PlayerMovementTracker.WINDOW_TICKS; i++) {
			tracker.recordPosition(1.0, 64.0, 0.0);
		}
		assertEquals(0.0, tracker.getMoved1s(), 1e-9);
		assertTrue(tracker.isStationary());

		// Back-and-forth strafe across 2 ticks (total path > 0.25 even if net displacement is 0)
		tracker.recordPosition(1.3, 64.0, 0.0);
		tracker.recordPosition(1.0, 64.0, 0.0);
		assertEquals(0.6, tracker.getMoved1s(), 1e-6);
		assertFalse(tracker.isStationary());

		tracker.reset();
		assertEquals(0.0, tracker.getMoved1s(), 1e-9);
		assertTrue(tracker.isStationary());
	}
}
