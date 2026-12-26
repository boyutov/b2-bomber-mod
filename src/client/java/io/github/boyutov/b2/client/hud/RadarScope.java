package io.github.boyutov.b2.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.entity.B2Entity;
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
	/** Blocks from the middle to the rim. */
	private static final double RANGE = 224;
	private static final double CELL = RANGE * 2 / N;
	/** The rim lies at this share of the picture's half size. */
	private static final float RIM = 116F / 128F;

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
		if (row == 0) {
			scanX = Math.floor(a.getX() / CELL) * CELL;
			scanZ = Math.floor(a.getZ() / CELL) * CELL;
		}
		Level level = a.level();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int j = row; j < row + ROWS; j++) {
			for (int i = 0; i < N; i++) {
				double ox = i - N / 2.0 + 0.5, oz = j - N / 2.0 + 0.5, r = Math.sqrt(ox * ox + oz * oz) / (N / 2.0);
				int x = Mth.floor(scanX + ox * CELL), z = Mth.floor(scanZ + oz * CELL), colour = 0, h = Integer.MIN_VALUE;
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

	/** The buildings of the enemy base as red squares, or the way to it, or the way home, at the rim. */
	private static void mission(GuiGraphics g, Vec3 own, float cx, float cy, float scale, double sin, double cos) {
		Mission.Stage stage = Briefing.stage();
		if (stage == null) return;
		boolean seen = false;
		for (MissionPayload.Target t : Briefing.targets()) {
			double dx = t.x() - own.x, dz = t.z() - own.z;
			if (dx * dx + dz * dz > RANGE * RANGE * 0.94) continue;
			seen = true;
			Draw.symbol(g, Draw.SQUARE, cx + (float) (-dx * cos - dz * sin) * scale, cy - (float) (-dx * sin + dz * cos) * scale, 7.5F, 0, Draw.RED);
		}
		boolean back = stage == Mission.Stage.RETURN || stage == Mission.Stage.ESCAPE;
		if (seen || !back && Briefing.targets().isEmpty()) return;
		Vec3 to = (back ? Briefing.home() : Briefing.base()).subtract(own);
		double d = to.horizontalDistance(), k = d > RANGE * 0.9 ? RANGE * 0.9 / d : 1;
		Draw.symbol(g, back ? Draw.HOME : Draw.DIAMOND, cx + (float) ((-to.x * cos - to.z * sin) * k) * scale, cy - (float) ((-to.x * sin + to.z * cos) * k) * scale, 11, 0, back ? Draw.GREEN : Draw.AMBER);
	}

	static void draw(GuiGraphics g, B2Entity a, float cx, float cy, float radius, float partial) {
		double yaw = Math.toRadians(a.getYRot(partial)), sin = Math.sin(yaw), cos = Math.cos(yaw);
		float size = radius / RIM * 2, scale = (float) (radius / RANGE);
		Vec3 own = a.getPosition(partial);
		Draw.picture(g, BACK, cx, cy, size, 0, 256, 0xFFFFFFFF);
		if (ready) {
			// north is up in the picture; turn it so that the nose is up, and slide it by the distance flown since the scan
			double dx = shownX - own.x, dz = shownZ - own.z;
			float x = (float) (-dx * cos - dz * sin) * scale, y = (float) -(-dx * sin + dz * cos) * scale;
			g.enableScissor(Math.round(cx - radius), Math.round(cy - radius), Math.round(cx + radius), Math.round(cy + radius));
			Draw.picture(g, MAP, cx + x, cy + y, radius * 2, 180 - a.getYRot(partial), N, 0xF0FFFFFF);
			g.disableScissor();
		}
		float beam = (System.currentTimeMillis() % 2600) / 2600F * 360;
		Draw.picture(g, SWEEP, cx, cy, size, beam, 256, 0xB0FFFFFF);

		for (Runway r : a.level().getAttachedOrElse(B2Registry.RUNWAYS, List.of())) {
			double mx = (r.thresholdX(false) + r.thresholdX(true)) / 2 - own.x, mz = (r.thresholdZ(false) + r.thresholdZ(true)) / 2 - own.z, d = Math.sqrt(mx * mx + mz * mz);
			double k = d > RANGE * 0.93 ? RANGE * 0.93 / d : 1;
			float turn = (float) Math.toDegrees(Math.atan2(r.stepX(false), -r.stepZ(false))) + 180 - a.getYRot(partial);
			Draw.symbol(g, Draw.RUNWAY, cx + (float) (-mx * cos - mz * sin) * scale * (float) k, cy - (float) (-mx * sin + mz * cos) * scale * (float) k, k < 1 ? 9 : 17, turn, Draw.WHITE);
		}
		mission(g, own, cx, cy, scale, sin, cos);
		for (RadarPayload.Contact c : Sight.contacts) {
			Entity e = a.level().getEntity(c.id());
			Vec3 p = e != null ? e.getPosition(partial) : new Vec3(c.x(), c.y(), c.z());
			double dx = p.x - own.x, dz = p.z - own.z;
			if (dx * dx + dz * dz > RANGE * RANGE * 0.94) continue;
			float x = (float) (-dx * cos - dz * sin) * scale, y = (float) -(-dx * sin + dz * cos) * scale;
			// a blip glows when the beam passes and fades until the next pass
			float bearing = (float) Math.toDegrees(Math.atan2(x, -y)), since = Mth.positiveModulo(beam - bearing, 360) / 360;
			float k = 1 - 0.72F * since;
			boolean locked = c.id() == Sight.lockedId();
			switch (c.kind()) {
				case RadarPayload.HOSTILE -> Draw.symbol(g, Draw.TRIANGLE, cx + x, cy + y, 6.5F, 0, Draw.alpha(Draw.RED, locked ? 1 : k));
				case RadarPayload.PLAYER -> Draw.symbol(g, Draw.SQUARE, cx + x, cy + y, 6.5F, 0, Draw.alpha(0xFF6FD6FF, locked ? 1 : k));
				case RadarPayload.FIGHTER -> Draw.symbol(g, Draw.PLANE, cx + x, cy + y, 9.5F, e == null ? 0 : e.getYRot() - a.getYRot(partial), Draw.alpha(Draw.RED, locked ? 1 : Math.max(0.55F, k)));
				case RadarPayload.AIRCRAFT -> Draw.symbol(g, Draw.PLANE, cx + x, cy + y, 11, e == null ? 0 : e.getYRot() - a.getYRot(partial), Draw.alpha(Draw.AMBER, locked ? 1 : k));
				default -> Draw.symbol(g, Draw.DOT, cx + x, cy + y, 3.6F, 0, Draw.alpha(Draw.GREEN, k * 0.8F));
			}
		}
		for (Entity e : ((ClientLevel) a.level()).entitiesForRendering()) {
			if (!(e instanceof RocketEntity rocket)) continue;
			Vec3 p = e.getPosition(partial);
			double dx = p.x - own.x, dz = p.z - own.z;
			if (dx * dx + dz * dz > RANGE * RANGE * 0.94) continue;
			boolean after = rocket.prey() == a.getId();
			if (after && System.currentTimeMillis() % 240 < 80) continue;
			Draw.symbol(g, Draw.DOT, cx + (float) (-dx * cos - dz * sin) * scale, cy - (float) (-dx * sin + dz * cos) * scale, after ? 6.5F : 4.5F, 0, after ? Draw.RED : Draw.WHITE);
		}
		Vec3 target = Sight.target(partial);
		if (target != null) {
			double dx = target.x - own.x, dz = target.z - own.z, d = Math.sqrt(dx * dx + dz * dz), k = d > RANGE * 0.95 ? RANGE * 0.95 / d : 1;
			Draw.symbol(g, Draw.BOX, cx + (float) ((-dx * cos - dz * sin) * k) * scale, cy - (float) ((-dx * sin + dz * cos) * k) * scale, 13, 0, Draw.AMBER);
		}
		Draw.symbol(g, Draw.PLANE, cx, cy, 11, 0, Draw.WHITE);
		Draw.picture(g, FRONT, cx, cy, size, 0, 256, 0xFFFFFFFF);
		// north mark on the rim
		double north = Math.PI - yaw;
		Draw.text(g, Component.translatable("b2.hud.north"), cx + (float) Math.sin(north) * radius * 0.82F, cy - (float) Math.cos(north) * radius * 0.82F - 2.5F, 0.62F, 1, Draw.WHITE);
		Draw.text(g, Component.translatable("b2.hud.metres", (int) RANGE), cx + radius * 0.72F, cy + radius * 0.80F, 0.55F, 0, Draw.DIM);
	}
}
