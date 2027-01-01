package io.github.boyutov.b2.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.Fleet;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.FleetPayload;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.net.RadarPayload;
import io.github.boyutov.b2.world.Mission;
import io.github.boyutov.b2.world.Runway;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Round radar picture, own heading up: relief of the ground, a turning beam and everything that moves. */
final class RadarScope {
	private static final int N = 128, ROWS = 16;
	/** Blocks from the middle to the second ring, true to scale: more for the fast ones. Between that ring and the rim distances shrink, up to the farthest aircraft that the server names. */
	private static double range = 250;
	/** The second ring lies at this share of the way to the rim, and nothing is drawn farther out than at the other one. */
	private static final float INNER = 0.68F, OUTER = 0.955F;

	private static Sheet map;
	private static final int[] HEIGHTS = new int[N * N];
	private static int row;
	private static double scanX, scanZ, shownX, shownZ;
	private static boolean ready, fresh;

	private RadarScope() {
	}

	static void reset() {
		row = 0;
		ready = false;
	}

	/** Scans a few rows of the ground per tick; the picture is replaced when it is complete. */
	static void tick(B2Entity a) {
		if (map == null) map = new Sheet("b2 radar map", N, N);
		NativeImage image = map.getPixels();
		if (image == null) return;
		range = a.flight.frame.nimble() ? 350 : 250;
		double cell = range * 2 / N;
		if (row == 0) {
			scanX = Math.floor(a.getX() / cell) * cell;
			scanZ = Math.floor(a.getZ() / cell) * cell;
		}
		Level level = a.level();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int j = row; j < row + ROWS; j++) {
			for (int i = 0; i < N; i++) {
				double ox = i - N / 2.0 + 0.5, oz = j - N / 2.0 + 0.5, r = Math.sqrt(ox * ox + oz * oz) / (N / 2.0);
				int x = Mth.floor(scanX + ox * cell), z = Mth.floor(scanZ + oz * cell), colour = 0, h = Integer.MIN_VALUE;
				if (r < 1 && LevelTerrain.loaded(level, x, z)) {
					h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
					int west = i > 0 ? HEIGHTS[j * N + i - 1] : h, north = j > 0 ? HEIGHTS[(j - 1) * N + i] : h;
					if (west == Integer.MIN_VALUE) west = h;
					if (north == Integer.MIN_VALUE) north = h;
					boolean water = !level.getFluidState(p.set(x, h - 1, z)).isEmpty();
					// slopes that face the light are bright, water is dark; ground rising towards the aircraft's height turns amber, higher ground red
					double above = a.has(B2Entity.GROUND) ? -99 : h - a.getY();
					float k = water ? 0.05F : Mth.clamp(0.26F + (h - west) * 0.07F + (h - north) * 0.07F, 0.08F, 0.75F);
					int tint = above > 0 ? 0xFF5A46 : above > -14 ? 0xFFC860 : 0xDFFFF0;
					colour = (int) (Mth.clamp((1 - (float) r) * 5, 0, 1) * (above > -14 ? Math.max(k, 0.5F) : k) * 255) << 24 | tint;
				}
				HEIGHTS[j * N + i] = h;
				image.setPixel(i, j, colour);
			}
		}
		row += ROWS;
		if (row >= N) {
			row = 0;
			fresh = true;
			shownX = scanX;
			shownZ = scanZ;
			ready = true;
		}
	}

	/** How far from the middle something is drawn, as a share of the way to the rim. */
	private static double place(double distance) {
		if (distance <= range) return INNER * distance / range;
		return Math.min(OUTER, INNER + (OUTER - INNER) * Math.log(distance / range) / Math.log(Far.radar() / range));
	}

	/** Size of an aircraft: the farther away, the smaller; as in a window with 1080 lines. */
	private static float size(double distance) {
		return (float) Mth.clamp(32 * Math.pow(80 / (80 + distance), 0.36), 12, 28);
	}

	/** Where something lies on the picture, from its middle. */
	private record Spot(float x, float y, double distance) {
		boolean near() {
			return distance < range * 0.97;
		}
	}

	private static Spot spot(Vec3 own, double x, double z, double sin, double cos, float radius) {
		double dx = x - own.x, dz = z - own.z, d = Math.sqrt(dx * dx + dz * dz), k = d < 1e-3 ? 0 : place(d) * radius / d;
		return new Spot((float) ((-dx * cos - dz * sin) * k), (float) (-(-dx * sin + dz * cos) * k), d);
	}

	/** The buildings of the enemy base as red squares, or the way to it, or the way home, at the rim. */
	private static void mission(Vec3 own, float cx, float cy, float radius, double sin, double cos) {
		Mission.Stage stage = Briefing.stage();
		if (stage == null) return;
		boolean seen = false;
		for (MissionPayload.Target t : Briefing.targets()) {
			Spot s = spot(own, t.x(), t.z(), sin, cos, radius);
			if (!s.near()) continue;
			seen = true;
			Draw.symbol(Mark.SQUARE, cx + s.x, cy + s.y, 18, 0, 1.3F, Draw.RED);
		}
		boolean back = stage == Mission.Stage.RETURN || stage == Mission.Stage.ESCAPE;
		if (seen || !back && Briefing.targets().isEmpty()) return;
		Vec3 to = back ? Briefing.home() : Briefing.base();
		Spot s = spot(own, to.x, to.z, sin, cos, radius);
		Draw.symbol(back ? Mark.HOME : Mark.DIAMOND, cx + s.x, cy + s.y, 26, 0, 1.4F, back ? Draw.GREEN : Draw.AMBER);
	}

	/** Runways, and the own aircraft that stand somewhere, however far away they are. The nearest one of each comes with its distance. */
	private static void home(B2Entity a, Vec3 own, float cx, float cy, float radius, double sin, double cos, float partial) {
		Spot run = null, craft = null;
		for (Runway r : a.level().getAttachedOrElse(B2Registry.RUNWAYS, List.of())) {
			Spot s = spot(own, (r.thresholdX(false) + r.thresholdX(true)) / 2, (r.thresholdZ(false) + r.thresholdZ(true)) / 2, sin, cos, radius);
			float turn = (float) Math.toDegrees(Math.atan2(r.stepX(false), -r.stepZ(false))) + 180 - a.getYRot(partial);
			Draw.symbol(Mark.RUNWAY, cx + s.x, cy + s.y, s.near() ? 40 : 26, turn, 1.3F, Draw.WHITE);
			if (run == null || s.distance < run.distance) run = s;
		}
		for (FleetPayload.Craft c : Fleet.crafts()) {
			Spot s = spot(own, c.at().getX() + 0.5, c.at().getZ() + 0.5, sin, cos, radius);
			Draw.symbol(Outline.values()[Mth.clamp(c.kind(), 0, 2)].mark(), cx + s.x, cy + s.y, s.near() ? 26 : 20, 0, 1.4F, Draw.GREEN);
			if (craft == null || s.distance < craft.distance) craft = s;
		}
		// an aircraft on its runway: one number is enough for both
		boolean together = run != null && craft != null && !craft.near() && Math.abs(run.x - craft.x) < Hud.u(44) && Math.abs(run.y - craft.y) < Hud.u(18);
		if (!together) distance(run, cx, cy, radius, Draw.WHITE);
		distance(craft, cx, cy, radius, Draw.GREEN);
	}

	/** How far away it is, for something outside the part that is true to scale. */
	private static void distance(Spot s, float cx, float cy, float radius, int colour) {
		if (s != null && !s.near()) Draw.text(Draw.distance(s.distance), cx + s.x, cy + s.y + (s.y > radius * 0.5F ? -Hud.u(14) : Hud.u(24)), 13, 1, colour);
	}

	/** Whether one of the own aircraft stands here, which has a mark of its own. */
	private static boolean own(RadarPayload.Contact c, Vec3 at) {
		if (c.flies()) for (FleetPayload.Craft o : Fleet.crafts()) if (o.at().getCenter().distanceToSqr(at) < 6 * 6) return true;
		return false;
	}

	/** In heavy interference there is a mark everywhere, and none of them is true. */
	private static void snow(float cx, float cy, float radius) {
		float noise = Stage.noise();
		if (noise <= 0.02F) return;
		java.util.Random random = new java.util.Random(Stage.now() / 2 * 104729);
		for (int i = 0; i < 70 * noise; i++) {
			double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * radius * 0.95;
			Draw.rect(cx + (float) (Math.cos(a) * r), cy + (float) (Math.sin(a) * r), Hud.u(1.5F + 3 * random.nextFloat()), Hud.u(1.5F + 1.5F * random.nextFloat()), Draw.alpha(0xFFEAFFF4, 0.2F + 0.6F * random.nextFloat()));
		}
	}

	/** @param cx place of the middle and @param radius of the rim, pixels */
	static void draw(B2Entity a, float cx, float cy, float radius, float partial) {
		cx = Math.round(cx);
		cy = Math.round(cy);
		double yaw = Math.toRadians(a.getYRot(partial)), sin = Math.sin(yaw), cos = Math.cos(yaw);
		float scale = (float) (radius * INNER / range);
		Vec3 own = a.getPosition(partial);
		Draw.haze(cx, cy, radius, 0x50000000);
		if (ready) {
			if (fresh) {
				map.upload();
				fresh = false;
			}
			// north is up in the picture; turn it so that the nose is up, and slide it by the distance flown since the scan
			double dx = shownX - own.x, dz = shownZ - own.z;
			float x = (float) (-dx * cos - dz * sin) * scale, y = (float) -(-dx * sin + dz * cos) * scale;
			Draw.picture(map, cx + x, cy + y, radius * INNER * 2, 180 - a.getYRot(partial), 0xE0FFFFFF);
		}
		float beam = (System.currentTimeMillis() % 2600) / 2600F * 360, r = (float) Math.toRadians(beam);
		Draw.sector(cx, cy, radius - 1, beam - 50, beam, 0x00EAFFF4, 0x30EAFFF4);
		Draw.line(cx, cy, cx + Mth.sin(r) * (radius - 1), cy - Mth.cos(r) * (radius - 1), 1, 0x90EAFFF4);
		Draw.ring(cx, cy, radius * INNER / 2, 1, 0x28EAFFF4);
		Draw.ring(cx, cy, radius * INNER, 1, 0x40EAFFF4);
		Draw.ring(cx, cy, radius, 1.4F, Draw.DIM);
		// this is how far the rockets go
		if (Far.radar() > B2Entity.LOCK * 1.2 && a.rockets() > 0) Draw.ring(cx, cy, (float) place(B2Entity.LOCK) * radius, 1, 0x34FFB04A);
		for (int d = 0; d < 360; d += 30) {
			float w = (float) (Math.toRadians(d) + Math.PI - yaw), x = Mth.sin(w), y = -Mth.cos(w), in = radius - Hud.u(d % 90 == 0 ? 9 : 5);
			Draw.line(cx + x * in, cy + y * in, cx + x * radius, cy + y * radius, 1.2F, d == 0 ? Draw.WHITE : Draw.DIM);
		}

		home(a, own, cx, cy, radius, sin, cos, partial);
		mission(own, cx, cy, radius, sin, cos);
		snow(cx, cy, radius);
		for (RadarPayload.Contact c : Sight.contacts) {
			Entity e = a.level().getEntity(c.id());
			Vec3 p = e != null ? e.getPosition(partial) : new Vec3(c.x(), c.y(), c.z());
			Spot s = spot(own, p.x, p.z, sin, cos, radius);
			if (!s.near() && !c.flies() || own(c, p)) continue;
			float x = s.x, y = s.y;
			// a blip glows when the beam passes and fades until the next pass
			float bearing = (float) Math.toDegrees(Math.atan2(x, -y)), since = Mth.positiveModulo(beam - bearing, 360) / 360;
			boolean locked = c.id() == Sight.lockedId();
			float k = locked ? 1 : 1 - 0.7F * since;
			switch (c.kind()) {
				case RadarPayload.HOSTILE -> Draw.symbol(Mark.TRIANGLE, cx + x, cy + y, 16, 0, 1.3F, Draw.alpha(Draw.RED, k));
				case RadarPayload.PLAYER -> Draw.symbol(Mark.SQUARE, cx + x, cy + y, 16, 0, 1.3F, Draw.alpha(Draw.BLUE, k));
				case RadarPayload.FIGHTER, RadarPayload.JET, RadarPayload.AIRCRAFT -> Draw.symbol(e instanceof B2Entity b ? Outline.of(b).mark() : c.kind() == RadarPayload.AIRCRAFT ? Mark.BOMBER : Mark.FIGHTER, cx + x, cy + y, size(s.distance), (e == null ? c.yaw() : e.getYRot()) - a.getYRot(partial),
						Draw.alpha(c.kind() == RadarPayload.FIGHTER ? Draw.RED : Draw.AMBER, Math.max(0.7F, k)));
				default -> Draw.symbol(Mark.DOT, cx + x, cy + y, 9, 0, Draw.alpha(Draw.WHITE, k * 0.6F));
			}
		}
		for (Entity e : ((ClientLevel) a.level()).entitiesForRendering()) {
			if (!(e instanceof RocketEntity rocket)) continue;
			Vec3 p = e.getPosition(partial);
			Spot s = spot(own, p.x, p.z, sin, cos, radius);
			if (!s.near()) continue;
			boolean after = rocket.prey() == a.getId();
			if (after && System.currentTimeMillis() % 240 < 80) continue;
			Draw.symbol(Mark.DOT, cx + s.x, cy + s.y, after ? 18 : 12, 0, after ? Draw.RED : Draw.WHITE);
		}
		Vec3 target = Sight.target(partial);
		if (target != null) {
			Spot s = spot(own, target.x, target.z, sin, cos, radius);
			Draw.corners(cx + s.x, cy + s.y, Hud.u(Sight.lockedAircraft() ? size(s.distance) + 6 : 24), 0.25F, 1.2F, Draw.AMBER);
		}
		Draw.symbol(Outline.of(a).mark(), cx, cy, 28, 0, Draw.WHITE);
		// the way north, and how far the second ring and the rim are
		double north = Math.PI - yaw;
		Draw.text(Component.translatable("b2.hud.north"), cx + (float) Math.sin(north) * (radius - Hud.u(20)), cy - (float) Math.cos(north) * (radius - Hud.u(20)) + Hud.u(6), 15, 1, Draw.WHITE);
		float side = (float) Math.sqrt(0.5);
		Draw.text(String.valueOf((int) range), cx + radius * INNER * side + Hud.u(2), cy + radius * INNER * side + Hud.u(10), 13, 0, Draw.DIM);
		Draw.text(Draw.distance(Far.radar()), cx + radius * side + Hud.u(6), cy + radius * side + Hud.u(14), 13, 0, Draw.DIM);
	}
}
