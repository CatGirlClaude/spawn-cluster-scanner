package dev.catgirlclaude.scs.detect;

import dev.catgirlclaude.scs.parser.SkyblockNametagParser;
import dev.catgirlclaude.scs.parser.SkyblockNametagParser.ParsedNametag;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Matches newly spawned or loaded SkyBlock mobs to their delayed nametag
 * ArmorStand or TextDisplay entity without modifying any world state.
 */
public final class MobTagMatcher {
	public static final double MAX_HORIZONTAL_DIST = 1.25;
	public static final double MAX_HORIZONTAL_DIST_SQ = MAX_HORIZONTAL_DIST * MAX_HORIZONTAL_DIST;
	public static final double EXTRA_VERTICAL_ALLOWANCE = 1.6;
	private static final double DIST_TIE_EPSILON = 1e-3;

	private static final int COLOR_DARK_PURPLE = 0xAA00AA;
	private static final int COLOR_LIGHT_PURPLE = 0xFF55FF;

	public record TagCandidate(
			int entityId,
			double x,
			double y,
			double z,
			ParsedNametag parsed
	) {
	}

	public List<TagCandidate> collectCandidates(ClientLevel level) {
		List<TagCandidate> candidates = new ArrayList<>();
		if (level == null) {
			return candidates;
		}
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof ArmorStand stand) {
				if (!stand.isInvisible()) {
					continue;
				}
				Component customName = stand.getCustomName();
				if (customName == null) {
					continue;
				}
				ParsedNametag parsed = parseComponent(customName);
				if (parsed != null && parsed.isLikelyMobTag()) {
					candidates.add(new TagCandidate(
							stand.getId(),
							stand.getX(),
							stand.getY(),
							stand.getZ(),
							parsed
					));
				}
			} else if (entity instanceof Display.TextDisplay textDisplay) {
				Display.TextDisplay.TextRenderState state = textDisplay.textRenderState();
				if (state == null) {
					continue;
				}
				Component text = state.text();
				if (text == null) {
					continue;
				}
				ParsedNametag parsed = parseComponent(text);
				if (parsed != null && parsed.isLikelyMobTag()) {
					candidates.add(new TagCandidate(
							textDisplay.getId(),
							textDisplay.getX(),
							textDisplay.getY(),
							textDisplay.getZ(),
							parsed
					));
				}
			}
		}
		return candidates;
	}

	public static ParsedNametag parseComponent(Component component) {
		if (component == null) {
			return null;
		}
		String fullText = component.getString();
		if (fullText == null || fullText.isBlank()) {
			return null;
		}

		final boolean[] flags = new boolean[3]; // [hasObfuscated, sawDarkPurpleBracket, sawLightPurpleStat]
		StringBuilder nonObfuscated = new StringBuilder(fullText.length());

		component.visit((Style style, String segment) -> {
			if (segment == null || segment.isEmpty()) {
				return Optional.empty();
			}
			if (style.isObfuscated()) {
				flags[0] = true;
				nonObfuscated.append(' ');
			} else {
				nonObfuscated.append(segment);
			}
			TextColor color = style.getColor();
			if (color != null) {
				int rgb = color.getValue() & 0xFFFFFF;
				if (rgb == COLOR_DARK_PURPLE && segment.contains("[")) {
					flags[1] = true;
				}
				if (rgb == COLOR_LIGHT_PURPLE && (segment.contains("Lv") || segment.contains("/"))) {
					flags[2] = true;
				}
			}
			return Optional.empty();
		}, Style.EMPTY);

		boolean hasObfuscatedStyle = flags[0];
		boolean hasRunicStyle = flags[1] && flags[2];
		return SkyblockNametagParser.parse(fullText, nonObfuscated.toString(), hasObfuscatedStyle, hasRunicStyle);
	}

	public TagCandidate findBestMatch(Mob mob, List<TagCandidate> candidates) {
		if (mob == null) {
			return null;
		}
		return findBestMatch(
				mob.getId(),
				mob.getX(),
				mob.getY(),
				mob.getZ(),
				mob.getBbHeight(),
				candidates
		);
	}

	public TagCandidate findBestMatch(
			int mobId,
			double mobX,
			double mobY,
			double mobZ,
			double mobHeight,
			List<TagCandidate> candidates
	) {
		if (candidates == null || candidates.isEmpty()) {
			return null;
		}
		double maxDy = mobHeight + EXTRA_VERTICAL_ALLOWANCE;
		int preferredTagId = mobId + 1;

		TagCandidate best = null;
		double bestHorizSq = Double.MAX_VALUE;
		double bestDistSq = Double.MAX_VALUE;
		boolean bestHasHp = false;
		int bestIdDelta = Integer.MAX_VALUE;

		for (TagCandidate candidate : candidates) {
			double dy = candidate.y() - mobY;
			if (dy < 0.0 || dy > maxDy) {
				continue;
			}
			double dx = candidate.x() - mobX;
			double dz = candidate.z() - mobZ;
			double horizSq = dx * dx + dz * dz;
			if (horizSq > MAX_HORIZONTAL_DIST_SQ) {
				continue;
			}
			double distSq = horizSq + dy * dy;
			boolean hasHp = candidate.parsed().maxHp() != null;
			int idDelta = Math.abs(candidate.entityId() - preferredTagId);

			if (best == null || isBetter(
					hasHp, horizSq, distSq, idDelta, candidate.entityId(),
					bestHasHp, bestHorizSq, bestDistSq, bestIdDelta, best.entityId()
			)) {
				best = candidate;
				bestHasHp = hasHp;
				bestHorizSq = horizSq;
				bestDistSq = distSq;
				bestIdDelta = idDelta;
			}
		}
		return best;
	}

	private static boolean isBetter(
			boolean hasHpA, double horizSqA, double distSqA, int idDeltaA, int idA,
			boolean hasHpB, double horizSqB, double distSqB, int idDeltaB, int idB
	) {
		if (hasHpA != hasHpB) {
			return hasHpA;
		}
		if (Math.abs(horizSqA - horizSqB) > DIST_TIE_EPSILON) {
			return horizSqA < horizSqB;
		}
		if (Math.abs(distSqA - distSqB) > DIST_TIE_EPSILON) {
			return distSqA < distSqB;
		}
		if (idDeltaA != idDeltaB) {
			return idDeltaA < idDeltaB;
		}
		return idA < idB;
	}
}
