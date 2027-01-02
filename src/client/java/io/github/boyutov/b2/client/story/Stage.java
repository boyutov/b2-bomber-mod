package io.github.boyutov.b2.client.story;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.land.FarLand;
import io.github.boyutov.b2.net.CuePayload;
import io.github.boyutov.b2.net.ReplyPayload;
import io.github.boyutov.b2.story.Lines;
import io.github.boyutov.b2.story.land.Strait;
import io.github.boyutov.b2.story.land.StraitGenerator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** What the story shows to this player at the moment. The server sends it, {@link io.github.boyutov.b2.client.hud.StoryBoard} draws it. */
public final class Stage {
	/** Somebody speaks. @param person who stands there, or -1 on the radio */
	public record Speech(Lines.Line line, int person, long since) {
	}

	/** A question with its answers. */
	public static final class Question {
		public final String id;
		public final List<String> options;
		/** Ticks to think, 0 without a limit. */
		public final int ticks;
		public int left, pointed;
		/** How the other players would decide. */
		public final Map<String, Integer> votes = new LinkedHashMap<>();

		private Question(String id, List<String> options, int ticks) {
			this.id = id;
			this.options = options;
			this.ticks = ticks;
			left = ticks;
		}
	}

	/** A text with values. */
	public record Words(String key, Object[] with) {
		static Words of(CompoundTag t) {
			ListTag list = t.getListOrEmpty("with");
			Object[] with = new Object[list.size()];
			for (int i = 0; i < with.length; i++) with[i] = list.getStringOr(i, "");
			return new Words(t.getStringOr("key", ""), with);
		}

		public Component in(String group) {
			return Component.translatable("b2." + group + "." + key, with);
		}
	}

	/** A place, or something that moves. */
	public record Place(Words label, @Nullable Vec3 at, int on) {
		static Place of(CompoundTag t) {
			return new Place(Words.of(t), t.contains("x") ? new Vec3(t.getDoubleOr("x", 0), t.getDoubleOr("y", 0), t.getDoubleOr("z", 0)) : null, t.getIntOr("on", -1));
		}

		/** Where it is now, or null when it is not there. @param up blocks above the feet of an entity */
		public @Nullable Vec3 now(float partial, double up) {
			if (at != null) return at;
			Entity e = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(on);
			return e == null ? null : e.getPosition(partial).add(0, up, 0);
		}
	}

	/** How loud everything but a voice is at the moment, 0 to 1. */
	public static float others() {
		return Speaker.others();
	}

	/** Something that appears for a while. */
	public record Note(String kind, Words words, int ticks, long since) {
	}

	/** Seconds for which the key has to be held to skip a scene. */
	private static final int HOLD = 18;

	private static long now;
	private static boolean scene;
	private static float bars, barsOld;
	/** The black in front of the picture: how dense it is, and where it goes. */
	private static float veil, veilOld, veilTo, veilStep;
	private static @Nullable Speech speech;
	private static @Nullable Question question;
	private static @Nullable Words goal, hint;
	private static long goalSince, hintSince, doneSince = -1000;
	private static @Nullable Words doneGoal;
	private static @Nullable Note title, caption, failed;
	private static final List<Note> REMEMBERED = new ArrayList<>();
	private static final Map<String, Place> MARKS = new LinkedHashMap<>(), SPOTS = new LinkedHashMap<>();
	private static final List<Vec3> RINGS = new ArrayList<>();
	private static float ringSize;
	private static int ringNext;
	private static long ringSince = -1000;
	private static float noise;
	/** A clock that counts the seconds of something: since when, and how many. */
	private static long clockSince = -1000;
	private static int clockFor;
	/** How many real seconds one on the clock takes: in a scene that shows several places one after the other, time goes slower. */
	private static float clockPace = 1;
	private static long flashSince = -1000, staticSince = -1000;
	private static boolean flashShort;
	/** A paper plane stands on the panel of the player's aircraft. */
	private static boolean panel, hold;
	private static String tv = "", tone = "", air = "", around = "";
	private static long tvSince;
	private static int held;
	/** The server waits for the land to appear: the number of its question, and for how many ticks everything has been there. */
	private static int settling, settled;
	private static long settleSince;
	/** A part of the story is being prepared, and nothing else is shown meanwhile. */
	private static boolean loading;
	private static boolean free;
	private static long loadSince;
	/** Somebody who has come later waits for his own land, since this moment, or -1. */
	private static long arriving = -1;
	/** Pictures that the game has drawn so far, and how many there were when the land was looked at last. */
	private static long pictures, looked;
	private static @Nullable String pointed;

	private Stage() {
	}

	// ---- what the others ask ------------------------------------------------------------------------------------------------------

	/** Whether the player is in the world of the story. */
	public static boolean here() {
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && level.dimensionTypeRegistration().is(StraitGenerator.DIMENSION);
	}

	/** The picture belongs to the camera of a scene, and the keys do nothing. */
	public static boolean scene() {
		return scene;
	}

	/** Ticks since the world was entered. */
	public static long now() {
		return now;
	}

	public static float bars(float partial) {
		return Mth.lerp(partial, barsOld, bars);
	}

	public static float veil(float partial) {
		return Mth.lerp(partial, veilOld, veil);
	}

	public static @Nullable Speech speech() {
		return speech;
	}

	/** How much of the planned time of a scene passes in one tick, see {@link Lines.Line#pace}. */
	static float pace() {
		Speech s = speech;
		return s == null || now - s.since >= s.line.ticks() ? 1 : (float) s.line.pace();
	}

	public static @Nullable Question question() {
		return question;
	}

	public static @Nullable Words goal() {
		return goal;
	}

	public static long goalSince() {
		return goalSince;
	}

	/** The goal that has just been reached. */
	public static @Nullable Words doneGoal() {
		return now - doneSince < 50 ? doneGoal : null;
	}

	public static long doneSince() {
		return doneSince;
	}

	public static @Nullable Words hint() {
		return hint;
	}

	public static long hintSince() {
		return hintSince;
	}

	public static @Nullable Note title() {
		return title;
	}

	public static @Nullable Note caption() {
		return caption;
	}

	public static @Nullable Note failed() {
		return failed;
	}

	public static List<Note> remembered() {
		return REMEMBERED;
	}

	public static Map<String, Place> marks() {
		return MARKS;
	}

	/** The sky of the strait never gets quite black, so that something black can be seen in front of it. */
	public static int night(int rgb) {
		return rgb & 0xFF000000 | Math.max(rgb >> 16 & 255, 9) << 16 | Math.max(rgb >> 8 & 255, 13) << 8 | Math.max(rgb & 255, 27);
	}

	/** Whether a mark of the story hangs on somebody. */
	public static boolean marked(int entity) {
		for (Place p : MARKS.values()) if (p.on == entity) return true;
		return false;
	}

	public static Map<String, Place> spots() {
		return SPOTS;
	}

	/** The spot at which the player looks and that is near enough. */
	public static @Nullable String pointed() {
		return pointed;
	}

	public static List<Vec3> rings() {
		return RINGS;
	}

	public static float ringSize() {
		return ringSize;
	}

	public static int ringNext() {
		return ringNext;
	}

	/** Ticks since the last ring was passed. */
	public static long ringFresh() {
		return now - ringSince;
	}

	/** How much the instruments are disturbed, 0 to 1. */
	public static float noise() {
		return noise;
	}

	/** How bright one of the instruments is at the moment: 1 when nothing disturbs it. @param part a number of its own for each, so that they do not all fail at once */
	public static float flicker(int part) {
		if (noise <= 0.02F) return 1;
		// a new state every three ticks; the worse, the more often there is nothing at all
		long n = now / 3 * 31 + part * 977L;
		float a = Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F), b = Mth.frac(Mth.sin(n * 78.233F + 4) * 12543.13F);
		return a < noise * 0.42F ? 0.06F + 0.2F * b : 1 - noise * 0.45F * b;
	}

	/** Seconds on the clock, or -1 when there is none. */
	public static float clock(float partial) {
		float age = (now - clockSince + partial) / 20 / clockPace;
		return clockFor <= 0 ? -1 : age < clockFor ? age : clockPace > 1 ? clockFor : age < clockFor + 0.1F ? age : -1;
	}

	public static int clockFor() {
		return clockFor;
	}

	/** How strongly everything is washed out by a white light, 0 to 1. */
	public static float flash(float partial) {
		float age = now - flashSince + partial;
		if (flashShort) return age > 16 ? 0 : (float) Math.exp(-age / 4);
		return age < 5 ? 1 : age > 70 ? 0 : (float) Math.exp(-(age - 5) / 14);
	}

	/** How much of the picture is lost in interference, 0 to 1. */
	public static float broken(float partial) {
		float age = now - staticSince + partial;
		return age > 46 ? 0 : 1 - age / 46;
	}

	/** For how many ticks the players have been waiting for the picture, or 0. */
	public static long waiting() {
		return settling > 0 && !loading ? now - settleSince : loading && veil == 1 ? now - loadSince : 0;
	}

	/** There is no story here, and the player can change what he has chosen. */
	public static boolean free() {
		return here() && free;
	}

	/** The picture is black, and nobody can fly until it comes back. */
	public static boolean held() {
		return hold;
	}

	public static boolean panel() {
		return panel;
	}

	/** What the television shows, and for how many ticks already. */
	public static String tv() {
		return tv;
	}

	public static long tvFor() {
		return now - tvSince;
	}

	/** How long the key for skipping has been held, 0 to 1. */
	public static float skipping() {
		return Mth.clamp(held / (float) HOLD, 0, 1);
	}

	/** How far somebody opens his mouth, 0 to 1. */
	public static float mouth(int person, float partial) {
		Speech s = speech;
		if (s == null || s.person != person || s.line.mouth().isEmpty()) return 0;
		float at = (now - s.since + partial) / 2;
		int i = Mth.floor(at);
		return Mth.lerp(at - i, open(s, i), open(s, i + 1));
	}

	private static float open(Speech s, int i) {
		return i < 0 || i >= s.line.mouth().length() ? 0 : (s.line.mouth().charAt(i) - '0') / 9F;
	}

	/** The colours of the scene, a name. */
	public static String tone() {
		return tone;
	}

	/** Whether the light of a scene is red like an alarm, 0 to 1; it comes and goes. */
	public static float alarm() {
		return tone.equals("alarm") ? 0.5F + 0.5F * Mth.sin(now * 0.22F) : 0;
	}

	/** Whether the light of a scene is cold, 0 to 1. */
	public static float cold() {
		return tone.equals("cold") || tone.equals("office") ? 1 : tone.equals("grey") || tone.equals("war") ? 0.5F : 0;
	}

	// ---- what the server says --------------------------------------------------------------------------------------------------------

	public static void receive(CuePayload cue) {
		CompoundTag t = cue.data();
		String kind = cue.kind();
		if (kind.startsWith("mark.")) {
			if (t.isEmpty()) MARKS.remove(kind.substring(5));
			else MARKS.put(kind.substring(5), Place.of(t));
			return;
		}
		if (kind.startsWith("spot.")) {
			if (t.isEmpty()) SPOTS.remove(kind.substring(5));
			else SPOTS.put(kind.substring(5), Place.of(t));
			return;
		}
		switch (kind) {
			case "line" -> {
				Lines.Line line = Lines.of(t.getStringOr("key", ""));
				speech = new Speech(line, t.getIntOr("person", -1), now);
				Speaker.say(line, speech.person);
			}
			case "breath" -> Speaker.breathe(t.getStringOr("key", ""), t.getIntOr("person", -1));
			case "sigh" -> Breath.once(t.getStringOr("what", ""));
			case "hush" -> {
				speech = null;
				Speaker.hush();
			}
			case "ask" -> {
				if (t.isEmpty()) question = null;
				else {
					List<String> options = new ArrayList<>();
					ListTag list = t.getListOrEmpty("options");
					for (int i = 0; i < list.size(); i++) options.add(list.getStringOr(i, ""));
					question = new Question(t.getStringOr("id", ""), options, t.getIntOr("ticks", 0));
					Audio.ui("ui_ask", 0.6F, 1);
				}
			}
			case "asked" -> {
				question = null;
				Audio.ui("ui_choice", 0.7F, 1);
			}
			case "vote" -> {
				if (question != null) question.votes.put(t.getStringOr("who", ""), t.getIntOr("n", 0));
			}
			case "goal" -> {
				goal = t.isEmpty() ? null : Words.of(t);
				goalSince = now;
				if (goal != null) Audio.ui("ui_goal", 0.55F, 1);
			}
			case "done" -> {
				doneSince = now;
				Audio.ui("ui_done", 0.7F, 1);
			}
			case "hint" -> {
				hint = t.isEmpty() ? null : Words.of(t);
				hintSince = now;
			}
			case "scene" -> scene(!t.isEmpty());
			case "shot" -> Director.shoot(t);
			case "cut" -> Director.cut();
			case "black" -> {
				arriving = -1;
				veil = veilOld = veilTo = 1;
				veilStep = 0;
			}
			case "dark" -> {
				arriving = -1;
				veil(1, t.getDoubleOr("s", 1));
			}
			case "light" -> {
				arriving = -1;
				failed = null;
				loading = false;
				veil(0, t.getDoubleOr("s", 1));
			}
			case "title" -> {
				title = new Note(kind, Words.of(t), (int) (t.getDoubleOr("s", 5) * 20), now);
				loading = false;
			}
			case "caption" -> caption = new Note(kind, Words.of(t), 130, now);
			case "failed" -> {
				failed = new Note(t.getStringOr("kind", kind), new Words(t.getStringOr("why", ""), new Object[0]), 100000, now);
				if (!loading) loadSince = now + 40;
				loading = true;
				veil(1, 1.6);
				title = caption = null;
				speech = null;
				Speaker.hush();
			}
			case "remember" -> {
				REMEMBERED.add(new Note(t.getStringOr("who", ""), Words.of(t), 130, now));
				Audio.ui("ui_remember", 0.7F, 1);
			}
			case "rings" -> {
				RINGS.clear();
				ListTag list = t.getListOrEmpty("at");
				for (int i = 0; i + 2 < list.size(); i += 3) RINGS.add(new Vec3(list.getFloatOr(i, 0), list.getFloatOr(i + 1, 0), list.getFloatOr(i + 2, 0)));
				ringSize = t.getFloatOr("r", 10);
				ringNext = t.getIntOr("n", 0);
			}
			case "ring" -> {
				ringSince = now;
				Audio.ui("ui_ring", 0.8F, (float) Math.pow(2, Math.min(9, t.getIntOr("n", 1)) / 12.0));
			}
			case "settle" -> {
				settling = t.getIntOr("n", 0);
				settled = 0;
				settleSince = now;
				looked = pictures;
			}
			case "arrive" -> {
				arriving = now;
				settled = 0;
				looked = pictures;
			}
			case "hold" -> hold = !t.isEmpty();
			case "free" -> free = !t.isEmpty();
			case "noise" -> noise = (float) t.getDoubleOr("k", 0);
			case "music" -> Tune.play(t.getStringOr("name", ""), t.getDoubleOr("s", 1));
			case "sound" -> Audio.ui(t.getStringOr("name", ""), (float) t.getDoubleOr("v", 1), (float) t.getDoubleOr("p", 1));
			case "bolt" -> Thunder.strike(new Vec3(t.getDoubleOr("x", 0), t.getDoubleOr("y", 0), t.getDoubleOr("z", 0)));
			case "clock" -> {
				String[] n = t.getStringOr("name", "").split("/");
				clockFor = Mth.clamp((int) parse(n[0]), 0, 60);
				clockPace = n.length > 1 && clockFor > 0 ? Math.max(1, (float) parse(n[1]) / clockFor) : 1;
				clockSince = now;
			}
			case "flash" -> {
				flashSince = now;
				flashShort = t.getStringOr("name", "").equals("short");
				if (!flashShort) clockFor = 0;
			}
			case "static" -> {
				staticSince = now;
				Audio.ui("static", 0.75F, 1);
			}
			case "panel" -> panel = !t.isEmpty();
			case "tone" -> tone = t.getStringOr("name", "");
			case "photo" -> Album.cue(t.getStringOr("name", ""));
			case "jolt" -> {
				float k = (float) t.getDoubleOr("k", 1);
				Director.jolt(k);
				if (k > 1) Breath.flinch();
			}
			case "air" -> air = t.getStringOr("name", "");
			case "around" -> around = t.getStringOr("name", "");
			case "tv" -> {
				tv = t.getStringOr("name", "");
				tvSince = now;
			}
			case "credits" -> Minecraft.getInstance().setScreen(new Credits(t.getStringOr("name", "")));
			default -> { }
		}
	}

	private static double parse(String number) {
		try {
			return Double.parseDouble(number);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static void veil(float to, double seconds) {
		veilTo = to;
		veilStep = seconds <= 0 ? 1 : (float) (1 / (seconds * 20));
	}

	private static void scene(boolean on) {
		if (on && !scene) KeyMapping.releaseAll();
		scene = on;
		held = 0;
		if (!on) Director.cut();
	}

	/** Another world, another story. */
	public static void clear() {
		scene = false;
		bars = barsOld = veil = veilOld = veilTo = noise = 0;
		speech = null;
		question = null;
		goal = hint = doneGoal = null;
		title = caption = failed = null;
		REMEMBERED.clear();
		MARKS.clear();
		SPOTS.clear();
		RINGS.clear();
		tv = tone = air = around = "";
		Album.clear();
		settling = 0;
		loading = false;
		arriving = -1;
		hold = free = false;
		Breath.clear();
		pointed = null;
		clockFor = 0;
		flashSince = staticSince = now - 1000;
		panel = false;
		Director.cut();
		Speaker.reset();
		Tune.clear();
		Ambience.clear();
		Thunder.clear();
	}

	/** The world of the story is dark until the story itself opens the curtain. */
	public static void enter() {
		clear();
		if (!here()) return;
		veil = veilOld = veilTo = 1;
		loading = true;
		loadSince = now;
	}

	// ---- every tick --------------------------------------------------------------------------------------------------------------------

	public static void tick(Minecraft game) {
		now++;
		Director.tick();
		barsOld = bars;
		bars += ((scene ? 1 : 0) - bars) * 0.16F;
		if (Math.abs((scene ? 1 : 0) - bars) < 0.004F) bars = scene ? 1 : 0;
		veilOld = veil;
		veil = Mth.approach(veil, veilTo, veilStep);
		if (goal != null) doneGoal = goal;
		Speaker.tick(now);
		if (speech != null && now - speech.since > speech.line.ticks() + 8) speech = null;
		if (question != null && question.ticks > 0) question.left--;
		if (title != null && now - title.since > title.ticks) title = null;
		if (caption != null && now - caption.since > caption.ticks) caption = null;
		REMEMBERED.removeIf(n -> now - n.since > n.ticks);
		if (scene && game.screen == null && question == null && down(game, GLFW.GLFW_KEY_SPACE)) {
			if (++held == HOLD) ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.SKIP, "", 0));
		} else held = Math.max(0, held - 2);
		if (arriving >= 0 && settling == 0) {
			if (looked != pictures) {
				looked = pictures;
				settled = ready(game) ? settled + 1 : 0;
			}
			if (settled >= 6 || now - arriving > 400) {
				arriving = -1;
				veil(0, 1.5);
			}
		}
		if (settling > 0) {
			// ticks without a new picture say nothing: the camera may still be where it was before
			if (looked != pictures) {
				looked = pictures;
				settled = ready(game) ? settled + 1 : 0;
			}
			if (settled >= 6) {
				ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.READY, "", settling));
				settling = 0;
			}
		}
		Thunder.tick(game);
		Motes.tick(game);
		look(game);
		Tune.sweep();
		Ambience.tick(game);
	}

	/** From so many blocks above the ground on the far land is as good as the near one. */
	private static final int HIGH = 110;

	/** Called for every picture. */
	public static void drawn() {
		pictures++;
	}

	/** What hangs in the air around the camera: ash, dust, or nothing. */
	public static String air() {
		return air;
	}

	/** What is going on around: "war", "ash", "crowd", or nothing on a quiet day. */
	static String around() {
		return around;
	}

	/** Whether the land around the camera has arrived, and what lies in front of it has been made into pictures. */
	private static boolean ready(Minecraft game) {
		if (game.player == null || game.level == null || game.screen != null && !(game.screen instanceof PauseScreen)) return false;
		int far = game.options.getEffectiveRenderDistance(), r = Math.min(3, far - 1), seen = 0, missing = 0;
		Camera camera = game.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		// high in the air the land that the mod draws itself will do, and the real one may come later
		if (eye.y - Math.max(Strait.SEA, Strait.height(Mth.floor(eye.x), Mth.floor(eye.z))) > HIGH && FarLand.there()) return true;
		ChunkPos c = new ChunkPos(BlockPos.containing(eye));
		// the camera may be so far away from the player that some of the land around it never comes
		ChunkPos home = game.player.chunkPosition();
		for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (ChunkTrackingView.isInViewDistance(home.x, home.z, far - 1, c.x + x, c.z + z) && !game.level.getChunkSource().hasChunk(c.x + x, c.z + z)) return false;
		if (game.levelRenderer.hasRenderedAllSections()) return true;
		// farther away chunks go on arriving for a long time, but only the nearest things have to be there
		Vec3 ahead = new Vec3(camera.forwardVector()), up = new Vec3(camera.upVector()), left = new Vec3(camera.leftVector());
		double high = Math.tan(Math.toRadians(Director.active() ? Director.fov() : game.options.fov().get()) / 2) * 0.95, wide = high * game.getWindow().getWidth() / Math.max(1, game.getWindow().getHeight());
		for (int i = -4; i <= 4; i++) for (int j = -2; j <= 2; j++) {
			Vec3 to = eye.add(ahead.add(left.scale(i * wide / 4)).add(up.scale(j * high / 2)).normalize().scale(112));
			BlockHitResult hit = game.level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, game.player));
			if (hit.getType() == HitResult.Type.MISS) continue;
			seen++;
			if (!game.levelRenderer.isSectionCompiledAndVisible(hit.getBlockPos())) missing++;
		}
		return missing * 15 <= seen;
	}

	private static boolean down(Minecraft game, int key) {
		return InputConstants.isKeyDown(game.getWindow(), key);
	}

	/** Finds the spot in front of the player. */
	private static void look(Minecraft game) {
		pointed = null;
		if (game.player == null || SPOTS.isEmpty() || scene || game.player.isPassenger()) return;
		Vec3 eye = game.player.getEyePosition(), view = game.player.getViewVector(1);
		double best = 0.86;
		for (Map.Entry<String, Place> e : SPOTS.entrySet()) {
			Vec3 at = e.getValue().now(1, 1.35);
			if (at == null) continue;
			Vec3 to = at.subtract(eye);
			double far = to.length();
			if (far > 4.2) continue;
			double off = far < 0.6 ? 1 : to.dot(view) / far;
			if (off < best) continue;
			best = off;
			pointed = e.getKey();
		}
	}

	// ---- keys --------------------------------------------------------------------------------------------------------------------------------

	/** @return whether the key means something here and nothing for the game */
	public static boolean key(int key, boolean pressed) {
		Question q = question;
		if (pressed && q != null) {
			int n = key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 ? key - GLFW.GLFW_KEY_1 : key >= GLFW.GLFW_KEY_KP_1 && key <= GLFW.GLFW_KEY_KP_9 ? key - GLFW.GLFW_KEY_KP_1 : key == GLFW.GLFW_KEY_ENTER ? q.pointed : -1;
			if (n >= 0 && n < q.options.size()) {
				answer(n);
				return true;
			}
		}
		// Esc, the function keys and letting go always get through
		return scene && pressed && key != GLFW.GLFW_KEY_ESCAPE && (key < GLFW.GLFW_KEY_F1 || key > GLFW.GLFW_KEY_F25) && key != GLFW.GLFW_KEY_T;
	}

	/** @return whether the click belongs to the story */
	public static boolean click(int button, boolean pressed) {
		if (!pressed) return false;
		boolean seated = Minecraft.getInstance().player != null && Minecraft.getInstance().player.isPassenger();
		if (question != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (scene || !seated)) {
			answer(question.pointed);
			return true;
		}
		if (pointed != null && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
			ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.DEED, "spot:" + pointed, 0));
			Audio.ui("ui_choice", 0.6F, 1.2F);
			return true;
		}
		return scene;
	}

	/** @return whether the wheel moves through the answers */
	public static boolean wheel(double turn) {
		boolean seated = Minecraft.getInstance().player != null && Minecraft.getInstance().player.isPassenger();
		if (question == null || seated && !scene || turn == 0) return scene;
		question.pointed = Math.floorMod(question.pointed + (turn > 0 ? -1 : 1), question.options.size());
		return true;
	}

	private static void answer(int n) {
		if (question == null) return;
		question.pointed = n;
		ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.ANSWER, question.id, n));
	}

	/** Back to the last mark, because the player wants it. */
	/** Whether the voices of the story are turned down. */
	public static boolean mute() {
		return Speaker.mute();
	}

	public static void unmute() {
		Speaker.unmute();
	}

	public static void again() {
		if (here()) ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.AGAIN, "", 0));
	}

	/** To another part of the story. @param place "episode/mark" */
	public static void go(String place) {
		if (here()) ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.AGAIN, place, 0));
	}

	/** Tells the server about something that only this side knows. */
	public static void deed(String what) {
		if (here()) ClientPlayNetworking.send(new ReplyPayload(ReplyPayload.DEED, what, 0));
	}
}
