package dev.catgirlclaude.scs.detect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Tracks total Euclidean player displacement across the previous 20 client ticks
 * to classify whether a spawn was observed while stationary (< 0.25 blocks).
 */
public final class PlayerMovementTracker {
	public static final int WINDOW_TICKS = 20;
	public static final double STATIONARY_THRESHOLD = 0.25;

	private final double[] stepDistances = new double[WINDOW_TICKS];
	private int cursor = 0;
	private boolean hasLastPos = false;
	private double lastX = 0.0;
	private double lastY = 0.0;
	private double lastZ = 0.0;

	public void tick(Minecraft client) {
		if (client == null || client.player == null) {
			reset();
			return;
		}
		LocalPlayer player = client.player;
		recordPosition(player.getX(), player.getY(), player.getZ());
	}

	public void recordPosition(double x, double y, double z) {
		double step = 0.0;
		if (hasLastPos) {
			double dx = x - lastX;
			double dy = y - lastY;
			double dz = z - lastZ;
			step = Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
		stepDistances[cursor] = step;
		cursor = (cursor + 1) % WINDOW_TICKS;
		lastX = x;
		lastY = y;
		lastZ = z;
		hasLastPos = true;
	}

	public double getMoved1s() {
		double sum = 0.0;
		for (double d : stepDistances) {
			sum += d;
		}
		return sum;
	}

	public boolean isStationary() {
		return getMoved1s() < STATIONARY_THRESHOLD;
	}

	public void reset() {
		for (int i = 0; i < stepDistances.length; i++) {
			stepDistances[i] = 0.0;
		}
		cursor = 0;
		hasLastPos = false;
		lastX = 0.0;
		lastY = 0.0;
		lastZ = 0.0;
	}
}
