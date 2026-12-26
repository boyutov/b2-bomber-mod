package io.github.boyutov.b2.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.net.RadarPayload;
import io.github.boyutov.b2.world.Mission;
import io.github.boyutov.b2.world.Runway;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Round radar picture, own heading up: relief of the ground, a turning beam and everything that moves. */
final class RadarScope {
	private static final Identifier BACK = B2Mod.id("textures/gui/radar_back.png"), FRONT = B2Mod.id("textures/gui/radar_front.png"), SWEEP = B2Mod.id("textures/gui/radar_sweep.png"), MAP = B2Mod.id("dynamic/radar_map");
	private static final int N = 128, ROWS = 16;
	/** Blocks from the middle to the second ring, true to scale: more for the fast ones. Between that ring and the rim distances shrink, up to {@link B2Entity#FAR}. */
	private static double range = 250;
	/** The rim lies at this share of the picture's half size, the second ring at that share of the way to the rim. */
	private static final float RIM = 116F / 128F, INNER = 78.6F / 116F, OUTER = 0.955F;

	private static DynamicTexture texture;
	private static final int[] HEIGHTS = new int[N * N];
	private static int row;
	private static double scanX, scanZ, shownX, shownZ;
	private static boolean ready;

	private RadarScope() {
	}

	static void reset() {
		row = 0;
		ready = false;
	}

	/** Scans a few rows of the ground per tick; the picture is replaced when it is complete. */
	static void tick(B2Entity a) {
		if (texture == null) {
			texture = new DynamicTexture(() -> "b2 radar map", N, N, true);
			Minecraft.getInstance().getTextureManager().register(MAP, texture);
		}
		NativeImage image = texture.getPixels();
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
					// ground rising towards the aircraft's height turns amber, higher ground red
					double above = a.has(B2Entity.GROUND) ? -99 : h - a.getY();
					float k = water ? 0.10F : Mth.clamp(0.36F + (h - west) * 0.06F + (h - north) * 0.06F + (h & 7) * 0.006F, 0.13F, 1);
					int red = above > 0 ? 255 : above > -14 ? 235 : 70, green = above > 0 ? 70 : above > -14 ? 170 : 235, blue = above > -14 ? 45 : 135;
					colour = (int) (Mth.clamp((1 - (float) r) * 9, 0, 1) * 225) << 24 | (int) (red * k) << 16 | (int) (green * k) << 8 | (int) (blue * k);
				}
				HEIGHTS[j * N + i] = h;
				image.setPixel(i, j, colour);
			}
		}
		row += ROWS;
		if (row >= N) {
			row = 0;
			texture.upload();
			shownX = scanX;
			shownZ = scanZ;
			ready = true;
		}
	}

	/** How far from the middle something is drawn, as a share of the way to the rim. */
	private static double place(double distance) {
		if (distance <= range) return INNER * distance / range;
		return Math.min(OUTER, INNER + (OUTER - INNER) * Math.log(distance / range) / Math.log(B2Entity.FAR / range));
	}

	/** Size of an aircraft: the farther away, the smaller. */
	private static float size(double distance) {
		return (float) Mth.clamp(14 * Math.pow(80 / (80 + distance), 0.36), 4.4, 12.5);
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
	private static void mission(GuiGraphics g, Vec3 own, float cx, float cy, float radius, double sin, double cos) {
		Mission.Stage stage = Briefing.stage();
		if (stage == null) return;
		boolean seen = false;
		for (MissionPayload.Target t : Briefing.targets()) {
			Spot s = spot(own, t.x(), t.z(), sin, cos, radius);
			if (!s.near()) continue;
			seen = true;
			Draw.symbol(g, Draw.SQUARE, cx + s.x, cy + s.y, 6.5F, 0, Draw.RED);
		}
		boolean back = stage == Mission.Stage.RETURN || stage == Mission.Stage.ESCAPE;
		if (seen || !back && Briefing.targets().isEmpty()) return;
		Vec3 to = back ? Briefing.home() : Briefing.base();
		Spot s = spot(own, to.x, to.z, sin, cos, radius);
		Draw.symbol(g, back ? Draw.HOME : Draw.DIAMOND, cx + s.x, cy + s.y, 10, 0, back ? Draw.GREEN : Draw.AMBER);
	}

	static void draw(GuiGraphics g, B2Entity a, float cx, float cy, float radius, float partial) {
		double yaw = Math.toRadians(a.getYRot(partial)), sin = Math.sin(yaw), cos = Math.cos(yaw);
		float size = radius / RIM * 2, scale = (float) (radius * INNER / range);
		Vec3 own = a.getPosition(partial);
		Draw.picture(g, BACK, cx, cy, size, 0, 256, 0xFFFFFFFF);
		if (ready) {
			// north is up in the picture; turn it so that the nose is up, and slide it by the distance flown since the scan
			double dx = shownX - own.x, dz = shownZ - own.z;
			float x = (float) (-dx * cos - dz * sin) * scale, y = (float) -(-dx * sin + dz * cos) * scale;
			g.enableScissor(Math.round(cx - radius), Math.round(cy - radius), Math.round(cx + radius), Math.round(cy + radius));
			Draw.picture(g, MAP, cx + x, cy + y, radius * INNER * 2, 180 - a.getYRot(partial), N, 0xF0FFFFFF);
			g.disableScissor();
		}
		float beam = (System.currentTimeMillis() % 2600) / 2600F * 360;
		Draw.picture(g, SWEEP, cx, cy, size, beam, 256, 0xB0FFFFFF);

		for (Runway r : a.level().getAttachedOrElse(B2Registry.RUNWAYS, List.of())) {
			Spot s = spot(own, (r.thresholdX(false) + r.thresholdX(true)) / 2, (r.thresholdZ(false) + r.thresholdZ(true)) / 2, sin, cos, radius);
			float turn = (float) Math.toDegrees(Math.atan2(r.stepX(false), -r.stepZ(false))) + 180 - a.getYRot(partial);
			Draw.symbol(g, Draw.RUNWAY, cx + s.x, cy + s.y, s.near() ? 14 : 8, turn, Draw.WHITE);
		}
		mission(g, own, cx, cy, radius, sin, cos);
		for (RadarPayload.Contact c : Sight.contacts) {
			Entity e = a.level().getEntity(c.id());
			Vec3 p = e != null ? e.getPosition(partial) : new Vec3(c.x(), c.y(), c.z());
			Spot s = spot(own, p.x, p.z, sin, cos, radius);
			if (!s.near() && !c.flies()) continue;
			float x = s.x, y = s.y;
			// a blip glows when the beam passes and fades until the next pass
			float bearing = (float) Math.toDegrees(Math.atan2(x, -y)), since = Mth.positiveModulo(beam - bearing, 360) / 360;
			float k = 1 - 0.72F * since;
			boolean locked = c.id() == Sight.lockedId();
			switch (c.kind()) {
				case RadarPayload.HOSTILE -> Draw.symbol(g, Draw.TRIANGLE, cx + x, cy + y, 5.5F, 0, Draw.alpha(Draw.RED, locked ? 1 : k));
				case RadarPayload.PLAYER -> Draw.symbol(g, Draw.SQUARE, cx + x, cy + y, 5.5F, 0, Draw.alpha(0xFF6FD6FF, locked ? 1 : k));
				case RadarPayload.FIGHTER, RadarPayload.JET, RadarPayload.AIRCRAFT -> Draw.symbol(g, c.kind() == RadarPayload.AIRCRAFT ? Draw.PLANE : Draw.JET, cx + x, cy + y, size(s.distance), (e == null ? c.yaw() : e.getYRot()) - a.getYRot(partial),
						Draw.alpha(c.kind() == RadarPayload.FIGHTER ? Draw.RED : Draw.AMBER, locked ? 1 : Math.max(0.65F, k)));
				default -> Draw.symbol(g, Draw.DOT, cx + x, cy + y, 3.2F, 0, Draw.alpha(Draw.GREEN, k * 0.8F));
			}
		}
		for (Entity e : ((ClientLevel) a.level()).entitiesForRendering()) {
			if (!(e instanceof RocketEntity rocket)) continue;
			Vec3 p = e.getPosition(partial);
			Spot s = spot(own, p.x, p.z, sin, cos, radius);
			if (!s.near()) continue;
			boolean after = rocket.prey() == a.getId();
			if (after && System.currentTimeMillis() % 240 < 80) continue;
			Draw.symbol(g, Draw.DOT, cx + s.x, cy + s.y, after ? 6.5F : 4.5F, 0, after ? Draw.RED : Draw.WHITE);
		}
		Vec3 target = Sight.target(partial);
		if (target != null) {
			Spot s = spot(own, target.x, target.z, sin, cos, radius);
			Draw.symbol(g, Draw.BOX, cx + s.x, cy + s.y, Sight.lockedAircraft() ? size(s.distance) + 3 : 11, 0, Draw.AMBER);
		}
		Draw.symbol(g, a instanceof JetEntity ? Draw.JET : Draw.PLANE, cx, cy, a instanceof JetEntity ? 12 : 11, 0, Draw.WHITE);
		Draw.picture(g, FRONT, cx, cy, size, 0, 256, 0xFFFFFFFF);
		// north mark on the rim
		double north = Math.PI - yaw;
		Draw.text(g, Component.translatable("b2.hud.north"), cx + (float) Math.sin(north) * radius * 0.82F, cy - (float) Math.cos(north) * radius * 0.82F - 2.5F, 0.62F, 1, Draw.WHITE);
		// how far the second ring and the rim are
		Draw.text(g, String.valueOf((int) range), cx + radius * 0.50F, cy + radius * 0.50F, 0.5F, 0, Draw.DIM);
		Draw.text(g, Draw.distance(B2Entity.FAR), cx + radius * 0.76F, cy + radius * 0.80F, 0.55F, 0, Draw.DIM);
	}
}
