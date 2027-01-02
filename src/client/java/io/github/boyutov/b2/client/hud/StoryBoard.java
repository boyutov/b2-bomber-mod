package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Keys;
import io.github.boyutov.b2.client.story.Album;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.client.story.Stage.Note;
import io.github.boyutov.b2.client.story.Stage.Place;
import io.github.boyutov.b2.client.story.Stage.Question;
import io.github.boyutov.b2.client.story.Stage.Speech;
import io.github.boyutov.b2.client.story.Stage.Words;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.story.Who;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The story on the screen: what is said, what has to be done and which key does it, questions, titles, and the black between two scenes. */
public final class StoryBoard {
	/** Share of the window that each bar of a scene takes. */
	private static final float BAR = 0.105F;
	private static final int INK = 0xFF05070A;
	private static final Identifier BURN = B2Mod.id("textures/story/burn.png");

	private StoryBoard() {
	}

	/** Lower edge of the hints, pixels: other lines keep clear of it. */
	static float bottom;

	/** Nothing but the picture. */
	private static boolean bare() {
		return Stage.scene() || Minecraft.getInstance().options.hideGui;
	}

	public static void render(GuiGraphics g, float partial) {
		bottom = 0;
		if (!Stage.here()) return;
		g.nextStratum();
		photo(g, partial);
		g.nextStratum();
		Draw.begin(g);
		float bars = Stage.bars(partial), veil = Stage.veil(partial);
		if (!bare() && veil < 0.6F) {
			marks(partial);
			goal(partial);
			// the menu of the game is in the same place
			if (Minecraft.getInstance().screen == null || Minecraft.getInstance().screen instanceof ChatScreen) hint(partial);
			remembered(partial);
		}
		if (bars > 0) {
			float high = Draw.h * BAR * bars;
			Draw.rect(0, 0, Draw.w, high, INK);
			Draw.rect(0, Draw.h - high, Draw.w, high + 1, INK);
			if (bare() && !Minecraft.getInstance().options.hideGui) remembered(partial);
		}
		if (!Minecraft.getInstance().options.hideGui) clock(partial);
		broken(partial);
		if (veil > 0) Draw.rect(0, 0, Draw.w, Draw.h, Draw.alpha(0xFF000000, veil));
		float flash = Stage.flash(partial);
		if (flash > 0.01F) Draw.rect(0, 0, Draw.w, Draw.h, Draw.alpha(0xFFFFFFFF, Minecraft.getInstance().options.hideLightningFlash().get() ? flash * 0.5F : flash));
		if (!Minecraft.getInstance().options.hideGui) {
			float low = subtitles(partial);
			question(low, partial);
			if (Stage.scene()) skip();
		}
		waiting(partial);
		title(partial);
		caption(partial);
		failed(partial);
		Draw.end();
	}

	/** The photo of the last evening, held in front of the camera, whole or as it was found in the ashes. */
	private static void photo(GuiGraphics g, float partial) {
		String how = Album.shown();
		if (how.isEmpty()) return;
		boolean burnt = how.equals("burnt");
		float age = Album.age(partial), k = Mth.clamp(age / 9, 0, 1), soft = k * k * (3 - 2 * k);
		int w = g.guiWidth(), h = g.guiHeight();
		g.fill(0, 0, w, h, Draw.alpha(0xFF0A0706, (burnt ? 0.90F : 0.72F) * soft));
		float high = h * 0.66F, wide = high * Album.WIDE / Album.HIGH, rim = high * 0.035F, grow = 1.10F - 0.10F * soft + age * 0.00022F;
		g.pose().pushMatrix();
		g.pose().translate(w / 2F, h * (0.485F + 0.10F * (1 - soft)));
		g.pose().rotate((burnt ? 0.052F : -0.038F) + 0.02F * (1 - soft) + age * (burnt ? -0.00006F : 0.00005F));
		g.pose().scale(grow * wide / Album.WIDE, grow * wide / Album.WIDE);
		int x = -Album.WIDE / 2, y = -Album.HIGH / 2, r = Math.round(rim * Album.WIDE / wide), ink = Math.round(255 * soft) << 24 | 0xFFFFFF;
		g.fill(x - r - 8, y - r + 10, x + Album.WIDE + r + 4, y + Album.HIGH + r * 3 + 14, Draw.alpha(0xFF000000, 0.35F * soft));
		g.fill(x - r, y - r, x + Album.WIDE + r, y + Album.HIGH + r * 3, Draw.alpha(burnt ? 0xFFCFC2A8 : 0xFFF4F0E6, soft));
		g.blit(RenderPipelines.GUI_TEXTURED, Album.picture(), x, y, 0, 0, Album.WIDE, Album.HIGH, Album.WIDE, Album.HIGH, Album.WIDE, Album.HIGH, burnt ? Math.round(255 * soft) << 24 | 0xC8B49A : ink);
		if (burnt) g.blit(RenderPipelines.GUI_TEXTURED, BURN, x - r - 4, y - r - 4, 0, 0, Album.WIDE + 2 * r + 8, Album.HIGH + 4 * r + 8, 480, 320, 480, 320, ink);
		g.pose().popMatrix();
	}

	/** How visible something is that comes and goes, 0 to 1. */
	private static float fresh(long since, int ticks, float partial, float in, float out) {
		float age = Stage.now() - since + partial;
		return Mth.clamp(Math.min(age / in, (ticks - age) / out), 0, 1);
	}

	// ---- letters and keys -------------------------------------------------------------------------------------------------------------

	/** The keys that may stand in a text. */
	private static Component key(String name) {
		Options o = Minecraft.getInstance().options;
		KeyMapping k = switch (name) {
			case "forward" -> o.keyUp;
			case "back" -> o.keyDown;
			case "left" -> o.keyLeft;
			case "right" -> o.keyRight;
			case "jump" -> o.keyJump;
			case "sneak" -> o.keyShift;
			case "attack" -> o.keyAttack;
			case "use" -> o.keyUse;
			case "camera" -> o.keyTogglePerspective;
			case "gear" -> Keys.GEAR;
			case "bay" -> Keys.BAY;
			case "lock" -> Keys.LOCK;
			case "rocket" -> Keys.ROCKET;
			case "decoys" -> Keys.DECOYS;
			case "sight" -> Keys.SIGHT;
			case "look" -> Keys.LOOK;
			case "behind" -> Keys.BACK;
			case "help" -> Keys.HELP;
			case "menu" -> Keys.MENU;
			default -> null;
		};
		return k == null ? Component.translatable("b2.key." + name) : k.getTranslatedKeyMessage();
	}

	/** Pieces of a text: words, and the names of keys in frames. */
	private record Piece(String text, boolean key, boolean space, float width) {
	}

	private static List<List<Piece>> lay(String text, float size, float wide) {
		List<List<Piece>> lines = new ArrayList<>();
		for (String paragraph : text.split("\n")) {
			List<Piece> line = new ArrayList<>();
			float x = 0, gap = Draw.width(" ", size, 0) + Hud.u(1);
			for (String word : paragraph.split(" ")) {
				List<Piece> pieces = new ArrayList<>();
				float w = 0;
				for (int i = 0; i < word.length(); ) {
					int open = word.indexOf('{', i), end = open < 0 ? word.length() : open;
					if (end > i) {
						String s = word.substring(i, end);
						pieces.add(new Piece(s, false, pieces.isEmpty(), Draw.width(s, size, 0)));
						w += pieces.getLast().width;
					}
					if (open < 0) break;
					int close = word.indexOf('}', open);
					if (close < 0) break;
					String s = key(word.substring(open + 1, close)).getString();
					if (s.length() < 4) s = s.toUpperCase();
					pieces.add(new Piece(s, true, pieces.isEmpty(), Draw.width(s, size * 0.86F, 0) + Hud.u(size * 0.8F)));
					w += pieces.getLast().width;
					i = close + 1;
				}
				if (x > 0 && x + gap + w > wide) {
					lines.add(line);
					line = new ArrayList<>();
					x = 0;
				}
				x += (x > 0 ? gap : 0) + w;
				line.addAll(pieces);
			}
			lines.add(line);
		}
		return lines;
	}

	private static float width(List<Piece> line, float size) {
		float x = 0, gap = Draw.width(" ", size, 0) + Hud.u(1);
		for (int i = 0; i < line.size(); i++) x += (i > 0 && line.get(i).space ? gap : 0) + line.get(i).width;
		return x;
	}

	/** @param y the line on which the letters stand, @param align 0 left, 1 centred, 2 right */
	private static void draw(List<Piece> line, float x, float y, float size, int align, int colour) {
		float gap = Draw.width(" ", size, 0) + Hud.u(1);
		x -= align == 0 ? 0 : width(line, size) / (align == 1 ? 2 : 1);
		for (int i = 0; i < line.size(); i++) {
			Piece p = line.get(i);
			if (i > 0 && p.space) x += gap;
			if (p.key) cap(p.text, x, y, p.width, size, colour);
			else Draw.text(p.text, x, y, size, 0, colour);
			x += p.width;
		}
	}

	/** A key: its name in a frame. */
	private static void cap(String name, float x, float y, float width, float size, int colour) {
		float high = Hud.u(size * 1.34F), top = y - Hud.u(size * 0.36F) - high / 2, pad = Hud.u(size * 0.12F), l = Math.round(x + pad), r = Math.round(x + width - pad), t = Math.round(top), b = Math.round(top + high);
		int frame = Draw.alpha(colour, 0.75F);
		Draw.rect(l, t, r - l, b - t, Draw.alpha(0xFF000000, 0.34F * (colour >>> 24) / 255));
		Draw.line(l, t, r, t, 1.2F, frame);
		Draw.line(l, b, r, b, 2.2F, frame);
		Draw.line(l, t, l, b, 1.2F, frame);
		Draw.line(r, t, r, b, 1.2F, frame);
		Draw.text(name, x + width / 2, y - Hud.u(size * 0.03F), size * 0.86F, 1, colour);
	}

	/** A band of shade that fades to both sides. */
	private static void band(float cx, float top, float wide, float high, float k) {
		int dark = Draw.alpha(0xFF000000, 0.42F * k), none = 0;
		Draw.shaded(cx - wide, top, wide * 0.45F, high, none, dark, none, dark);
		Draw.rect(cx - wide * 0.55F, top, wide * 1.1F, high, dark);
		Draw.shaded(cx + wide * 0.55F, top, wide * 0.45F, high, dark, none, dark, none);
	}

	// ---- what there is to do ------------------------------------------------------------------------------------------------------------

	private static void goal(float partial) {
		Words goal = Stage.goal(), done = Stage.doneGoal();
		boolean over = goal == null && done != null;
		if (goal == null && done == null) return;
		Words w = over ? done : goal;
		float k = over ? fresh(Stage.doneSince(), 50, partial, 1, 16) : fresh(Stage.goalSince(), 1 << 30, partial, 10, 1);
		if (over && Stage.doneSince() < 0) return;
		List<String> lines = Draw.wrap(w.in("goal").getString(), 23, Hud.u(470));
		float right = Draw.w - Hud.u(Hud.EDGE), y = Hud.u(48);
		Hud.shade(true, Hud.u(640), y + Hud.u(8 + 28 * lines.size()));
		Draw.label(Component.translatable(over ? "b2.goal.done" : "b2.goal.now"), right - (1 - k) * Hud.u(30), y, 15, 2, Draw.alpha(over ? Draw.GREEN : Draw.AMBER, k));
		y += Hud.u(31);
		for (String line : lines) {
			Draw.text(line, right - (1 - k) * Hud.u(30), y, 23, 2, Draw.alpha(over ? Draw.GREEN : Draw.WHITE, k));
			y += Hud.u(28);
		}
	}

	private static void hint(float partial) {
		Words hint = Stage.hint();
		if (hint == null) return;
		float k = fresh(Stage.hintSince(), 1 << 30, partial, 9, 1), size = 25;
		List<List<Piece>> lines = lay(hint.in("hint").getString(), size, Hud.u(820));
		float top = Hud.u(Hud.aircraft() == null ? 128 : 150), high = Hud.u(30 + 38 * lines.size()), wide = Hud.u(330);
		for (List<Piece> line : lines) wide = Math.max(wide, width(line, size) * 0.5F + Hud.u(150));
		band(Draw.w / 2F, top, wide, high, k);
		float y = top + Hud.u(43);
		for (List<Piece> line : lines) {
			draw(line, Draw.w / 2F, y, size, 1, Draw.alpha(Draw.WHITE, k));
			y += Hud.u(38);
		}
		bottom = top + high;
	}

	/** Who will not forget what the player has done. */
	private static void remembered(float partial) {
		// other mods like the uppermost corner for their numbers
		float y = Stage.scene() ? Draw.h * BAR - Hud.u(24) : Hud.u(92);
		for (Note n : List.copyOf(Stage.remembered())) {
			float k = fresh(n.since(), n.ticks(), partial, 12, 24);
			Who who = Who.of(n.kind());
			String text = n.words().in("remember").getString();
			float x = Hud.u(Hud.EDGE + 18) - (1 - k) * Hud.u(24);
			Draw.rect(x - Hud.u(14), y - Hud.u(19), Math.max(2, Hud.u(3)), Hud.u(26), Draw.alpha(who.colour, k));
			Draw.text(text, x, y, 21, 0, Draw.alpha(Draw.WHITE, k));
			y += Hud.u(36);
		}
	}

	// ---- marks in the world -----------------------------------------------------------------------------------------------------------------

	private static void marks(float partial) {
		Minecraft game = Minecraft.getInstance();
		if (game.player == null) return;
		B2Entity a = Hud.aircraft();
		Vec3 me = game.player.getPosition(partial);
		for (Place p : List.copyOf(Stage.marks().values())) {
			Vec3 at = p.now(partial, a == null ? 2.3 : 3);
			if (at == null) continue;
			double far = me.distanceTo(at);
			if (far < (a == null ? 3.5 : 40)) continue;
			float[] q = Draw.project(at);
			Component label = p.label().in("mark");
			if (!Draw.visible(q, 44)) {
				Hud.arrow(at, q == null, 1, a == null ? 40 : 48, (int) far, Draw.GREEN);
				continue;
			}
			float size = a == null ? 30 : 40;
			Draw.symbol(Mark.DIAMOND, q[0], q[1], size, 0, 1.6F, Draw.GREEN);
			Draw.symbol(Mark.DOT, q[0], q[1], size * 0.22F, 0, Draw.GREEN);
			Draw.label(label, q[0], q[1] - Hud.u(size * 0.5F + 8), 16, 1, Draw.GREEN);
			Draw.text(Draw.distance(far), q[0], q[1] + Hud.u(size * 0.5F + 20), 17, 1, Draw.GREEN);
		}
		if (!Stage.rings().isEmpty() && a != null) ring(me);
		if (a != null || Stage.question() != null) return;
		for (Map.Entry<String, Place> e : List.copyOf(Stage.spots().entrySet())) {
			Vec3 at = e.getValue().now(partial, 1.5);
			if (at == null) continue;
			double far = me.distanceTo(at);
			float[] q = Draw.project(at);
			if (q == null || far > 60) {
				if (q == null && far > 3) Hud.arrow(at, true, 0.9F, 34, (int) far, Draw.alpha(Draw.WHITE, 0.8F));
				continue;
			}
			boolean here = e.getKey().equals(Stage.pointed());
			String label = e.getValue().label().in("spot").getString();
			if (here) {
				List<Piece> line = lay("{use} " + label, 23, Hud.u(700)).getFirst();
				band(q[0], q[1] - Hud.u(27), width(line, 23) * 0.5F + Hud.u(90), Hud.u(40), 1);
				draw(line, q[0], q[1], 23, 1, Draw.WHITE);
			} else {
				if (!Draw.visible(q, 30)) {
					if (far > 3) Hud.arrow(at, false, 0.9F, 34, (int) far, Draw.alpha(Draw.WHITE, 0.8F));
					continue;
				}
				float pulse = 0.75F + 0.25F * Mth.sin((Stage.now() + partial) * 0.16F);
				Draw.symbol(Mark.DOT, q[0], q[1], 13, 0, Draw.alpha(Draw.WHITE, pulse));
				Draw.ring(q[0], q[1], Hud.u(11), 1.2F, Draw.alpha(Draw.WHITE, pulse * 0.6F));
				if (far > 6) Draw.text(Draw.distance(far), q[0], q[1] + Hud.u(30), 15, 1, Draw.DIM);
			}
		}
	}

	/** The way to the next ring when it is out of sight, and how many are left. */
	private static void ring(Vec3 me) {
		int n = Stage.ringNext(), all = Stage.rings().size();
		if (n >= all) return;
		Vec3 at = Stage.rings().get(n);
		float[] q = Draw.project(at);
		double far = me.distanceTo(at);
		if (!Draw.visible(q, 60)) Hud.arrow(at, q == null, 1, 52, (int) far, Draw.AMBER);
		else {
			// above the ring, where the sight does not cover it; whoever is as near as that does not need it any more
			float[] top = Draw.project(at.add(0, Stage.ringSize(), 0));
			if (top != null && Math.hypot(top[0] - q[0], top[1] - q[1]) < Draw.h * 0.28F) Draw.text((n + 1) + " / " + all, top[0], top[1] - Hud.u(12), 20, 1, Draw.AMBER);
		}
	}

	// ---- the third mark --------------------------------------------------------------------------------------------------------------------------

	/** A clock at the top: one stroke for every second, and the last ones are red. In a scene it stands on the black bar. */
	private static void clock(float partial) {
		float t = Stage.clock(partial);
		if (t < 0) return;
		int all = Stage.clockFor();
		boolean late = t > all - 3, scene = Stage.scene();
		float cx = Draw.w / 2F, k = Math.min(1, t * 4), step = Hud.u(scene ? 24 : 30), size = scene ? 34 : 46;
		int colour = Draw.alpha(late ? Draw.RED : Draw.AMBER, k);
		String text = String.format("%02d", Math.min(all, (int) t)), tenth = "," + (int) (t * 10) % 10;
		float line, under;
		if (scene) {
			line = Draw.h * BAR * 0.5F + Hud.u(6);
			under = line + Hud.u(20);
			cx += step * all / 2 - Hud.u(40);
			Draw.label(Component.translatable("b2.clock.third"), cx - Hud.u(64), line, 17, 2, colour);
		} else {
			line = Hud.u(230);
			under = line + Hud.u(20);
			band(cx, line - Hud.u(72), Hud.u(360), Hud.u(118), k);
			Draw.label(Component.translatable("b2.clock.third"), cx, line - Hud.u(44), 17, 1, colour);
		}
		Draw.text(text, cx + Hud.u(4), line, size, 2, colour);
		Draw.text(tenth, cx + Hud.u(6), line, size * 0.65F, 0, Draw.alpha(colour, 0.8F * k));
		float x = Draw.w / 2F - step * (all - 1) / 2;
		for (int i = 0; i < all; i++, x += step) {
			float on = Mth.clamp(t - i, 0, 1);
			Draw.rect(x - step * 0.38F, under, step * 0.76F, Math.max(2, Hud.u(4)), Draw.alpha(Draw.WHITE, 0.16F * k));
			if (on > 0) Draw.rect(x - step * 0.38F, under, step * 0.76F * on, Math.max(2, Hud.u(4)), Draw.alpha(i >= all - 3 ? Draw.RED : Draw.AMBER, k));
		}
	}

	/** Bands of interference across the picture. */
	private static void broken(float partial) {
		float k = Stage.broken(partial);
		if (k <= 0) return;
		java.util.Random random = new java.util.Random(Stage.now() / 2 * 7919);
		for (int i = 0; i < 46 * k + 6; i++) {
			float y = random.nextFloat() * Draw.h, high = 1 + random.nextFloat() * random.nextFloat() * Hud.u(26), x = random.nextFloat() * Draw.w * 0.7F - Draw.w * 0.2F, wide = Draw.w * (0.15F + random.nextFloat() * 0.9F);
			int grey = 130 + random.nextInt(126);
			Draw.rect(x, y, wide, high, Draw.alpha(0xFF000000 | grey << 16 | grey << 8 | Math.min(255, grey + 14), (0.05F + 0.3F * random.nextFloat()) * k));
		}
	}

	// ---- what is said ------------------------------------------------------------------------------------------------------------------------

	/** Whoever has his voices turned down reads under the first words how to turn them up: when this was written last, and how often. */
	private static long noted = -1;
	private static int notes;

	/** @return the upper edge of the words, pixels */
	private static float subtitles(float partial) {
		boolean seated = Hud.aircraft() != null && !Stage.scene();
		float size = 27, step = Hud.u(36), low = Draw.h - Hud.u(seated ? 128 : Stage.scene() ? 48 : 118);
		Speech s = Stage.speech();
		if (s == null) return low + step * 0.4F;
		float k = Math.min(1, (Stage.now() - s.since() + partial) / 4);
		Who who = s.line().who();
		String name = who.name(s.line().radio()).getString(), text = Component.translatable("b2.story." + s.line().key()).getString();
		List<String> lines = Draw.wrap(text, size, Hud.u(980));
		float top = low - step * (lines.size() - 1), wide = Hud.u(200);
		for (String line : lines) wide = Math.max(wide, Draw.width(line, size, 0) / 2 + Hud.u(130));
		if (!Stage.scene() || Stage.bars(partial) < 0.9F) band(Draw.w / 2F, top - Hud.u(66), wide, low - top + Hud.u(84), k);
		float y = top;
		for (String line : lines) {
			Draw.text(line, Draw.w / 2F, y, size, 1, Draw.alpha(Draw.WHITE, k));
			y += step;
		}
		float at = top - Hud.u(38), half = Draw.width(name.toUpperCase(), 17, 17 * 0.06F) / 2;
		Draw.label(Component.literal(name), Draw.w / 2F, at, 17, 1, Draw.alpha(who.colour, k));
		if (s.line().radio()) {
			// three waves on both sides of the call sign
			for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 3; i++) {
				float beat = 0.35F + 0.65F * Math.abs(Mth.sin((Stage.now() + partial) * 0.5F - i * 0.9F)), x = Draw.w / 2F + side * (half + Hud.u(14 + i * 7)), h = Hud.u((13 - i * 3) * beat + 3);
				Draw.line(x, at - Hud.u(6) - h / 2, x, at - Hud.u(6) + h / 2, 1.6F, Draw.alpha(who.colour, k * (0.85F - i * 0.22F)));
			}
		} else if (!Stage.scene()) aside(s, half, at, Draw.alpha(who.colour, k), partial);
		if (Stage.mute()) {
			if (noted != s.since()) {
				noted = s.since();
				notes++;
			}
			if (notes <= 8) Draw.text(Component.translatable("b2.mute.note").getString(), Draw.w / 2F, low + Hud.u(28), 17, 1, Draw.alpha(Draw.AMBER, 0.9F * k));
		}
		return top - Hud.u(66);
	}

	/** Whoever speaks from beside the player or from behind him can be found: an arrow next to his name says where to turn. */
	private static void aside(Speech s, float half, float at, int colour, float partial) {
		Minecraft game = Minecraft.getInstance();
		Entity e = game.level == null || game.player == null ? null : game.level.getEntity(s.person());
		if (e == null || Draw.visible(Draw.project(e.getEyePosition(partial)), 0)) return;
		Vec3 way = e.getPosition(partial).subtract(game.player.getPosition(partial));
		float off = Mth.wrapDegrees((float) Math.toDegrees(Mth.atan2(-way.x, way.z)) - game.player.getViewYRot(partial));
		int side = off < 0 ? -1 : 1;
		float x = Draw.w / 2F + side * (half + Hud.u(18 + 3 * Mth.sin((Stage.now() + partial) * 0.3F))), y = at - Hud.u(6), r = Hud.u(6);
		for (int i = 0; i < 2; i++, x += side * Hud.u(9)) {
			Draw.line(x, y - r, x + side * r, y, 1.8F, colour);
			Draw.line(x + side * r, y, x, y + r, 1.8F, colour);
		}
	}

	private static void question(float low, float partial) {
		Question q = Stage.question();
		if (q == null) return;
		float size = 24, row = Hud.u(44), y = low - Hud.u(24) - row * (q.options.size() - 1), wide = Hud.u(300);
		List<String> texts = new ArrayList<>();
		for (String o : q.options) texts.add(Component.translatable("b2.story." + o).getString());
		for (String t : texts) wide = Math.max(wide, Draw.width(t, size, 0) / 2 + Hud.u(150));
		band(Draw.w / 2F, y - Hud.u(38), wide, row * q.options.size() + Hud.u(q.ticks > 0 ? 24 : 12), 1);
		boolean seated = Hud.aircraft() != null && !Stage.scene();
		for (int i = 0; i < texts.size(); i++) {
			boolean chosen = !seated && i == q.pointed;
			List<Piece> line = new ArrayList<>(lay("{" + (i + 1) + "} " + texts.get(i), size, Hud.u(1400)).getFirst());
			float x = Draw.w / 2F - wide + Hud.u(130);
			if (chosen) Draw.rect(x - Hud.u(18), y - Hud.u(27), Math.max(2, Hud.u(3)), Hud.u(36), Draw.AMBER);
			draw(line, x, y, size, 0, chosen ? Draw.WHITE : Draw.DIM);
			int n = i;
			String votes = String.join(", ", q.votes.entrySet().stream().filter(v -> v.getValue() == n).map(Map.Entry::getKey).toList());
			if (!votes.isEmpty()) Draw.text(votes, Draw.w / 2F + wide - Hud.u(40), y, 17, 2, Draw.BLUE);
			y += row;
		}
		if (q.ticks > 0) {
			float k = Mth.clamp((q.left - partial) / q.ticks, 0, 1), w = wide * 1.1F * k;
			Draw.rect(Draw.w / 2F - w / 2, y - Hud.u(25), w, Math.max(2, Hud.u(3)), k < 0.3F ? Draw.RED : Draw.AMBER);
		}
	}

	private static void skip() {
		float k = Stage.skipping();
		if (k <= 0) return;
		String text = Component.translatable("b2.story.skip").getString();
		float x = Draw.w - Hud.u(60), y = Draw.h - Hud.u(44), w = Draw.width(text, 18, 0);
		Draw.text(text, x, y, 18, 2, Draw.WHITE);
		Draw.rect(x - w, y + Hud.u(9), w, Math.max(1, Hud.u(2)), Draw.FAINT);
		Draw.rect(x - w, y + Hud.u(9), w * k, Math.max(1, Hud.u(2)), Draw.AMBER);
	}

	/** A small radar turns in the corner while the land is being made. */
	private static void waiting(float partial) {
		float age = Stage.waiting() + partial - 50, k = Mth.clamp(age / 20, 0, 1) * Stage.veil(partial);
		if (k <= 0) return;
		float r = Hud.u(17), x = Draw.w - Hud.u(70), y = Draw.h - Hud.u(66), turn = (Stage.now() + partial) * 7 % 360;
		Draw.ring(x, y, r, 1.2F, Draw.alpha(Draw.WHITE, 0.4F * k));
		Draw.sector(x, y, r, turn - 70, turn, 0x00FFFFFF, Draw.alpha(Draw.WHITE, 0.4F * k));
	}

	// ---- titles ----------------------------------------------------------------------------------------------------------------------------------

	private static void title(float partial) {
		Note n = Stage.title();
		if (n == null) return;
		float k = fresh(n.since(), n.ticks(), partial, 24, 24), age = (Stage.now() - n.since() + partial) / n.ticks(), cx = Draw.w / 2F, y = Draw.h * 0.47F;
		String above = Component.translatable("b2.title." + n.words().key() + ".above").getString(), name = Component.translatable("b2.title." + n.words().key(), n.words().with()).getString();
		float spread = 5 + 5 * age, wide = Draw.width(name, 66, spread) / 2;
		if (!above.startsWith("b2.title")) Draw.text(above.toUpperCase(), cx, y - Hud.u(74), 22, 1, 6, Draw.alpha(Draw.AMBER, k));
		Draw.text(name, cx, y, 66, 1, spread, Draw.alpha(Draw.WHITE, k));
		for (int side = -1; side <= 1; side += 2) {
			int a = Draw.alpha(Draw.WHITE, 0.6F * k), b = a & 0xFFFFFF;
			float w = wide * Math.min(1, age * 5);
			Draw.shaded(side < 0 ? cx - w : cx, y + Hud.u(34), w, Math.max(1, Hud.u(1.4F)), side < 0 ? b : a, side < 0 ? a : b, side < 0 ? b : a, side < 0 ? a : b);
		}
		String below = Component.translatable("b2.title." + n.words().key() + ".below").getString();
		if (!below.startsWith("b2.title")) Draw.text(below, cx, y + Hud.u(76), 24, 1, 1.5F, Draw.alpha(Draw.DIM, k));
	}

	private static void caption(float partial) {
		Note n = Stage.caption();
		if (n == null) return;
		String[] lines = n.words().in("caption").getString().split("\n");
		// the radar is in this corner when somebody flies
		float y = Draw.h - Hud.u(Hud.aircraft() != null && !Stage.scene() ? 330 : 170), age = Stage.now() - n.since() + partial;
		for (int i = 0; i < lines.length; i++) {
			// typed letter by letter, like the log of a mission
			int shown = Mth.clamp((int) ((age - i * 14) * 1.3F), 0, lines[i].length());
			if (shown == 0) continue;
			float k = Mth.clamp((n.ticks() - age) / 18, 0, 1);
			Draw.text(lines[i].substring(0, shown) + (shown < lines[i].length() ? "_" : ""), Hud.u(74), y, i == 0 ? 30 : 21, 0, i == 0 ? 1.5F : 0.8F, Draw.alpha(i == 0 ? Draw.WHITE : Draw.DIM, k));
			y += Hud.u(i == 0 ? 34 : 28);
		}
	}

	private static void failed(float partial) {
		Note n = Stage.failed();
		if (n == null) return;
		float k = Mth.clamp((Stage.now() - n.since() + partial - 16) / 20, 0, 1), cx = Draw.w / 2F, y = Draw.h * 0.48F;
		Draw.text(n.words().in(n.kind()).getString(), cx, y, 44, 1, 2, Draw.alpha(Draw.WHITE, k));
		if (n.kind().equals("failed") && !n.words().key().equals("wish")) Draw.text(Component.translatable(Stage.free() ? "b2.failed.anew" : "b2.failed.again").getString(), cx, y + Hud.u(50), 21, 1, 1, Draw.alpha(Draw.DIM, k));
	}
}
