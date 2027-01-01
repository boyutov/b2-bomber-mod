package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.client.Cruise;
import io.github.boyutov.b2.client.Gun;
import io.github.boyutov.b2.client.Head;
import io.github.boyutov.b2.client.Keys;
import io.github.boyutov.b2.client.PilotController;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.Stunts;
import io.github.boyutov.b2.client.Threats;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.client.mixin.ChatAccessor;
import io.github.boyutov.b2.client.mixin.GuiAccessor;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.Puppet;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.net.RadarPayload;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.world.Mission;
import io.github.boyutov.b2.world.Runway;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/** The head-up display of the pilot: thin lines and letters, and only what is needed at the moment. */
public final class Hud {
	private static final Identifier VIGNETTE = B2Mod.id("textures/gui/sight.png");
	/** Room between the instruments and the edges of the window, as in one with 1080 lines. */
	static final float EDGE = 32;
	/** How long something from the chat stays, ticks, and how many lines of it there can be. */
	private static final int CHAT_STAYS = 200, CHAT_LINES = 6;
	private static int help = 20 * 40;
	/** The player has asked for the list of keys himself. */
	private static boolean wanted;

	private Hud() {
	}

	/** The aircraft whose instruments are on the screen, or null. */
	public static B2Entity aircraft() {
		Minecraft game = Minecraft.getInstance();
		return game.player != null && game.player.getVehicle() instanceof B2Entity a ? a : null;
	}

	public static void setFov(float degrees) {
		Draw.fov = degrees;
	}

	/** Height of the view, degrees. */
	public static float fov() {
		return Draw.fov;
	}

	public static void tick() {
		B2Entity a = aircraft();
		if (a == null) {
			RadarScope.reset();
			return;
		}
		RadarScope.tick(a);
		while (Keys.HELP.consumeClick()) {
			help = listed() ? 0 : 20 * 60 * 60;
			wanted = true;
		}
		if (help > 0) help--;
	}

	/** Pixels for a length in a window with 1080 lines. */
	static float u(float length) {
		return length * Draw.s;
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		B2Entity a = aircraft();
		Minecraft game = Minecraft.getInstance();
		// a scene belongs to the camera alone
		if (game.options.hideGui || Stage.scene()) return;
		if (a == null && (Briefing.mission() == null || game.getDebugOverlay().showDebugScreen())) {
			MissionBoard.rest();
			return;
		}
		if (a != null && Sight.active()) g.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, 0, 0, 0, 0, g.guiWidth(), g.guiHeight(), 256, 256, 256, 256, 0xFFFFFFFF);
		Draw.begin(g);
		if (a == null) MissionBoard.render(null);
		else instruments(a, delta.getGameTimeDeltaPartialTick(false));
		Draw.end();
	}

	private static void instruments(B2Entity a, float partial) {
		boolean pilot = a.isLocalPilot(), sight = Sight.active(), ground = a.has(B2Entity.GROUND);
		Vec3 v = a.velocity();
		double speed = v.length();
		disturbed(1);
		if (sight) sight(a);
		else attitude(a, speed, v, ground, partial);
		marks(a, partial);
		if (pilot && !sight) gun(a, partial);
		disturbed(2);
		numbers(a, v, speed);
		disturbed(3);
		heading(a);
		float radius = u(112);
		disturbed(4);
		RadarScope.draw(a, u(EDGE) + radius, Draw.h - u(EDGE) - radius, radius, partial);
		disturbed(5);
		status(a, ground);
		Draw.disturb(1, 0, 0);
		if (pilot && !Stunts.active()) landing(a, v, ground);
		if (pilot && !sight) stunts(a, partial);
		if (listed() && !sight) help(a);
		if (Head.rear()) rear();
		MissionBoard.render(a);
		messages(a, ground);
	}

	/** In the story somebody explains the keys one by one, so the list only comes when it is wanted. */
	private static boolean listed() {
		return help > 0 && (wanted || !Stage.here());
	}

	/** In the noise of the third mark the instruments flicker and jump. */
	private static void disturbed(int part) {
		float k = Stage.flicker(part), jump = k < 0.3F ? u(9) : k < 0.75F ? u(3) : 0;
		Draw.disturb(k, (Stage.now() / 3 + part) % 2 == 0 ? jump : -jump, 0);
	}

	// ---- attitude --------------------------------------------------------------------------------------------------------

	private static void attitude(B2Entity a, double speed, Vec3 v, boolean ground, float partial) {
		Vec3 middle = a.toWorld(0, 0, 0, partial), nose = a.toWorld(0, 0, -10, partial).subtract(middle).normalize();
		Vector3fc eyes = Minecraft.getInstance().gameRenderer.getMainCamera().forwardVector();
		// not for somebody who looks around or back
		if (Minecraft.getInstance().options.getCameraType().isFirstPerson() && nose.dot(new Vec3(eyes.x(), eyes.y(), eyes.z())) > 0.45) rungs(nose, a.toWorld(0, 10, 0, partial).subtract(middle).normalize(), a.has(B2Entity.STUNT));
		// the cross of the cannon says the same as these, and the target has to stay visible
		Vec3 cross = a.isLocalPilot() && Gun.chosen(a) ? Gun.cross(a, partial) : null;
		float[] c = cross == null ? null : Draw.project(cross), n = cross != null ? null : Draw.direction(nose), path = speed > 8 && !ground ? Draw.direction(v) : null;
		if (path != null) Draw.symbol(Mark.PATH, path[0], path[1], 58, 0, Draw.WHITE);
		// where the nose points is only worth a mark when the aircraft flies somewhere else
		if (n != null && (path == null || Math.hypot(n[0] - path[0], n[1] - path[1]) > u(24))) Draw.symbol(Mark.NOSE, n[0], n[1], 52, 0, Draw.DIM);
		if (a.isLocalPilot() && (!Stunts.active() || Stunts.steering())) {
			float[] aim = Draw.direction(PilotController.aim());
			if (aim != null && (c == null || Math.hypot(aim[0] - c[0], aim[1] - c[1]) > u(30))) Draw.symbol(Mark.AIM, aim[0], aim[1], 58, 0, 1.4F, Draw.alpha(Draw.WHITE, 0.8F));
		}
	}

	/** Lines of equal height in the upright plane of the nose. @param round all the way round, for aerobatics */
	private static void rungs(Vec3 nose, Vec3 roof, boolean round) {
		// close to the vertical the roof tells better than the nose where "ahead" is
		Vec3 ahead = (Math.abs(nose.y) < 0.8 ? new Vec3(nose.x, 0, nose.z) : new Vec3(roof.x, 0, roof.z).scale(nose.y > 0 ? -1 : 1)).normalize(), right = new Vec3(-ahead.z, 0, ahead.x);
		for (int p = round ? -170 : -60; p <= (round ? 180 : 60); p += 10) {
			double r = Math.toRadians(p);
			Vec3 middle = ahead.scale(Math.cos(r)).add(0, Math.sin(r), 0);
			float[] at = Draw.direction(middle);
			if (at == null) continue;
			// only those near the middle of the picture, the others fade away
			float near = 1 - (float) Math.hypot(at[0] - Draw.w / 2F, at[1] - Draw.h / 2F) / u(400);
			if (near <= 0) continue;
			int angle = Math.abs(p) > 90 ? 180 - Math.abs(p) : Math.abs(p), colour = Draw.alpha(Draw.WHITE, Math.min(1, near * 2.5F) * (angle == 0 ? 0.75F : 0.5F));
			if (angle == 90) {
				Draw.symbol(Mark.DOT, at[0], at[1], 20, 0, colour);
				continue;
			}
			double in = Math.toRadians(angle == 0 ? 4 : 5.5), out = Math.toRadians(angle == 0 ? 15 : 9);
			for (int side = -1; side <= 1; side += 2) {
				float[] m = Draw.direction(middle.add(right.scale(side * Math.tan(in)))), n = Draw.direction(middle.add(right.scale(side * Math.tan(out))));
				if (m == null || n == null) continue;
				Draw.line(m[0], m[1], n[0], n[1], 1.2F, colour);
				if (angle != 0 && side > 0) Draw.text(String.valueOf(angle), n[0] + (n[0] < m[0] ? -u(7) : u(7)), n[1] + u(5), 14, n[0] < m[0] ? 2 : 0, colour);
			}
		}
	}

	// ---- aerobatics --------------------------------------------------------------------------------------------------------

	/** An artificial horizon, the name of what was flown, and a word for a pilot who hangs on one wing. */
	private static void stunts(B2Entity a, float partial) {
		Component feat = Stunts.feat();
		if (feat != null) Draw.text(feat, Draw.w / 2F, Math.max(u(168), StoryBoard.bottom + u(44)), 34, 1, Draw.alpha(Draw.AMBER, Math.max(0.05F, Stunts.featFresh(partial))));
		if (!Stunts.active()) return;
		horizon(a, Draw.w / 2F, Draw.h - u(112), u(62), partial);
		if (Stunts.waiting()) Draw.text(Component.translatable("b2.hud.back"), Draw.w / 2F, Draw.h - u(200), 19, 1, Draw.WHITE);
	}

	/** Sky and ground as the pilot would see them, for the moments when there is only blue in the window. */
	private static void horizon(B2Entity a, float cx, float cy, float r, float partial) {
		Vec3 middle = a.toWorld(0, 0, 0, partial), nose = a.toWorld(0, 0, -1, partial).subtract(middle), roof = a.toWorld(0, 1, 0, partial).subtract(middle), wing = a.toWorld(1, 0, 0, partial).subtract(middle);
		float bank = (float) Mth.atan2(-wing.y, roof.y), down = (float) (Math.asin(Mth.clamp(nose.y, -1, 1)) / (Math.PI / 2)) * r, half = Mth.sqrt(Math.max(0, r * r - down * down)), sin = Mth.sin(-bank), cos = Mth.cos(-bank);
		Draw.haze(cx, cy, r, 0x38000000);
		Draw.segment(cx, cy, r - 1, down, -bank * Mth.RAD_TO_DEG, 0x70C89A64);
		Draw.line(cx - half * cos - down * sin, cy - half * sin + down * cos, cx + half * cos - down * sin, cy + half * sin + down * cos, 1.6F, Draw.WHITE);
		// a mark at the top of the sky
		Draw.line(cx + r * sin, cy - r * cos, cx + (r - u(9)) * sin, cy - (r - u(9)) * cos, 1.6F, Draw.WHITE);
		Draw.ring(cx, cy, r, 1.3F, Draw.DIM);
		for (int side = -1; side <= 1; side += 2) Draw.line(cx + side * u(10), cy, cx + side * u(30), cy, 1.8F, Draw.AMBER);
		Draw.symbol(Mark.DOT, cx, cy, 10, 0, Draw.AMBER);
	}

	// ---- marks in the world ------------------------------------------------------------------------------------------------

	/** Target, impact point of the bombs, other aircraft. */
	private static void marks(B2Entity a, float partial) {
		boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson() && !Sight.active();
		if (Sight.impact != null && a.bay > 0.5F && (!first || !a.hasBay())) {
			float[] p = Draw.project(Sight.impact);
			if (p != null) {
				Draw.symbol(Mark.PIP, p[0], p[1], 72, 0, Draw.AMBER);
				Draw.text(Component.translatable("b2.hud.seconds", String.format("%.1f", Sight.fallTime)), p[0] + u(36), p[1] + u(6), 17, 0, Draw.AMBER);
			}
		}
		for (RadarPayload.Contact c : Sight.contacts) {
			if (c.kind() == RadarPayload.NEUTRAL || c.id() == Sight.lockedId() || !Sight.active() && !c.flies()) continue;
			Vec3 at = Sight.middle(c, partial);
			float[] p = Draw.project(at);
			// the story has marks of its own
			if (p == null || Stage.marked(c.id())) continue;
			boolean enemy = c.kind() == RadarPayload.FIGHTER || c.kind() == RadarPayload.HOSTILE;
			if (Sight.active() && !c.flies()) {
				// everything the radar sees, so that there is something to put the cross on
				Draw.symbol(c.kind() == RadarPayload.PLAYER ? Mark.SQUARE : Mark.TRIANGLE, p[0], p[1], 26, 0, c.kind() == RadarPayload.PLAYER ? Draw.BLUE : Draw.RED);
				continue;
			}
			// other aircraft are small in the sky, and the farther away, the smaller is their frame
			double distance = at.distanceTo(a.position());
			float far = Mth.clamp((float) Math.sqrt(300 / Math.max(1, distance)), 0.5F, 1), size = frame(a, c.id(), at, 40 * far);
			int colour = Draw.alpha(enemy ? Draw.RED : Draw.WHITE, (enemy ? 0.95F : 0.7F) * Math.max(0.7F, far));
			Who who = a.level().getEntity(c.id()) instanceof Puppet friend ? friend.sign() : null;
			if (who != null) Draw.label(who.name(true), p[0], p[1] - size / 2 - u(9), 14, 1, Draw.alpha(who.colour, 0.9F));
			Draw.corners(p[0], p[1], size, 0.2F, 1, who != null ? Draw.alpha(who.colour, 0.75F) : colour);
			Draw.text(Draw.distance(distance), p[0], p[1] + size / 2 + u(19), 15, 1, colour);
		}
		MissionBoard.marks(a, partial);
		threats(a, partial);
		Vec3 target = Sight.target(partial);
		if (target == null) return;
		boolean plane = Sight.lockedAircraft(), ready = plane ? Sight.rocketSure : Sight.inRange;
		int distance = (int) target.distanceTo(a.position()), colour = ready ? Draw.RED : Draw.AMBER;
		float[] p = Draw.project(target);
		if (!Draw.visible(p, 40)) {
			arrow(target, p == null, 1, 46, distance, colour);
			return;
		}
		boolean blink = ready && System.currentTimeMillis() % 300 < 150;
		float size = plane && !Sight.active() ? frame(a, Sight.lockedId(), target, 52) : u(60);
		Draw.corners(p[0], p[1], blink ? size + u(8) : size, 0.28F, 1.9F, colour);
		if (ready && size < u(90)) Draw.symbol(Mark.DIAMOND, p[0], p[1], 44, 0, colour);
		Draw.text(Draw.distance(distance), p[0], p[1] + size / 2 + u(24), 18, 1, colour);
		if (!a.isLocalPilot() || !(plane ? Sight.rocketReady : Sight.rocketReaches && !ready)) return;
		if (ready) Draw.text(Component.translatable("b2.hud.fire", Keys.ROCKET.getTranslatedKeyMessage()), p[0], p[1] + size / 2 + u(48), 20, 1, blink ? Draw.WHITE : Draw.RED);
		// from here it takes a while, and the other one may still get away
		else Draw.text(Component.translatable("b2.hud.fire_far", Keys.ROCKET.getTranslatedKeyMessage(), Math.round(Sight.rocketTime)), p[0], p[1] + size / 2 + u(46), 17, 1, Draw.AMBER);
	}

	/** Size of a frame that goes around an aircraft and does not cover it, pixels. @param least as in a window with 1080 lines */
	private static float frame(B2Entity a, int id, Vec3 at, float least) {
		if (!(a.level().getEntity(id) instanceof B2Entity other)) return u(least);
		double distance = Math.max(20, at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().position())), k = Draw.h / 2.0 / Math.tan(Math.toRadians(Draw.fov) / 2);
		return Mth.clamp((float) (56 * other.size() / distance * k * 1.2), u(least), u(260));
	}

	/** The sight of the cannon: where the rounds go, where to aim for a moving target, and a mark for every hit. */
	private static void gun(B2Entity a, float partial) {
		if (!Gun.chosen(a) || a.has(B2Entity.GROUND)) return;
		Vec3 cross = Gun.cross(a, partial), lead = Gun.lead(a, partial);
		float[] c = cross == null ? null : Draw.project(cross), l = lead == null ? null : Draw.project(lead);
		boolean blink = System.currentTimeMillis() % 200 < 100;
		int colour = a.rounds() == 0 ? Draw.DIM : Gun.onTarget ? Draw.RED : Draw.WHITE;
		if (l != null) Draw.symbol(Mark.LEAD, l[0], l[1], Gun.onTarget && blink ? 104 : 92, 0, Gun.onTarget ? Draw.RED : Draw.AMBER);
		if (c == null) return;
		Draw.symbol(Mark.GUN, c[0], c[1], 74, 0, colour);
		if (a.rounds() < 50) Draw.text(String.valueOf(a.rounds()), c[0] + u(38), c[1] + u(28), 17, 0, a.rounds() == 0 ? Draw.RED : Draw.AMBER);
		float hit = Gun.struckFresh(partial);
		if (hit > 0) Draw.swelling(Mark.HIT, c[0], c[1], Gun.lastHit() ? 130 : 104, 1 - 0.12F * hit, 1.8F, Draw.alpha(Gun.lastHit() ? Draw.RED : Draw.WHITE, hit));
	}

	/** An arrow near the edge of the screen that shows where to look. @param reach 1 as far out as usual */
	static void arrow(Vec3 target, boolean behind, float reach, float size, int distance, int colour) {
		int w = Draw.w, h = Draw.h;
		Vec3 to = target.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().position()).normalize();
		float[] q = Draw.direction(to.scale(behind ? -1 : 1));
		float dx = q == null ? 0 : (q[0] - w / 2F) * (behind ? -1 : 1), dy = q == null ? 1 : (q[1] - h / 2F) * (behind ? -1 : 1), k = Math.min(w * 0.36F * reach / Math.max(1, Math.abs(dx)), h * 0.33F * reach / Math.max(1, Math.abs(dy)));
		float x = w / 2F + dx * k, y = h / 2F + dy * k;
		Draw.symbol(Mark.ARROW, x, y, size, (float) (Mth.atan2(dy, dx) * Mth.RAD_TO_DEG) + 90, 1.8F, colour);
		Draw.text(Draw.distance(distance), x, y + u(34), 17, 1, colour);
	}

	/** Rockets that are after us: where they are, how far away, and a red glow at the edges of the screen. */
	private static void threats(B2Entity a, float partial) {
		if (Threats.rockets.isEmpty()) return;
		boolean blink = System.currentTimeMillis() % 260 < 130;
		int glow = blink ? 0x58FF2A1A : 0x28FF2A1A, clear = 0x00FF2A1A;
		float high = Draw.h / 8F;
		Draw.shaded(0, 0, Draw.w, high, glow, glow, clear, clear);
		Draw.shaded(0, Draw.h - high, Draw.w, high, clear, clear, glow, glow);
		for (RocketEntity r : Threats.rockets) {
			if (r.isRemoved()) continue;
			Vec3 at = r.getPosition(partial);
			int distance = (int) at.distanceTo(a.getPosition(partial));
			float[] p = Draw.project(at);
			if (Draw.visible(p, 40)) {
				Draw.symbol(Mark.DIAMOND, p[0], p[1], blink ? 58 : 48, 0, 1.9F, Draw.RED);
				Draw.text(Draw.distance(distance), p[0], p[1] + u(42), 18, 1, Draw.RED);
			} else {
				arrow(at, p == null, 0.62F, blink ? 66 : 56, distance, Draw.RED);
			}
		}
	}

	private static void sight(B2Entity a) {
		float w = Draw.w, h = Draw.h, x = w * 0.2F, y = h * 0.24F;
		Draw.symbol(Mark.CROSS, w / 2, h / 2, 128, 0, 1.4F, Draw.alpha(Draw.WHITE, 0.9F));
		for (int i = -1; i <= 1; i += 2) {
			for (int j = -1; j <= 1; j += 2) {
				Draw.line(w / 2 + i * x, h / 2 + j * y, w / 2 + i * x, h / 2 + j * (y - u(56)), Draw.DIM);
				Draw.line(w / 2 + i * x, h / 2 + j * y, w / 2 + i * (x - u(56)), h / 2 + j * y, Draw.DIM);
			}
		}
		Draw.text(Component.translatable("b2.hud.sight", Math.round(70 / Sight.zoom() * 10) / 10F).getString(), w / 2, h / 2 - y + u(6), 18, 1, u(1), Draw.WHITE);
		Component state = !Sight.locked() ? Component.translatable("b2.hud.lock_hint", Keys.LOCK.getTranslatedKeyMessage()) : a.bay < 0.9F ? Component.translatable("b2.hud.bay_hint", Keys.BAY.getTranslatedKeyMessage())
				: Component.translatable(Sight.inRange ? "b2.hud.drop" : "b2.hud.hold");
		boolean now = Sight.inRange && a.bay > 0.9F;
		Draw.text(state, w / 2, h / 2 + y + u(8), now ? 28 : 22, 1, now ? System.currentTimeMillis() % 300 < 150 ? Draw.RED : Draw.WHITE : Draw.AMBER);
	}

	/** The picture comes from the camera at the tail. */
	private static void rear() {
		float x = Draw.w / 2F, y = u(140), half = Draw.label(Component.translatable("b2.hud.rear"), x, y, 17, 1, Draw.WHITE) / 2;
		for (int side = -1; side <= 1; side += 2) Draw.line(x + side * (half + u(14)), y - u(5), x + side * (half + u(70)), y - u(5), 1, Draw.DIM);
	}

	// ---- numbers -----------------------------------------------------------------------------------------------------------

	/** Speed and thrust on the left of the middle, height on the right. */
	private static void numbers(B2Entity a, Vec3 v, double speed) {
		float cy = Draw.h / 2F, off = Math.min(u(400), Draw.w * 0.24F), x = Draw.w / 2F - off;
		boolean slow = !a.has(B2Entity.GROUND) && speed < a.flight.frame.stall * 1.14, nimble = a.flight.frame.nimble();
		Draw.text(String.valueOf(Math.round(speed * 3.6)), x, cy + u(14), 46, 2, slow ? Draw.RED : Draw.WHITE);
		// everything here flies at a quarter of its real speed, so sound does too
		String unit = Component.translatable("b2.hud.kmh").getString();
		if (nimble && speed > 20) unit += "   " + Component.translatable("b2.hud.mach", String.format(Locale.ROOT, "%.2f", speed / 85)).getString();
		Draw.text(unit, x, cy + u(37), 17, 2, speed > 85 ? Draw.AMBER : Draw.DIM);
		if (a.isLocalPilot() && Cruise.beside()) Draw.text(Component.translatable("b2.hud.beside"), x, cy + u(60), 17, 2, Draw.WHITE);
		if (a.load() > 1.6F) Draw.text(String.format(Locale.ROOT, "%.1f G", a.load()), x, cy - u(34), 18, 2, a.load() > (nimble ? 6 : 2.1F) ? Draw.AMBER : Draw.DIM);
		// thrust: a thin line, the filled part is what the engines do, the tick what the pilot asks for
		float bar = u(132), bx = Math.round(x + u(18)), bottom = Math.round(cy + bar / 2), throttle = a.isLocalPilot() ? PilotController.throttle : a.power(), wide = Math.max(2, Math.round(u(3)));
		Draw.rect(bx, bottom - bar, 1, bar, Draw.FAINT);
		Draw.rect(bx, bottom - Math.round(bar * a.power()), wide, Math.round(bar * a.power()), a.power() > 0.97F ? Draw.AMBER : Draw.WHITE);
		float tick = bottom - bar * throttle;
		Draw.line(bx - u(3), tick, bx + u(9), tick, Draw.WHITE);

		x = Draw.w / 2F + off;
		int above = (int) Math.max(0, PilotController.height(a));
		boolean low = above < 25 && !a.has(B2Entity.GROUND);
		Draw.text(String.valueOf(Math.round(a.getY())), x, cy + u(14), 46, 0, Draw.WHITE);
		Draw.text(Component.translatable("b2.hud.above", above), x, cy + u(37), 17, 0, low ? Draw.AMBER : Draw.DIM);
		if (Math.abs(v.y) > 0.6) Draw.text((v.y > 0 ? "+" : "−") + Math.abs(Math.round(v.y)), x, cy - u(34), 18, 0, v.y < -9 ? Draw.AMBER : Draw.DIM);
	}

	/** Ticks along the top that fade away to both sides. */
	private static void heading(B2Entity a) {
		float heading = Mth.positiveModulo(a.getYRot() + 180, 360), half = u(300), middle = Draw.w / 2F, y = u(46);
		for (int d = 0; d < 360; d += 5) {
			float o = Mth.wrapDegrees(d - heading) * u(7);
			if (Math.abs(o) > half) continue;
			float k = 1 - Mth.square(Mth.square(o / half));
			boolean main = d % 30 == 0;
			Draw.line(middle + o, y, middle + o, y + u(main ? 11 : d % 10 == 0 ? 7 : 4), 1, Draw.alpha(Draw.WHITE, k * (main ? 0.9F : 0.55F)));
			if (main) Draw.text(d % 90 == 0 ? Component.translatable("b2.hud.side" + d / 90).getString() : String.valueOf(d / 10), middle + o, y - u(8), 17, 1, Draw.alpha(d % 90 == 0 ? Draw.WHITE : Draw.DIM, k));
		}
		Draw.symbol(Mark.CARET, middle, y + u(24), 32, 0, 1.4F, Draw.WHITE);
		Draw.text(String.format("%03d", Math.round(heading) % 360), middle, y + u(54), 24, 1, Draw.WHITE);
	}

	// ---- aircraft ----------------------------------------------------------------------------------------------------------

	/** The outline with the health of every part, and what there is to shoot with. */
	private static void status(B2Entity a, boolean ground) {
		float right = Draw.w - u(EDGE), left = right - u(176), y = Draw.h - u(EDGE + 2), row = u(29);
		boolean cannon = a.maxRounds() > 0, bombs = cannon ? a.has(B2Entity.BAY) : a.bay > 0;
		y = stock(left, right, y, "b2.hud.decoys", a.decoys(), 2, false);
		y = stock(left, right, y, "b2.hud.rockets", a.rockets(), 1, false);
		y = stock(left, right, y, "b2.hud.bombs", a.bombs(), 1, bombs);
		if (cannon) y = stock(left, right, y, "b2.hud.rounds", a.rounds(), 40, !bombs);

		float size = 44, cx = left + u(size), cy = y - u(size) + u(8);
		Outline outline = Outline.of(a);
		boolean blink = System.currentTimeMillis() % 260 < 130;
		Draw.outline(outline, Outline.HULL, 0, cx, cy, size, health(a.hull() / 100));
		for (int side = -1; side <= 1; side += 2) {
			boolean fire = blink && a.has(side < 0 ? B2Entity.FIRE_LEFT : B2Entity.FIRE_RIGHT);
			Draw.outline(outline, Outline.WING, side, cx, cy, size, health(a.wing(side < 0)));
			Draw.outline(outline, Outline.ENGINE, side, cx, cy, size, fire ? 0xFFFFB03A : health(a.engine(side < 0)));
		}
		Draw.text(Math.round(a.hull()) + "%", right, cy + u(9), 28, 2, health(a.hull() / 100));

		// wheels and doors are only worth a line when they are not where they usually are
		y = cy - u(size + 14);
		boolean broken = a.has(B2Entity.GEAR_BROKEN), moves = a.gear > 0 && a.gear < 1, turns = a.hasBay() && a.bay > 0 && a.bay < 1;
		if (broken || moves || a.gear == 0 && !ground) {
			line(right, y, "b2.hud.gear", broken ? "b2.hud.broken" : moves ? "b2.hud.moving" : "b2.hud.down", broken ? Draw.RED : moves ? Draw.AMBER : Draw.WHITE);
			y -= row * 0.9F;
		}
		if (a.hasBay() && a.bay > 0) line(right, y, "b2.hud.bay", turns ? "b2.hud.moving" : "b2.hud.open", turns ? Draw.AMBER : Draw.WHITE);
	}

	/** One line of the stores. @param few from here on down it is worth a warning, @param chosen this is what the left mouse button uses, @return where the line above it stands */
	private static float stock(float left, float right, float y, String name, int count, int few, boolean chosen) {
		if (chosen) Draw.rect(left - u(12), y - u(14), Math.max(2, Math.round(u(2))), u(15), Draw.WHITE);
		Draw.label(Component.translatable(name), left, y, 15, 0, chosen ? Draw.WHITE : Draw.DIM);
		Draw.text(String.valueOf(count), right, y, 23, 2, count == 0 ? Draw.RED : count <= few ? Draw.AMBER : Draw.WHITE);
		return y - u(29);
	}

	private static void line(float right, float y, String name, String value, int colour) {
		Draw.text((Component.translatable(name).getString() + " " + Component.translatable(value).getString()).toUpperCase(Locale.ROOT), right, y, 15, 2, 0.9F, colour);
	}

	private static int health(float k) {
		return k > 0.85F ? Draw.WHITE : k > 0.6F ? 0xFFF2E27A : k > 0.3F ? 0xFFFFB04A : k > 0 ? Draw.RED : 0xFF8A2A22;
	}

	// ---- landing aid ---------------------------------------------------------------------------------------------------------

	/** Nobody thinks of landing on the way to the enemy or in the middle of a fight. */
	private static boolean busy() {
		Mission.Stage stage = Briefing.stage();
		return Sight.lockedAircraft() || !Threats.rockets.isEmpty() || stage == Mission.Stage.APPROACH || stage == Mission.Stage.STRIKE || stage == Mission.Stage.ESCAPE;
	}

	/** Guidance to the best runway end ahead: two bars that have to meet in the middle, distance, and four lights for the slope. */
	private static void landing(B2Entity a, Vec3 v, boolean ground) {
		if (ground || Sight.active() || !a.has(B2Entity.GEAR) && busy()) return;
		Vec3 p = a.position();
		Runway best = null;
		boolean bestFar = false;
		double score = Double.MAX_VALUE;
		for (Runway r : a.level().getAttachedOrElse(B2Registry.RUNWAYS, List.of())) {
			for (int k = 0; k < 2; k++) {
				boolean far = k == 1;
				double dx = r.thresholdX(far) - p.x, dz = r.thresholdZ(far) - p.z, along = dx * r.stepX(far) + dz * r.stepZ(far), distance = Math.sqrt(dx * dx + dz * dz);
				double heading = (v.x * r.stepX(far) + v.z * r.stepZ(far)) / Math.max(1, v.horizontalDistance());
				if (along < -40 || distance > 1400 || heading < 0.35) continue;
				double s = distance * (2 - heading);
				if (s < score) {
					score = s;
					best = r;
					bestFar = far;
				}
			}
		}
		if (best != null) {
			double tx = best.thresholdX(bestFar) + best.stepX(bestFar) * 40, tz = best.thresholdZ(bestFar) + best.stepZ(bestFar) * 40, dx = tx - p.x, dz = tz - p.z;
			double along = Math.max(1, dx * best.stepX(bestFar) + dz * best.stepZ(bestFar)), across = dx * -best.stepZ(bestFar) + dz * best.stepX(bestFar);
			double slope = Math.toDegrees(Math.atan2(p.y - best.start().getY(), along)), side = Math.toDegrees(Math.atan2(across, along));
			float cx = Draw.w / 2F, cy = Draw.h - u(112), size = u(50);
			boolean onLine = Math.abs(side) < 1.6, onSlope = Math.abs(slope - 5.2) < 1.3;
			float lx = cx + Mth.clamp((float) side * size / 6, -size, size), ly = cy + Mth.clamp((float) (slope - 5.2) * size / 4.3F, -size, size);
			Draw.corners(cx, cy, size * 2, 0.12F, 1, Draw.DIM);
			Draw.symbol(Mark.DOT, cx, cy, 10, 0, Draw.DIM);
			Draw.line(lx, cy - size, lx, cy + size, 1.6F, onLine ? Draw.GREEN : Draw.AMBER);
			Draw.line(cx - size, ly, cx + size, ly, 1.6F, onSlope ? Draw.GREEN : Draw.AMBER);
			Draw.text(Component.translatable("b2.hud.runway", String.format("%02d", Runway.number(best.stepX(bestFar), best.stepZ(bestFar))), Draw.distance(Math.sqrt(dx * dx + dz * dz))), cx, cy - size - u(14), 17, 1, Draw.WHITE);
			// white: too high, red: too low, two and two: just right
			int red = slope > 7.6 ? 0 : slope > 6.2 ? 1 : slope > 4.4 ? 2 : slope > 3.2 ? 3 : 4;
			for (int i = 0; i < 4; i++) Draw.symbol(Mark.DOT, cx + (i - 1.5F) * u(20), cy + size + u(18), 24, 0, i >= 4 - red ? 0xFFFF4636 : 0xFFFFFFFF);
			float[] mark = Draw.project(new Vec3(tx, best.start().getY(), tz));
			if (mark != null) Draw.symbol(Mark.DIAMOND, mark[0], mark[1], 36, 0, 1.4F, Draw.WHITE);
		} else if (PilotController.landing >= 0) {
			boolean flat = PilotController.landing == 1;
			Draw.text(flat ? Component.translatable("b2.hud.flat") : Component.translatable("b2.hud.rough", PilotController.unevenness), Draw.w / 2F, Draw.h * 0.72F, 21, 1, flat ? Draw.GREEN : Draw.RED);
		}
	}

	// ---- messages --------------------------------------------------------------------------------------------------------------

	private static void messages(B2Entity a, boolean ground) {
		float x = Draw.w / 2F, h = Draw.h, top = Math.max(MissionBoard.below(h * 0.30F), StoryBoard.bottom + u(66));
		Component caption = Voice.caption();
		if (caption != null) {
			int urgency = Voice.captionUrgency();
			boolean blink = urgency >= 2 && System.currentTimeMillis() % 360 < 150;
			Draw.text(caption, x, top, urgency >= 2 ? 40 : 27, 1, blink ? Draw.WHITE : urgency >= 2 ? Draw.RED : urgency == 1 ? Draw.AMBER : Draw.WHITE);
		}
		if (PilotController.waiting) Draw.text(Component.translatable("b2.hud.terrain"), x, Math.max(h * 0.38F, top + u(42)), 17, 1, Draw.AMBER);
		if (!ground && PilotController.leaving > 1) {
			float k = Mth.clamp(PilotController.leaving / 13F, 0, 1), y = h * 0.62F;
			Draw.symbol(Mark.EJECT, x, y, 58, 0, 1.8F, Draw.RED);
			Draw.rect(x - u(60), y + u(36), u(120), 1, Draw.alpha(Draw.RED, 0.5F));
			Draw.rect(x - u(60), y + u(35), u(120) * k, Math.max(2, Math.round(u(3))), Draw.RED);
		}
		if (ground && a.isLocalPilot() && a.velocity().length() < 2 && PilotController.throttle < 0.05F) {
			// the story has its own way to say it, and the right moment
			if (Stage.here()) return;
			Draw.text(Component.translatable("b2.hud.start", Minecraft.getInstance().options.keyUp.getTranslatedKeyMessage()), x, MissionBoard.below(h * 0.62F), 22, 1, Draw.WHITE);
		} else if (ground && a.isLocalPilot() && a.velocity().length() > a.flight.frame.rotate * 0.88 && PilotController.throttle > 0.5F) {
			Draw.text(Component.translatable("b2.hud.rotate").getString(), x, h * 0.64F, 32, 1, 1.5F, System.currentTimeMillis() % 400 < 200 ? Draw.WHITE : Draw.GREEN);
		}
	}

	/** What the game itself writes above its hotbar, in the same thin letters. @return whether it was done here */
	public static boolean note(GuiGraphics g, float partial) {
		Minecraft game = Minecraft.getInstance();
		if (Stage.here() && Stage.scene()) return true;
		if (aircraft() == null) return false;
		GuiAccessor gui = (GuiAccessor) game.gui;
		Component text = gui.b2$note();
		float left = gui.b2$noteTime() - partial;
		// how to get off is for horses
		if (text == null || left <= 0 || text.getContents() instanceof TranslatableContents c && c.getKey().equals("mount.onboard")) return true;
		Draw.begin(g);
		Draw.text(text, Draw.w / 2F, Draw.h * 0.76F, 21, 1, Draw.alpha(Draw.WHITE, Math.min(1, left / 12)));
		Draw.end();
		return true;
	}

	/** What the others and the game have written lately, above the radar. @return whether it was done here */
	public static boolean chat(GuiGraphics g, float partial) {
		Minecraft game = Minecraft.getInstance();
		if (aircraft() == null || game.gui.getChat().isChatFocused()) return false;
		if (game.options.chatVisibility().get() == ChatVisiblity.HIDDEN) return true;
		int now = game.gui.getGuiTicks(), lines = 0;
		for (GuiMessage message : ((ChatAccessor) game.gui.getChat()).b2$messages()) {
			float left = CHAT_STAYS - (now - message.addedTime()) - partial;
			if (left <= 0 || lines >= CHAT_LINES) break;
			if (lines == 0) Draw.begin(g);
			for (String line : Draw.wrap(ChatFormatting.stripFormatting(message.content().getString()), 18, u(520)).reversed()) {
				if (lines == CHAT_LINES) break;
				Draw.text(line, u(EDGE), Draw.h - u(EDGE + 250 + 24 * lines), 18, 0, Draw.alpha(Draw.WHITE, Math.min(1, left / 20)));
				lines++;
			}
		}
		if (lines > 0) Draw.end();
		return true;
	}

	/** A breath of shade in an upper corner that ends nowhere. */
	static void shade(boolean right, float width, float height) {
		int left = right ? 0 : 0x58000000, other = 0x58000000 - left;
		float x = right ? Draw.w - width : 0;
		Draw.shaded(x, 0, width, height, left, other, left, other);
		Draw.shaded(x, height, width, u(110), left, other, 0, 0);
	}

	private static void help(B2Entity a) {
		var o = Minecraft.getInstance().options;
		boolean cannon = a.maxRounds() > 0;
		Object[][] rows = {{"steer"}, {"thrust", o.keyUp}, {"slow", o.keyDown}, {"pull", o.keyUp, "+", o.keyDown}, {"roll", o.keyLeft, "/", o.keyRight}, {a.flight.frame.vectored ? "cobra" : "brake", o.keyJump}, {"gear", Keys.GEAR}, {cannon ? "mode" : "bay", Keys.BAY}, {cannon ? "cannon" : "drop", o.keyAttack},
				{"rocket", Keys.ROCKET}, {"lock", Keys.LOCK}, {"decoys", Keys.DECOYS}, {"sight", Keys.SIGHT}, {"look", Keys.LOOK}, {"behind", Keys.BACK}, {"wheel"}, {"camera", o.keyTogglePerspective}, {"eject", o.keyShift}, {"menu", Keys.MENU}, {"help", Keys.HELP}};
		float x = u(EDGE + 96), y = u(46), row = u(25);
		shade(false, u(560), y + row * (rows.length - 1));
		for (Object[] r : rows) {
			StringBuilder keys = new StringBuilder();
			for (int i = 1; i < r.length; i++) keys.append(r[i] instanceof KeyMapping k ? k.getTranslatedKeyMessage().getString() : " " + r[i] + " ");
			if (r.length == 1) keys.append(Component.translatable("b2.help.key." + r[0]).getString());
			Draw.text(keys.toString(), x, y, 17, 2, Draw.WHITE);
			Draw.text(Component.translatable("b2.help." + r[0], o.keyUp.getTranslatedKeyMessage(), o.keyDown.getTranslatedKeyMessage()), x + u(18), y, 17, 0, Draw.DIM);
			y += row;
		}
	}
}
