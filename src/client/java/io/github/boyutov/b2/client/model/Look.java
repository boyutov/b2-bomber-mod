package io.github.boyutov.b2.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.story.Who;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** What is special about one of the people: eyes, brows and mouth, and everything that stands out from his skin, like hair, caps and headsets. tools/story/make_people.py writes it. */
public final class Look {
	/** Something on one of the parts. @param uv left, top, right and bottom in the picture, 0 to 1, @param when names of gestures without which it is not there, or, after an exclamation mark, with which it is not there */
	record Box(int on, float x, float y, float z, float w, float h, float d, Quaternionf turn, float[] uv, float sway, String when) {
		/** @param gesture what he does now, @param rest and what he does all the time */
		boolean there(String gesture, String rest) {
			if (when.isEmpty()) return true;
			boolean not = when.charAt(0) == '!';
			for (String w : (not ? when.substring(1) : when).split(" ")) if (w.equals(gesture) || w.equals(rest)) return !not;
			return not;
		}
	}

	static final String[] PARTS = {"head", "chest", "hips", "upper_r", "upper_l", "fore_r", "fore_l", "thigh_r", "thigh_l", "shin_r", "shin_l"};
	private static final Map<String, Look> ALL = new HashMap<>();

	final List<Box> boxes = new ArrayList<>();
	/** How much somebody speaks with his hands. */
	public final float lively;
	final boolean face, lashes;
	final float eyeX, eyeY, eyeWide, eyeHigh, irisWide, cross, browGap, browWide, browHigh, mouthY, mouthWide, mouthHigh, lips;
	final float[] white, iris, pupil, lid, lash, brow, tear, inside, teeth, tongue, lip;

	private Look(JsonObject o) {
		lively = of(o, "lively", 0.6F);
		JsonObject f = o.has("face") ? o.getAsJsonObject("face") : new JsonObject();
		face = o.has("face");
		lashes = f.has("lashes") && f.get("lashes").getAsBoolean();
		eyeX = of(f, "eye_x", 2);
		eyeY = of(f, "eye_y", 27.4F);
		eyeWide = of(f, "eye_w", 1.9F);
		eyeHigh = of(f, "eye_h", 1.5F);
		irisWide = of(f, "iris", 1.1F);
		cross = of(f, "cross", 1);
		browGap = of(f, "brow_gap", 0.55F);
		browWide = of(f, "brow_w", 2.2F);
		browHigh = of(f, "brow_h", 0.5F);
		mouthY = of(f, "mouth_y", 25.35F);
		mouthWide = of(f, "mouth_w", 2.3F);
		mouthHigh = of(f, "mouth_h", 1.3F);
		lips = of(f, "lips", 0.12F);
		white = dot(0, 0);
		iris = dot(1, 0);
		pupil = dot(2, 0);
		lid = dot(3, 0);
		lash = dot(4, 0);
		brow = dot(5, 0);
		tear = dot(6, 0);
		inside = dot(0, 1);
		teeth = dot(1, 1);
		tongue = dot(2, 1);
		lip = dot(3, 1);
		if (o.has("boxes")) for (JsonElement e : o.getAsJsonArray("boxes")) {
			JsonObject b = e.getAsJsonObject();
			JsonArray at = b.getAsJsonArray("at"), size = b.getAsJsonArray("size"), uv = b.getAsJsonArray("uv"), turn = b.has("turn") ? b.getAsJsonArray("turn") : null;
			int on = List.of(PARTS).indexOf(b.get("on").getAsString());
			if (on < 0) continue;
			Quaternionf q = turn == null ? new Quaternionf() : new Quaternionf().rotationYXZ(turn.get(1).getAsFloat() * Mth.DEG_TO_RAD, turn.get(0).getAsFloat() * Mth.DEG_TO_RAD, turn.get(2).getAsFloat() * Mth.DEG_TO_RAD);
			float u = uv.get(0).getAsFloat(), v = uv.get(1).getAsFloat();
			boxes.add(new Box(on, at.get(0).getAsFloat(), at.get(1).getAsFloat(), at.get(2).getAsFloat(), size.get(0).getAsFloat(), size.get(1).getAsFloat(), size.get(2).getAsFloat(), q,
					new float[] {u / 64 + 0.001F, v / 64 + 0.001F, (u + uv.get(2).getAsFloat()) / 64 - 0.001F, (v + uv.get(3).getAsFloat()) / 64 - 0.001F}, of(b, "sway", 0), b.has("when") ? b.get("when").getAsString() : ""));
		}
	}

	private static float of(JsonObject o, String name, float otherwise) {
		return o.has(name) ? o.get(name).getAsFloat() : otherwise;
	}

	/** The middle of one pixel in the corner of the picture that no part of the body uses. */
	private static float[] dot(int x, int y) {
		return new float[] {(x + 0.5F) / 64, (y + 0.5F) / 64};
	}

	public static Look of(Who who, boolean hurt) {
		return ALL.computeIfAbsent(who.file(hurt), w -> {
			try (InputStream in = Look.class.getResourceAsStream("/assets/b2/people/" + w + ".json")) {
				if (in != null) return new Look(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			} catch (IOException | RuntimeException e) {
				B2Mod.LOG.error("The look of {} cannot be read", w, e);
			}
			return new Look(new JsonObject());
		});
	}
}
