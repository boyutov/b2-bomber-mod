package io.github.boyutov.b2.story;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonElement;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** Everything that is spoken in the story: who says it, how long it takes, and how his mouth moves. The texts themselves are in the language files. */
public final class Lines {
	/**
	 * @param radio heard over the radio and not beside the speaker
	 * @param ticks length of the recording
	 * @param mouth how far the mouth is open, one figure from 0 to 9 for every two ticks
	 * @param mood  what the face of the speaker shows meanwhile, or null for what it shows anyway
	 * @param near  whether it is also there without the radio, for a camera beside the speaker
	 * @param staged the length for which the scene around it was timed
	 */
	public record Line(String key, Who who, boolean radio, int ticks, String mouth, @Nullable Mood mood, boolean near, int staged) {
		/** How much of the time that the scene has planned passes in one tick of this line: little when somebody takes longer over his words. */
		public double pace() {
			return Mth.clamp(staged / (double) Math.max(1, ticks), 0.3, 1.15);
		}

		/** Where one sentence ends and the next begins: the middle of the longest silence between two moments of the line, in ticks. */
		int rest(int from, int to) {
			int best = (from + to) / 2, most = 1;
			for (int i = from / 2, run = 0; i <= to / 2 && i < mouth.length(); i++) {
				run = mouth.charAt(i) <= '1' ? run + 1 : 0;
				if (run <= most) continue;
				most = run;
				best = 2 * i - run + 2;
			}
			return Mth.clamp(best, from, Math.max(from, to));
		}
	}

	private static final Map<String, Line> ALL = new HashMap<>();

	static {
		try (InputStream in = Lines.class.getResourceAsStream("/data/b2/story/lines.json")) {
			if (in != null) {
				JsonObject all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				for (Map.Entry<String, JsonElement> e : all.entrySet()) {
					JsonObject o = e.getValue().getAsJsonObject();
					ALL.put(e.getKey(), new Line(e.getKey(), Who.of(o.get("who").getAsString()), o.get("radio").getAsBoolean(), o.get("ticks").getAsInt(), o.get("mouth").getAsString(), o.has("mood") ? Mood.valueOf(o.get("mood").getAsString()) : null, o.has("near"), o.has("staged") ? o.get("staged").getAsInt() : o.get("ticks").getAsInt()));
				}
			}
		} catch (IOException | RuntimeException e) {
			B2Mod.LOG.error("The lines of the story cannot be read", e);
		}
	}

	private Lines() {
	}

	/** A line that has been forgotten is silent and lasts two seconds, so that the story goes on. */
	public static Line of(String key) {
		Line line = ALL.get(key);
		if (line != null) return line;
		B2Mod.LOG.warn("There is no line {}", key);
		return new Line(key, Who.YOU, false, 40, "", null, false, 40);
	}

	public static boolean known(String key) {
		return ALL.containsKey(key);
	}
}
