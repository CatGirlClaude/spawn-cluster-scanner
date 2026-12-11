package dev.catgirlclaude.scs.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java parser for Hypixel SkyBlock entity nametags, scoreboard sub-areas,
 * and tab-list island lines.
 */
public final class SkyblockNametagParser {
	private static final Pattern STRIP_FORMATTING_PATTERN = Pattern.compile("§.");
	private static final Pattern STRIP_OBFUSCATED_SEGMENT_PATTERN =
			Pattern.compile("§[kK](?:§[k-oK-O]|[^§])*");
	private static final Pattern RUNIC_COLOR_PATTERN =
			Pattern.compile("§5\\[§[dD]Lv|(?=.*§5\\[)(?=.*§[dD])", Pattern.DOTALL);
	private static final Pattern OBFUSCATED_CODE_PATTERN = Pattern.compile("§[kK]");

	private static final Pattern LEVEL_PATTERN =
			Pattern.compile("\\[\\s*Lv\\.?\\s*(\\d+)\\s*\\]", Pattern.CASE_INSENSITIVE);
	private static final Pattern HP_PATTERN = Pattern.compile(
			"([0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbB]?)\\s*/\\s*([0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbB]?)(?:\\s*[❤♥])?");

	private static final Pattern WORD_RUNIC_PATTERN =
			Pattern.compile("(?i)(?:^|\\s|\\[)runic(?:\\]|\\s|$)");
	private static final Pattern WORD_CORRUPTED_PATTERN =
			Pattern.compile("(?i)(?:^|\\s|\\[)corrupted(?:\\]|\\s|$)");

	private static final Pattern LEADING_MODIFIER_TOKEN =
			Pattern.compile("^(?i)(?:\\[(?:runic|corrupted)\\]|(?:runic|corrupted))(?:\\s+|$)");
	private static final Pattern TRAILING_MODIFIER_TOKEN =
			Pattern.compile("(?i)(?:^|\\s+)(?:\\[(?:runic|corrupted)\\]|(?:runic|corrupted))$");

	private static final Pattern DECORATIVE_SYMBOLS_PATTERN =
			Pattern.compile("[☠✯♨⚓ൠቾ⚡⛨❖✧⚔❁☣✎❤♥]+");
	private static final Pattern MULTI_WHITESPACE_PATTERN = Pattern.compile("\\s+");
	private static final Pattern FILENAME_INVALID_CHARS = Pattern.compile("[^a-zA-Z0-9_-]");
	private static final Pattern MULTI_UNDERSCORE = Pattern.compile("_+");

	private SkyblockNametagParser() {
	}

	public record ParsedNametag(
			String rawTag,
			Integer level,
			String name,
			Long currentHp,
			Long maxHp,
			boolean isFullHp,
			List<String> modifiers
	) {
		public boolean isLikelyMobTag() {
			if (maxHp != null) {
				return true;
			}
			return level != null && name != null && !name.isBlank() && !name.contains("'s ");
		}
	}

	public static String stripFormatting(String text) {
		if (text == null) {
			return "";
		}
		return STRIP_FORMATTING_PATTERN.matcher(text).replaceAll("");
	}

	public static ParsedNametag parse(String rawWithCodes) {
		return parse(rawWithCodes, null, false, false);
	}

	public static ParsedNametag parse(String rawWithCodes, boolean hasObfuscatedStyle, boolean hasRunicStyle) {
		return parse(rawWithCodes, null, hasObfuscatedStyle, hasRunicStyle);
	}

	public static ParsedNametag parse(
			String rawWithCodes,
			String cleanTextWithoutObfuscated,
			boolean hasObfuscatedStyle,
			boolean hasRunicStyle
	) {
		String safeRaw = rawWithCodes == null ? "" : rawWithCodes;
		String rawTag = stripFormatting(safeRaw).trim();

		boolean obfuscatedInRaw = OBFUSCATED_CODE_PATTERN.matcher(safeRaw).find();
		boolean runicInRaw = RUNIC_COLOR_PATTERN.matcher(safeRaw).find();

		String baseSource = cleanTextWithoutObfuscated != null ? cleanTextWithoutObfuscated : safeRaw;
		String workingBase = stripFormatting(STRIP_OBFUSCATED_SEGMENT_PATTERN.matcher(baseSource).replaceAll(" "));
		workingBase = MULTI_WHITESPACE_PATTERN.matcher(workingBase).replaceAll(" ").trim();

		boolean isRunic = hasRunicStyle || runicInRaw || WORD_RUNIC_PATTERN.matcher(workingBase).find()
				|| WORD_RUNIC_PATTERN.matcher(rawTag).find();
		boolean isCorrupted = hasObfuscatedStyle || obfuscatedInRaw || WORD_CORRUPTED_PATTERN.matcher(workingBase).find()
				|| WORD_CORRUPTED_PATTERN.matcher(rawTag).find();

		List<String> modifiers = new ArrayList<>(2);
		if (isRunic) {
			modifiers.add("runic");
		}
		if (isCorrupted) {
			modifiers.add("corrupted");
		}

		Integer level = null;
		Matcher levelMatcher = LEVEL_PATTERN.matcher(workingBase);
		if (levelMatcher.find()) {
			try {
				level = Integer.parseInt(levelMatcher.group(1));
			} catch (NumberFormatException ignored) {
				level = null;
			}
		}

		Long currentHp = null;
		Long maxHp = null;
		int hpStartIndex = -1;
		Matcher hpMatcher = HP_PATTERN.matcher(workingBase);
		while (hpMatcher.find()) {
			Long cur = parseHpValue(hpMatcher.group(1));
			Long max = parseHpValue(hpMatcher.group(2));
			if (cur != null && max != null) {
				currentHp = cur;
				maxHp = max;
				hpStartIndex = hpMatcher.start();
			}
		}

		boolean isFullHp = currentHp != null && maxHp != null
				&& Math.abs(currentHp - maxHp) <= Math.max(1.0, maxHp * 0.01);

		String namePart = hpStartIndex >= 0 ? workingBase.substring(0, hpStartIndex) : workingBase;
		namePart = LEVEL_PATTERN.matcher(namePart).replaceAll(" ");
		namePart = DECORATIVE_SYMBOLS_PATTERN.matcher(namePart).replaceAll(" ");
		namePart = MULTI_WHITESPACE_PATTERN.matcher(namePart).replaceAll(" ").trim();

		String strippedModifiers = stripModifierWords(namePart);
		String cleanedName = !strippedModifiers.isEmpty() ? strippedModifiers : namePart;
		if (cleanedName.isBlank()) {
			cleanedName = null;
		}

		return new ParsedNametag(
				rawTag,
				level,
				cleanedName,
				currentHp,
				maxHp,
				isFullHp,
				Collections.unmodifiableList(modifiers)
		);
	}

	private static String stripModifierWords(String text) {
		String s = text == null ? "" : text.trim();
		while (true) {
			Matcher lead = LEADING_MODIFIER_TOKEN.matcher(s);
			if (lead.find()) {
				s = s.substring(lead.end()).trim();
				continue;
			}
			Matcher trail = TRAILING_MODIFIER_TOKEN.matcher(s);
			if (trail.find()) {
				s = s.substring(0, trail.start()).trim();
				continue;
			}
			break;
		}
		return s;
	}

	public static Long parseHpValue(String token) {
		if (token == null || token.isBlank()) {
			return null;
		}
		String clean = token.trim().replace(",", "");
		char last = clean.charAt(clean.length() - 1);
		double multiplier = 1.0;
		if (last == 'k' || last == 'K') {
			multiplier = 1_000.0;
			clean = clean.substring(0, clean.length() - 1);
		} else if (last == 'm' || last == 'M') {
			multiplier = 1_000_000.0;
			clean = clean.substring(0, clean.length() - 1);
		} else if (last == 'b' || last == 'B') {
			multiplier = 1_000_000_000.0;
			clean = clean.substring(0, clean.length() - 1);
		}
		if (clean.isEmpty()) {
			return null;
		}
		try {
			double value = Double.parseDouble(clean);
			return Math.round(value * multiplier);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public static String extractAreaFromScoreboardLine(String rawLine) {
		if (rawLine == null) {
			return null;
		}
		String stripped = stripFormatting(rawLine);
		int idx = stripped.indexOf('\u23E3'); // ⏣
		if (idx < 0) {
			return null;
		}
		String area = MULTI_WHITESPACE_PATTERN.matcher(stripped.substring(idx + 1)).replaceAll(" ").trim();
		return area.isEmpty() ? null : area;
	}

	public static String extractIslandFromTabLine(String rawLine) {
		if (rawLine == null) {
			return null;
		}
		String stripped = MULTI_WHITESPACE_PATTERN.matcher(stripFormatting(rawLine)).replaceAll(" ").trim();
		if (!stripped.toLowerCase(Locale.ROOT).startsWith("area:")) {
			return null;
		}
		String island = stripped.substring(5).trim();
		return island.isEmpty() ? null : island;
	}

	public static String sanitizeFilenameSegment(String input) {
		if (input == null || input.isBlank()) {
			return "unknown";
		}
		String replaced = MULTI_WHITESPACE_PATTERN.matcher(input.trim()).replaceAll("_");
		replaced = FILENAME_INVALID_CHARS.matcher(replaced).replaceAll("");
		replaced = MULTI_UNDERSCORE.matcher(replaced).replaceAll("_");
		int start = 0;
		int end = replaced.length();
		while (start < end && replaced.charAt(start) == '_') {
			start++;
		}
		while (end > start && replaced.charAt(end - 1) == '_') {
			end--;
		}
		String trimmed = replaced.substring(start, end);
		return trimmed.isEmpty() ? "unknown" : trimmed;
	}
}
