package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Cruise;
import io.github.boyutov.b2.client.Gun;
import io.github.boyutov.b2.client.Keys;
import io.github.boyutov.b2.client.PilotController;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.Stunts;
import io.github.boyutov.b2.client.Threats;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.entity.SukhoiEntity;
import io.github.boyutov.b2.net.RadarPayload;
import io.github.boyutov.b2.world.Runway;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The head-up display of the pilot. */
public final class Hud {
	private static final Identifier VIGNETTE = B2Mod.id("textures/gui/sight.png");
	private static int help = 20 * 40;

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

	public static void tick() {
		B2Entity a = aircraft();
		if (a == null) {
			RadarScope.reset();
			return;
		}
		RadarScope.tick(a);
		while (Keys.HELP.consumeClick()) help = help > 0 ? 0 : 20 * 60 * 60;
		if (help > 0) help--;
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		B2Entity a = aircraft();
		Minecraft game = Minecraft.getInstance();
		if (game.options.hideGui) return;
		float partial = delta.getGameTimeDeltaPartialTick(false);
		int w = g.guiWidth(), h = g.guiHeight();
		if (a == null) {
			if (!game.getDebugOverlay().showDebugScreen()) MissionBoard.render(g, null, w, h);
			return;
		}
		boolean pilot = a.isLocalPilot(), sight = Sight.active(), ground = a.has(B2Entity.GROUND);
		Vec3 v = a.velocity();
		double speed = v.length();

		if (sight) {
			g.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, 0, 0, 0, 0, w, h, 256, 256, 256, 256, 0xFFFFFFFF);
			sight(g, a, w, h, partial);
		} else {
			ladder(g, a, speed, v, ground, partial);
		}
		marks(g, a, partial, w, h);
		if (pilot && !sight) gun(g, a, partial, w, h);
		tapes(g, a, v, speed, w, h);
		float radius = Math.min(46, h * 0.19F);
		RadarScope.draw(g, a, 9 + radius, h - 9 - radius, radius, partial);
		status(g, a, w, h, pilot);
		if (pilot && !Stunts.active()) landing(g, a, w, h, v, ground);
		if (pilot && !sight) stunts(g, a, w, h, partial);
		if (help > 0 && !sight) help(g, a);
		MissionBoard.render(g, a, w, h);
		messages(g, a, w, h, ground);
	}

	// ---- attitude --------------------------------------------------------------------------------------------------------

	private static void ladder(GuiGraphics g, B2Entity a, double speed, Vec3 v, boolean ground, float partial) {
		Vec3 middle = a.toWorld(0, 0, 0, partial), nose = a.toWorld(0, 0, -10, partial).subtract(middle).normalize();
		if (Minecraft.getInstance().options.getCameraType().isFirstPerson()) rungs(g, nose, a.toWorld(0, 10, 0, partial).subtract(middle).normalize(), a.has(B2Entity.STUNT));
		// the cross of the cannon says the same as these, and the target has to stay visible
		Vec3 cross = a.isLocalPilot() && Gun.chosen(a) ? Gun.cross(a, partial) : null;
		float[] n = cross != null ? null : Draw.direction(g, nose), c = cross == null ? null : Draw.project(g, cross);
		if (n != null) Draw.symbol(g, Draw.NOSE, n[0], n[1], 22, 0, Draw.GREEN);
		if (speed > 8 && !ground) {
			float[] path = Draw.direction(g, v);
			if (path != null) Draw.symbol(g, Draw.PATH, path[0], path[1], 20, 0, Draw.GREEN);
		}
		if (a.isLocalPilot() && (!Stunts.active() || Stunts.steering())) {
			float[] aim = Draw.direction(g, PilotController.aim());
			if (aim != null && (c == null || Math.hypot(aim[0] - c[0], aim[1] - c[1]) > 9)) Draw.symbol(g, Draw.AIM, aim[0], aim[1], 19, 0, 0xD0FFFFFF);
		}
	}

	/** Lines of equal height in the upright plane of the nose. @param round all the way round, for aerobatics */
	private static void rungs(GuiGraphics g, Vec3 nose, Vec3 roof, boolean round) {
		// close to the vertical the roof tells better than the nose where "ahead" is
		Vec3 ahead = (Math.abs(nose.y) < 0.8 ? new Vec3(nose.x, 0, nose.z) : new Vec3(roof.x, 0, roof.z).scale(nose.y > 0 ? -1 : 1)).normalize(), right = new Vec3(-ahead.z, 0, ahead.x);
		for (int p = round ? -170 : -40; p <= (round ? 180 : 40); p += 10) {
			double r = Math.toRadians(p);
			Vec3 middle = ahead.scale(Math.cos(r)).add(0, Math.sin(r), 0);
			int angle = Math.abs(p) > 90 ? 180 - Math.abs(p) : Math.abs(p);
			if (angle == 90) {
				float[] m = Draw.direction(g, middle);
				if (m != null) Draw.symbol(g, Draw.DOT, m[0], m[1], 12, 0, 0xC07CFFB2);
				continue;
			}
			double in = Math.toRadians(angle == 0 ? 3 : 5), out = Math.toRadians(angle == 0 ? 17 : 10);
			int colour = angle == 0 ? 0xC07CFFB2 : 0x707CFFB2;
			for (int s = -1; s <= 1; s += 2) {
				float[] m = Draw.direction(g, middle.add(right.scale(s * Math.tan(in)))), n = Draw.direction(g, middle.add(right.scale(s * Math.tan(out))));
				if (m == null || n == null) continue;
				Draw.line(g, m[0], m[1], n[0], n[1], colour);
				if (angle != 0) Draw.text(g, String.valueOf(angle), n[0], n[1] - 3, 0.6F, n[0] < m[0] ? 2 : 0, colour);
			}
		}
	}

	// ---- aerobatics --------------------------------------------------------------------------------------------------------

	/** An artificial horizon, the name of what was flown, and a word for a pilot who hangs on one wing. */
	private static void stunts(GuiGraphics g, B2Entity a, int w, int h, float partial) {
		Component feat = Stunts.feat();
		if (feat != null) Draw.text(g, feat, w / 2F, 37, 1.35F, 1, Draw.alpha(Draw.AMBER, Math.max(0.05F, Stunts.featFresh(partial))));
		if (!Stunts.active()) return;
		horizon(g, a, w / 2F, h - 30, 21, partial);
		if (Stunts.waiting()) Draw.text(g, Component.translatable("b2.hud.back"), w / 2F, h - 63, 0.75F, 1, Draw.WHITE);
	}

	/** Sky and ground as the pilot would see them, for the moments when there is only blue in the window. */
	private static void horizon(GuiGraphics g, B2Entity a, float cx, float cy, float r, float partial) {
		Vec3 middle = a.toWorld(0, 0, 0, partial), nose = a.toWorld(0, 0, -1, partial).subtract(middle), roof = a.toWorld(0, 1, 0, partial).subtract(middle), wing = a.toWorld(1, 0, 0, partial).subtract(middle);
		float bank = (float) Mth.atan2(-wing.y, roof.y), down = (float) (Math.asin(Mth.clamp(nose.y, -1, 1)) / (Math.PI / 2)) * r;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(-bank);
		g.pose().scale(0.5F, 0.5F);
		int n = Math.round(r * 2);
		for (int i = -n - 2; i < n + 2; i++) {
			int rim = Math.round(Mth.sqrt(Math.max(0, (n + 2.5F) * (n + 2.5F) - (i + 0.5F) * (i + 0.5F)))), half = Math.round(Mth.sqrt(Math.max(0, (float) n * n - (i + 0.5F) * (i + 0.5F))));
			g.fill(-rim, i, rim, i + 1, 0x90000000);
			if (half > 0) g.fill(-half, i, half, i + 1, i < down * 2 ? 0xE04C93DE : 0xE0805A34);
		}
		int line = Math.round(down * 2), half = Math.round(Mth.sqrt(Math.max(0, n * n - line * line)));
		g.fill(-half, line - 1, half, line + 1, 0xFFFFFFFF);
		// a mark at the top of the sky
		g.fill(-1, -n, 1, -n + 7, 0xFFFFFFFF);
		g.pose().popMatrix();
		for (int s = -1; s <= 1; s += 2) Draw.line(g, cx + s * 4, cy, cx + s * 12, cy, Draw.AMBER);
		g.fill((int) cx - 1, (int) cy - 1, (int) cx + 1, (int) cy + 1, Draw.AMBER);
	}

	/** Target, impact point of the bombs. */
	private static void marks(GuiGraphics g, B2Entity a, float partial, int w, int h) {
		boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson() && !Sight.active();
		if (Sight.impact != null && a.bay > 0.5F && (!first || !a.hasBay())) {
			float[] p = Draw.project(g, Sight.impact);
			if (p != null) {
				Draw.symbol(g, Draw.PIP, p[0], p[1], 24, 0, Draw.AMBER);
				Draw.text(g, Component.translatable("b2.hud.seconds", String.format("%.1f", Sight.fallTime)), p[0] + 14, p[1] - 3, 0.7F, 0, Draw.AMBER);
			}
		}
		if (Sight.active()) {
			// everything the radar sees, so that there is something to put the cross on
			for (RadarPayload.Contact c : Sight.contacts) {
				if (c.kind() == RadarPayload.NEUTRAL || c.id() == Sight.lockedId()) continue;
				float[] p = Draw.project(g, Sight.middle(c, partial));
				if (p == null) continue;
				boolean aircraft = c.flies();
				Draw.symbol(g, c.kind() == RadarPayload.AIRCRAFT ? Draw.PLANE : aircraft ? Draw.JET : c.kind() == RadarPayload.PLAYER ? Draw.SQUARE : Draw.TRIANGLE, p[0], p[1], aircraft ? 11 : 7, 0, aircraft && c.kind() != RadarPayload.FIGHTER ? Draw.AMBER : c.kind() == RadarPayload.PLAYER ? 0xFF6FD6FF : Draw.RED);
			}
		}
		if (!Sight.active()) {
			// other aircraft are small in the sky: mark them in the normal view too
			for (RadarPayload.Contact c : Sight.contacts) {
				if (!c.flies() || c.id() == Sight.lockedId()) continue;
				Vec3 at = Sight.middle(c, partial);
				float[] p = Draw.project(g, at);
				if (p == null) continue;
				double distance = at.distanceTo(a.position());
				float far = Mth.clamp((float) Math.sqrt(300 / Math.max(1, distance)), 0.5F, 1), size = frame(a, c.id(), at, 17 * far);
				int colour = c.kind() == RadarPayload.FIGHTER ? Draw.alpha(Draw.RED, 0.9F * Math.max(0.7F, far)) : Draw.alpha(Draw.WHITE, 0.75F * Math.max(0.7F, far));
				Draw.symbol(g, Draw.BOX, p[0], p[1], size, 0, colour);
				Draw.text(g, Draw.distance(distance), p[0], p[1] + size * 0.5F + 2, 0.6F, 1, colour);
			}
		}
		MissionBoard.marks(g, a, partial, w, h);
		threats(g, a, partial, w, h);
		Vec3 target = Sight.target(partial);
		if (target == null) return;
		boolean plane = Sight.lockedAircraft(), ready = plane ? Sight.rocketReady : Sight.inRange;
		int distance = (int) target.distanceTo(a.position()), colour = ready ? Draw.RED : Draw.AMBER;
		float[] p = Draw.project(g, target);
		boolean onScreen = p != null && p[0] > 12 && p[0] < w - 12 && p[1] > 12 && p[1] < h - 12;
		if (onScreen) {
			boolean blink = ready && System.currentTimeMillis() % 300 < 150;
			float size = plane && !Sight.active() ? frame(a, Sight.lockedId(), target, 25) : 25;
			Draw.symbol(g, Draw.BOX, p[0], p[1], blink ? size + 4 : size, 0, colour);
			if (ready && size < 34) Draw.symbol(g, Draw.DIAMOND, p[0], p[1], 19, 0, colour);
			Draw.text(g, Draw.distance(distance), p[0], p[1] + size / 2 + 2, 0.75F, 1, colour);
			if (plane && a.isLocalPilot() && ready) Draw.text(g, Component.translatable("b2.hud.fire", Keys.ROCKET.getTranslatedKeyMessage()), p[0], p[1] + size / 2 + 10, 0.85F, 1, blink ? Draw.WHITE : Draw.RED);
		} else {
			arrow(g, target, p == null, w, h, 1, 20, distance, colour);
		}
	}

	/** Size of a box that goes around an aircraft and does not cover it. */
	private static float frame(B2Entity a, int id, Vec3 at, float least) {
		if (!(a.level().getEntity(id) instanceof B2Entity other)) return least;
		double distance = Math.max(20, at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().position())), k = Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2.0 / Math.tan(Math.toRadians(Draw.fov) / 2);
		return Mth.clamp((float) (56 * other.size() / distance * k * 1.25), least, 52);
	}

	/** The sight of the cannon: where the rounds go, where to aim for a moving target, and a mark for every hit. */
	private static void gun(GuiGraphics g, B2Entity a, float partial, int w, int h) {
		if (!Gun.chosen(a) || a.has(B2Entity.GROUND)) return;
		Vec3 cross = Gun.cross(a, partial), lead = Gun.lead(a, partial);
		float[] c = cross == null ? null : Draw.project(g, cross), l = lead == null ? null : Draw.project(g, lead);
		boolean blink = System.currentTimeMillis() % 200 < 100;
		int colour = a.rounds() == 0 ? Draw.DIM : Gun.onTarget ? Draw.RED : Draw.GREEN;
		if (l != null) Draw.symbol(g, Draw.LEAD, l[0], l[1], Gun.onTarget && blink ? 34 : 30, 0, Gun.onTarget ? Draw.RED : Draw.AMBER);
		if (c == null) return;
		Draw.symbol(g, Draw.GUN, c[0], c[1], 24, 0, colour);
		if (a.rounds() < 50) Draw.text(g, String.valueOf(a.rounds()), c[0] + 12, c[1] + 6, 0.65F, 0, a.rounds() == 0 ? Draw.RED : Draw.AMBER);
		float hit = Gun.struckFresh(partial);
		if (hit > 0) Draw.symbol(g, Draw.HIT, c[0], c[1], (Gun.lastHit() ? 54 : 44) - 6 * hit, 0, Draw.alpha(Gun.lastHit() ? Draw.RED : Draw.WHITE, hit));
	}

	/** An arrow near the edge of the screen that shows where to look. */
	static void arrow(GuiGraphics g, Vec3 target, boolean behind, int w, int h, float reach, float size, int distance, int colour) {
		Vec3 to = target.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().position()).normalize();
		float[] q = Draw.direction(g, to.scale(behind ? -1 : 1));
		float dx = q == null ? 0 : (q[0] - w / 2F) * (behind ? -1 : 1), dy = q == null ? 1 : (q[1] - h / 2F) * (behind ? -1 : 1), k = Math.min(w * 0.36F * reach / Math.max(1, Math.abs(dx)), h * 0.33F * reach / Math.max(1, Math.abs(dy)));
		float x = w / 2F + dx * k, y = h / 2F + dy * k;
		Draw.symbol(g, Draw.ARROW, x, y, size, (float) (Mth.atan2(dy, dx) * Mth.RAD_TO_DEG) + 90, colour);
		Draw.text(g, Draw.distance(distance), x, y + 9, 0.7F, 1, colour);
	}

	/** Rockets that are after us: where they are, how far away, and a red glow at the edges of the screen. */
	private static void threats(GuiGraphics g, B2Entity a, float partial, int w, int h) {
		if (Threats.rockets.isEmpty()) return;
		boolean blink = System.currentTimeMillis() % 260 < 130;
		int glow = blink ? 0x70FF2A1A : 0x38FF2A1A, clear = 0x00FF2A1A;
		g.fillGradient(0, 0, w, h / 7, glow, clear);
		g.fillGradient(0, h - h / 7, w, h, clear, glow);
		for (RocketEntity r : Threats.rockets) {
			if (r.isRemoved()) continue;
			Vec3 at = r.getPosition(partial);
			int distance = (int) at.distanceTo(a.getPosition(partial));
			float[] p = Draw.project(g, at);
			if (p != null && p[0] > 12 && p[0] < w - 12 && p[1] > 12 && p[1] < h - 12) {
				Draw.symbol(g, Draw.DIAMOND, p[0], p[1], blink ? 24 : 19, 0, Draw.RED);
				Draw.text(g, Component.translatable("b2.hud.metres", distance), p[0], p[1] + 12, 0.75F, 1, Draw.RED);
			} else {
				arrow(g, at, p == null, w, h, 0.62F, blink ? 30 : 24, distance, Draw.RED);
			}
		}
	}

	private static void sight(GuiGraphics g, B2Entity a, int w, int h, float partial) {
		Draw.symbol(g, Draw.CROSS, w / 2F, h / 2F, 46, 0, 0xD0FFFFFF);
		for (int s = -1; s <= 1; s += 2) {
			Draw.line(g, w / 2F + s * w * 0.2F, h / 2F - h * 0.24F, w / 2F + s * w * 0.2F, h / 2F - h * 0.17F, 0x90FFFFFF);
			Draw.line(g, w / 2F + s * w * 0.2F, h / 2F - h * 0.24F, w / 2F + s * w * 0.165F, h / 2F - h * 0.24F, 0x90FFFFFF);
			Draw.line(g, w / 2F + s * w * 0.2F, h / 2F + h * 0.24F, w / 2F + s * w * 0.2F, h / 2F + h * 0.17F, 0x90FFFFFF);
			Draw.line(g, w / 2F + s * w * 0.2F, h / 2F + h * 0.24F, w / 2F + s * w * 0.165F, h / 2F + h * 0.24F, 0x90FFFFFF);
		}
		Draw.text(g, Component.translatable("b2.hud.sight", Math.round(70 / Sight.zoom() * 10) / 10F), w / 2F, h * 0.22F, 0.85F, 1, 0xFFFFFFFF);
		Component state = !Sight.locked() ? Component.translatable("b2.hud.lock_hint", Keys.LOCK.getTranslatedKeyMessage()) : a.bay < 0.9F ? Component.translatable("b2.hud.bay_hint", Keys.BAY.getTranslatedKeyMessage())
				: Component.translatable(Sight.inRange ? "b2.hud.drop" : "b2.hud.hold");
		Draw.text(g, state, w / 2F, h * 0.755F, 0.95F, 1, Sight.inRange && a.bay > 0.9F ? System.currentTimeMillis() % 300 < 150 ? Draw.RED : Draw.WHITE : Draw.AMBER);
	}

	// ---- numbers -----------------------------------------------------------------------------------------------------------

	private static void tapes(GuiGraphics g, B2Entity a, Vec3 v, double speed, int w, int h) {
		float cy = h / 2F, off = Math.min(112, w * 0.235F);
		boolean slow = !a.has(B2Entity.GROUND) && speed < a.flight.frame.stall * 1.14, nimble = a.flight.frame.nimble();
		// speed and thrust on the left
		float x = w / 2F - off;
		Draw.text(g, String.valueOf(Math.round(speed * 3.6)), x, cy - 6, 1.35F, 2, slow ? Draw.RED : Draw.GREEN);
		Draw.text(g, Component.translatable("b2.hud.kmh"), x, cy + 6, 0.6F, 2, Draw.DIM);
		// everything here flies at a quarter of its real speed, so sound does too
		if (nimble && speed > 20) Draw.text(g, Component.translatable("b2.hud.mach", String.format("%.2f", speed / 85)), x, cy + 13, 0.75F, 2, speed > 85 ? Draw.AMBER : Draw.GREEN);
		if (a.isLocalPilot() && Cruise.active()) Draw.text(g, Component.translatable(Cruise.beside() ? "b2.hud.beside" : "b2.hud.holding"), x, cy + (nimble ? 21 : 13), 0.75F, 2, Draw.WHITE);
		float bar = 46, throttle = a.isLocalPilot() ? PilotController.throttle : a.power();
		int bx = Math.round(x + 5), by = Math.round(cy - bar / 2);
		g.fill(bx - 1, by - 1, bx + 5, by + (int) bar + 1, 0x70000000);
		g.fill(bx, by + Math.round(bar * (1 - a.power())), bx + 4, by + (int) bar, throttle > 0.97F ? Draw.AMBER : Draw.GREEN);
		int ty = by + Math.round(bar * (1 - throttle));
		g.fill(bx - 2, ty, bx + 6, ty + 1, Draw.WHITE);
		Draw.text(g, Math.round(throttle * 100) + "%", bx + 2, by + bar + 3, 0.6F, 1, Draw.DIM);
		// height on the right
		x = w / 2F + off;
		int altitude = (int) Math.round(a.getY()), above = (int) Math.max(0, PilotController.height(a));
		Draw.text(g, String.valueOf(altitude), x, cy - 6, 1.35F, 0, Draw.GREEN);
		Draw.text(g, Component.translatable("b2.hud.height"), x, cy + 6, 0.6F, 0, Draw.DIM);
		Draw.text(g, Component.translatable("b2.hud.above", above), x, cy + 13, 0.75F, 0, above < 25 && !a.has(B2Entity.GROUND) ? Draw.AMBER : Draw.GREEN);
		if (Math.abs(v.y) > 0.6) Draw.text(g, (v.y > 0 ? "+" : "") + Math.round(v.y), x, cy - 16, 0.75F, 0, v.y < -9 ? Draw.AMBER : Draw.DIM);
		if (a.load() > 1.3F) Draw.text(g, String.format("%.1f G", a.load()), w / 2F - off, cy - 16, 0.75F, 2, a.load() > (nimble ? 6 : 2.1F) ? Draw.AMBER : Draw.DIM);
		// heading along the top
		float heading = Mth.positiveModulo(a.getYRot() + 180, 360), half = 78, y = 9;
		g.fill((int) (w / 2F - half), 5, (int) (w / 2F + half), 20, 0x50000000);
		for (int d = 0; d < 360; d += 5) {
			float o = Mth.wrapDegrees(d - heading) * 1.9F;
			if (Math.abs(o) > half - 3) continue;
			float k = 1 - Mth.square(Math.abs(o) / half);
			boolean main = d % 30 == 0;
			Draw.line(g, w / 2F + o, 5, w / 2F + o, main ? 9 : d % 10 == 0 ? 7.5F : 6.5F, Draw.alpha(Draw.GREEN, k));
			if (main) Draw.text(g, d % 90 == 0 ? Component.translatable("b2.hud.side" + d / 90) : Component.literal(String.valueOf(d / 10)), w / 2F + o, y + 1.5F, 0.75F, 1, Draw.alpha(d % 90 == 0 ? Draw.WHITE : Draw.GREEN, k));
		}
		Draw.symbol(g, Draw.BANK, w / 2F, 23, 9, 0, Draw.WHITE);
		Draw.text(g, String.format("%03d", Math.round(heading) % 360), w / 2F, 27, 0.75F, 1, Draw.WHITE);
	}

	/** Silhouette with the health of every part, bombs, gear and doors. */
	private static void status(GuiGraphics g, B2Entity a, int w, int h, boolean pilot) {
		int x0 = w - 92, y0 = h - 96;
		g.fill(x0, y0, w - 6, h - 6, 0x66000000);
		if (!a.hasBay()) {
			fighter(g, a, x0, y0);
			return;
		}
		float cx = x0 + 43, cy = y0 + 21, s = 2.15F;
		// the outline in wing, engine and hull segments
		wing(g, cx, cy, s, -1, health(a.wing(true)));
		wing(g, cx, cy, s, 1, health(a.wing(false)));
		int hull = health(a.hull() / 100);
		g.fill(Math.round(cx - 3), Math.round(cy - 13), Math.round(cx + 3), Math.round(cy + 9), hull);
		for (int side = -1; side <= 1; side += 2) {
			boolean fire = a.has(side < 0 ? B2Entity.FIRE_LEFT : B2Entity.FIRE_RIGHT);
			int c = fire && System.currentTimeMillis() % 260 < 130 ? 0xFFFFB03A : health(a.engine(side < 0));
			g.fill(Math.round(cx + side * 7 - 2), Math.round(cy - 5), Math.round(cx + side * 7 + 2), Math.round(cy + 7), c);
		}
		Draw.text(g, Math.round(a.hull()) + "%", cx, cy + 11, 0.7F, 1, hull);
		float y = y0 + 40;
		boolean gearMoves = a.gear > 0 && a.gear < 1, bayMoves = a.bay > 0 && a.bay < 1;
		line(g, x0 + 4, y, "b2.hud.gear", a.has(B2Entity.GEAR_BROKEN) ? "b2.hud.broken" : gearMoves ? "b2.hud.moving" : a.gear == 0 ? "b2.hud.down" : "b2.hud.up", a.has(B2Entity.GEAR_BROKEN) ? Draw.RED : gearMoves ? Draw.AMBER : Draw.GREEN);
		line(g, x0 + 4, y + 9, "b2.hud.bay", bayMoves ? "b2.hud.moving" : a.bay == 0 ? "b2.hud.shut" : "b2.hud.open", bayMoves || a.bay > 0 ? Draw.AMBER : Draw.GREEN);
		Draw.text(g, Component.translatable("b2.hud.bombs"), x0 + 4, y + 18, 0.68F, 0, Draw.DIM);
		Draw.text(g, String.valueOf(a.bombs()), w - 10, y + 18, 0.75F, 2, a.bombs() == 0 ? Draw.RED : Draw.GREEN);
		for (int i = 0; i < 16; i++) {
			int bx = x0 + 4 + i * 5;
			g.fill(bx, (int) y + 25, bx + 3, (int) y + 29, (a.stores() >> (i % 2 == 0 ? i / 2 : 8 + i / 2) & 1) != 0 ? Draw.GREEN : 0x407CFFB2);
		}
		stock(g, x0 + 4, y + 33, "b2.hud.rockets", a.rockets(), a.maxRockets());
		stock(g, x0 + 4, y + 42, "b2.hud.decoys", a.decoys(), B2Entity.DECOYS);
	}

	/** Rows of the outline of the fighters from the nose to the tail: half width of the hull, of the engines and of the wings or tailplanes, in pixels. */
	private static final float[][] OUTLINE = {
			{0.5F, 0, 0}, {0.8F, 0, 0}, {1, 0, 0}, {1.3F, 0, 0}, {1.5F, 0, 0}, {1.7F, 0, 0}, {1.8F, 0, 2}, {1.9F, 0, 2.6F}, {1.9F, 0, 3.2F}, {1.9F, 0, 3.9F}, {1.9F, 3.6F, 4.5F}, {1.9F, 3.8F, 5.2F}, {1.8F, 4, 5.9F}, {1.7F, 4, 7},
			{1.6F, 4, 8.2F}, {1.5F, 4, 9.4F}, {1.4F, 4, 10.6F}, {1.3F, 4, 11.8F}, {1.2F, 4, 13}, {1.1F, 3.9F, 13.6F}, {1, 3.9F, 13.6F}, {1, 3.8F, 13.4F}, {1, 3.8F, 13.2F}, {1, 3.7F, 6.4F}, {1, 3.6F, 6}, {1, 3.5F, 7}, {1, 3.4F, 8}, {0.9F, 3.3F, 8}, {0.8F, 3, 7.4F}, {0.7F, 2.6F, 0}
	};

	private static final float[][] SUKHOI = {
			{0.5F, 0, 0}, {1, 0, 0}, {1, 0, 0}, {1.2F, 0, 0}, {1.4F, 0, 0}, {1.5F, 0, 0}, {1.6F, 0, 0}, {1.7F, 0, 0}, {1.7F, 0, 2}, {1.7F, 0, 2.6F}, {1.7F, 0, 3.6F}, {1.6F, 0, 4.6F}, {1.6F, 4, 5.1F}, {1.5F, 4, 5.4F}, {1.5F, 4, 5.8F},
			{1.5F, 4, 6.8F}, {1.5F, 4, 7.8F}, {1.5F, 4, 8.8F}, {1.5F, 4, 9.8F}, {1.5F, 4, 10.8F}, {1.5F, 4, 11.8F}, {1.5F, 4, 12.8F}, {1.5F, 4, 13}, {1.4F, 4, 12.4F}, {1.4F, 4, 8.4F}, {1.4F, 4, 8}, {1.3F, 3.6F, 9}, {1.1F, 3.4F, 9.4F}, {0.8F, 0, 7}, {0.5F, 0, 0}
	};

	private static void fighter(GuiGraphics g, B2Entity a, int x0, int y0) {
		float[][] outline = a instanceof SukhoiEntity ? SUKHOI : OUTLINE;
		int cx = x0 + 27, top = y0 + 5, hull = health(a.hull() / 100);
		for (int i = 0; i < outline.length; i++) {
			float[] o = outline[i];
			for (int s = -1; s <= 1; s += 2) {
				boolean fire = a.has(s < 0 ? B2Entity.FIRE_LEFT : B2Entity.FIRE_RIGHT) && System.currentTimeMillis() % 260 < 130;
				strip(g, cx, top + i, s, o[1], o[2], health(a.wing(s < 0)));
				strip(g, cx, top + i, s, o[0], o[1], fire ? 0xFFFFB03A : health(a.engine(s < 0)));
				strip(g, cx, top + i, s, 0, o[0], hull);
			}
		}
		Draw.text(g, Math.round(a.hull()) + "%", x0 + 64, y0 + 8, 1, 1, hull);
		boolean bombs = a.has(B2Entity.BAY);
		Draw.text(g, Component.translatable("b2.hud.mode"), x0 + 64, y0 + 22, 0.6F, 1, Draw.DIM);
		Draw.text(g, Component.translatable(bombs ? "b2.hud.mode_bombs" : "b2.hud.mode_cannon"), x0 + 64, y0 + 28, 0.75F, 1, bombs ? Draw.AMBER : Draw.GREEN);
		float y = y0 + 41;
		boolean moves = a.gear > 0 && a.gear < 1;
		line(g, x0 + 4, y, "b2.hud.gear", a.has(B2Entity.GEAR_BROKEN) ? "b2.hud.broken" : moves ? "b2.hud.moving" : a.gear == 0 ? "b2.hud.down" : "b2.hud.up", a.has(B2Entity.GEAR_BROKEN) ? Draw.RED : moves ? Draw.AMBER : Draw.GREEN);
		Draw.text(g, Component.translatable("b2.hud.rounds"), x0 + 4, y + 9, 0.68F, 0, Draw.DIM);
		Draw.text(g, String.valueOf(a.rounds()), x0 + 82, y + 9, 0.75F, 2, a.rounds() == 0 ? Draw.RED : a.rounds() < 40 ? Draw.AMBER : Draw.GREEN);
		stock(g, x0 + 4, y + 19, "b2.hud.bombs", a.bombs(), a.maxBombs());
		stock(g, x0 + 4, y + 28, "b2.hud.rockets", a.rockets(), a.maxRockets());
		stock(g, x0 + 4, y + 37, "b2.hud.decoys", a.decoys(), B2Entity.DECOYS);
	}

	/** A line of pixels on one side of the middle. */
	private static void strip(GuiGraphics g, int cx, int y, int side, float from, float to, int colour) {
		if (to <= from) return;
		int a = Math.round(cx + side * from * 1.35F), b = Math.round(cx + side * to * 1.35F);
		g.fill(Math.min(a, b), y, Math.max(a, b), y + 1, colour);
	}

	private static void stock(GuiGraphics g, int x, float y, String name, int left, int full) {
		Draw.text(g, Component.translatable(name), x, y, 0.68F, 0, Draw.DIM);
		for (int i = 0; i < full; i++) g.fill(x + 79 - (full - i) * 5, (int) y, x + 82 - (full - i) * 5, (int) y + 5, i < left ? left == 1 ? Draw.AMBER : Draw.GREEN : 0x407CFFB2);
	}

	private static void wing(GuiGraphics g, float cx, float cy, float s, int side, int colour) {
		for (int i = 0; i < 12; i++) {
			float x = cx + side * (4 + i * 2.6F), top = cy - 11 + i * 1.65F, bottom = cy + 7 - Math.max(0, 4 - Math.abs(i - 5)) + i * 0.18F;
			g.fill(Math.round(x - 1.3F), Math.round(top), Math.round(x + 1.3F), Math.round(Math.max(top + 2, bottom)), colour);
		}
	}

	private static int health(float k) {
		return k > 0.85F ? 0xFF58D68A : k > 0.6F ? 0xFFB9D65A : k > 0.3F ? 0xFFF0A83A : k > 0 ? 0xFFF0503A : 0xFF6A1F1A;
	}

	private static void line(GuiGraphics g, float x, float y, String name, String value, int colour) {
		Draw.text(g, Component.translatable(name), x, y, 0.68F, 0, Draw.DIM);
		Draw.text(g, Component.translatable(value), x + 78, y, 0.68F, 2, colour);
	}

	// ---- landing aid ---------------------------------------------------------------------------------------------------------

	/** Guidance to the best runway end ahead: two bars that have to meet in the middle, distance, and four lights for the slope. */
	private static void landing(GuiGraphics g, B2Entity a, int w, int h, Vec3 v, boolean ground) {
		if (ground || Sight.active()) return;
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
			float cx = w / 2F, cy = h - 33, size = 18;
			g.fill((int) (cx - size - 3), (int) (cy - size - 3), (int) (cx + size + 3), (int) (cy + size + 3), 0x55000000);
			boolean onLine = Math.abs(side) < 1.6, onSlope = Math.abs(slope - 5.2) < 1.3;
			float lx = cx + Mth.clamp((float) side * 3, -size, size), ly = cy + Mth.clamp((float) (slope - 5.2) * 4.2F, -size, size);
			Draw.line(g, cx - size, cy, cx + size, cy, 0x407CFFB2);
			Draw.line(g, cx, cy - size, cx, cy + size, 0x407CFFB2);
			Draw.line(g, lx, cy - size, lx, cy + size, onLine ? Draw.GREEN : Draw.AMBER);
			Draw.line(g, cx - size, ly, cx + size, ly, onSlope ? Draw.GREEN : Draw.AMBER);
			Draw.text(g, Component.translatable("b2.hud.runway", String.format("%02d", Runway.number(best.stepX(bestFar), best.stepZ(bestFar))), (int) Math.sqrt(dx * dx + dz * dz)), cx, cy - size - 11, 0.75F, 1, Draw.WHITE);
			// white: too high, red: too low, two and two: just right
			int red = slope > 7.6 ? 0 : slope > 6.2 ? 1 : slope > 4.4 ? 2 : slope > 3.2 ? 3 : 4;
			for (int i = 0; i < 4; i++) g.fill((int) cx - 14 + i * 8, (int) (cy + size + 6), (int) cx - 9 + i * 8, (int) (cy + size + 10), i >= 4 - red ? 0xFFFF4636 : 0xFFFFFFFF);
			float[] mark = Draw.project(g, new Vec3(tx, best.start().getY(), tz));
			if (mark != null) Draw.symbol(g, Draw.DIAMOND, mark[0], mark[1], 15, 0, Draw.WHITE);
		} else if (PilotController.landing >= 0) {
			boolean flat = PilotController.landing == 1;
			Draw.text(g, flat ? Component.translatable("b2.hud.flat") : Component.translatable("b2.hud.rough", PilotController.unevenness), w / 2F, h * 0.70F, 0.9F, 1, flat ? Draw.GREEN : Draw.RED);
		}
	}

	// ---- messages --------------------------------------------------------------------------------------------------------------

	private static void messages(GuiGraphics g, B2Entity a, int w, int h, boolean ground) {
		Component caption = Voice.caption();
		float top = MissionBoard.below(h * 0.285F, h);
		if (caption != null) {
			int urgency = Voice.captionUrgency();
			boolean blink = urgency >= 2 && System.currentTimeMillis() % 360 < 150;
			Draw.text(g, caption, w / 2F, top, urgency >= 2 ? 1.5F : 1.05F, 1, blink ? Draw.WHITE : urgency >= 2 ? Draw.RED : urgency == 1 ? Draw.AMBER : Draw.WHITE);
		}
		if (PilotController.waiting) Draw.text(g, Component.translatable("b2.hud.terrain"), w / 2F, Math.max(h * 0.36F, top + 16), 0.75F, 1, Draw.AMBER);
		if (!ground && PilotController.leaving > 1) {
			float k = Mth.clamp(PilotController.leaving / 13F, 0, 1);
			Draw.symbol(g, Draw.EJECT, w / 2F, h * 0.60F, 20, 0, Draw.RED);
			g.fill((int) (w / 2F - 25), (int) (h * 0.60F + 13), (int) (w / 2F - 25 + 50 * k), (int) (h * 0.60F + 16), Draw.RED);
		}
		if (ground && a.isLocalPilot() && a.velocity().length() < 2 && PilotController.throttle < 0.05F) {
			Draw.text(g, Component.translatable("b2.hud.start", Minecraft.getInstance().options.keyUp.getTranslatedKeyMessage()), w / 2F, MissionBoard.below(h * 0.60F, h), 0.85F, 1, Draw.WHITE);
		} else if (ground && a.isLocalPilot() && a.velocity().length() > a.flight.frame.rotate * 0.88 && PilotController.throttle > 0.5F) {
			Draw.text(g, Component.translatable("b2.hud.rotate"), w / 2F, h * 0.62F, 1.2F, 1, System.currentTimeMillis() % 400 < 200 ? Draw.WHITE : Draw.GREEN);
		}
	}

	private static void help(GuiGraphics g, B2Entity a) {
		var o = Minecraft.getInstance().options;
		boolean cannon = a.maxRounds() > 0;
		Object[][] rows = {{"steer"}, {"thrust", o.keyUp}, {"keep", o.keyDown}, {"pull", o.keyUp, "+", o.keyDown}, {"roll", o.keyLeft, "/", o.keyRight}, {a.flight.frame.vectored ? "cobra" : "brake", o.keyJump}, {"gear", Keys.GEAR}, {cannon ? "mode" : "bay", Keys.BAY}, {cannon ? "cannon" : "drop", o.keyAttack}, {"sight", Keys.SIGHT}, {"lock", Keys.LOCK}, {"rocket", Keys.ROCKET}, {"decoys", Keys.DECOYS}, {"look", Keys.LOOK},
				{"camera", o.keyTogglePerspective}, {"eject", o.keyShift}, {"help", Keys.HELP}};
		float x = 5, y = 5, row = 6.2F;
		g.fill(2, 2, 126, (int) (y + rows.length * row), 0x78000000);
		for (Object[] r : rows) {
			StringBuilder keys = new StringBuilder();
			for (int i = 1; i < r.length; i++) keys.append(r[i] instanceof KeyMapping k ? k.getTranslatedKeyMessage().getString() : " " + r[i] + " ");
			if (r.length == 1) keys.append(Component.translatable("b2.help.mouse").getString());
			Draw.text(g, keys.toString(), x, y, 0.55F, 0, Draw.AMBER);
			Draw.text(g, Component.translatable("b2.help." + r[0], o.keyUp.getTranslatedKeyMessage(), o.keyDown.getTranslatedKeyMessage()), x + 40, y, 0.55F, 0, Draw.WHITE);
			y += row;
		}
	}
}
