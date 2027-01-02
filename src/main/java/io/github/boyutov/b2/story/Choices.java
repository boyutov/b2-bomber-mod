package io.github.boyutov.b2.story;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;

/** What the player can choose for a flight without a story. */
public enum Choices {
	CRAFT(3), HOUR(4), SKY(3), FROM(3), FOES(3);

	/** Name under which the world remembers it. */
	public final String key = "free." + name().toLowerCase(Locale.ROOT);
	public final int count;

	Choices(int count) {
		this.count = count;
	}

	public Component title() {
		return Component.translatable("b2." + key);
	}

	public Component name(int n) {
		return Component.translatable("b2." + key + "." + n);
	}

	/** All of them as a place of the story, see {@link Story#wish}. */
	public static String place(String part, int[] chosen) {
		StringBuilder s = new StringBuilder(part).append('?');
		for (Choices c : values()) s.append(c.ordinal() == 0 ? "" : ",").append(chosen[c.ordinal()]);
		return s.toString();
	}

	/** The same read back: what stands behind the question mark, as facts. */
	static Map<String, Integer> read(String place) {
		Map<String, Integer> facts = new HashMap<>();
		int at = place.indexOf('?');
		if (at < 0) return facts;
		String[] numbers = place.substring(at + 1).split(",");
		for (Choices c : values()) {
			if (c.ordinal() >= numbers.length || !numbers[c.ordinal()].matches("\\d")) continue;
			facts.put(c.key, Math.min(c.count - 1, Integer.parseInt(numbers[c.ordinal()])));
		}
		return facts;
	}

	/** Without what has been chosen. */
	static String bare(String place) {
		int at = place.indexOf('?');
		return at < 0 ? place : place.substring(0, at);
	}
}
