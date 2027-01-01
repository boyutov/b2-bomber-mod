package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.fx.Trails;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.SukhoiEntity;
import io.github.boyutov.b2.flight.FlightModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The outline of the aircraft laid over the ground below it, softer and paler the higher it flies. */
public final class GroundShadow {
	private static final Identifier BOMBER = B2Mod.id("textures/effect/shadow.png"), FIGHTER = B2Mod.id("textures/effect/shadow_fighter.png"), SUKHOI = B2Mod.id("textures/effect/shadow_su57.png"),
			LINER = B2Mod.id("textures/effect/shadow_liner.png"), RAIDER = B2Mod.id("textures/effect/shadow_raider.png"), NEMO = B2Mod.id("textures/effect/shadow_nemo.png");
	private static final int NX = 16, NZ = 8;
	private static final float REACH = 46;
	private final float[] points = new float[(NX + 1) * (NZ + 1) * 4];
	private Identifier texture;

	public Identifier texture() {
		return texture;
	}

	/** @return the shadow relative to the interpolated position of the aircraft, or null when it flies too high */
	public static GroundShadow of(B2Entity aircraft, float partial) {
		Vec3 origin = new Vec3(Mth.lerp(partial, aircraft.xo, aircraft.getX()), Mth.lerp(partial, aircraft.yo, aircraft.getY()), Mth.lerp(partial, aircraft.zo, aircraft.getZ()));
		if (aircraft.terrain.surface(origin.x, origin.y + 1, origin.z, REACH) == FlightModel.Terrain.NONE) return null;
		GroundShadow s = new GroundShadow();
		boolean small = aircraft instanceof JetEntity;
		HeavyEntity.Kind heavy = aircraft instanceof HeavyEntity h ? h.kind() : null;
		s.texture = aircraft instanceof SukhoiEntity ? SUKHOI : small ? FIGHTER : heavy == null ? BOMBER : heavy == HeavyEntity.Kind.LINER ? LINER : heavy == HeavyEntity.Kind.RAIDER ? RAIDER : NEMO;
		// the part of the plan view that the picture shows
		double[] part = heavy == null ? small ? new double[] {10, -13, 26} : new double[] {28, -13.6, 28} : switch (heavy) {
			case LINER -> new double[] {19, -19, 38};
			case RAIDER -> new double[] {16, -16, 34};
			case NEMO -> new double[] {10, -7.5, 14};
		};
		double half = part[0], front = part[1], length = part[2];
		float dark = 0.62F * (Trails.daylight(aircraft.level()) - 0.1F) / 0.9F;
		int o = 0;
		for (int j = 0; j <= NZ; j++) {
			for (int i = 0; i <= NX; i++, o += 4) {
				Vec3 p = aircraft.toWorld(half * (2.0 * i / NX - 1), 3, front + length * j / NZ, partial);
				double ground = aircraft.terrain.surface(p.x, p.y + 0.5, p.z, REACH);
				boolean none = ground == FlightModel.Terrain.NONE;
				s.points[o] = (float) (p.x - origin.x);
				s.points[o + 1] = none ? -4 : (float) (ground - origin.y) + 0.04F;
				s.points[o + 2] = (float) (p.z - origin.z);
				s.points[o + 3] = none ? 0 : Mth.clamp(dark * (1 - (float) (p.y - 3 - ground) / REACH), 0, dark);
			}
		}
		return s;
	}

	public void draw(PoseStack.Pose pose, VertexConsumer out) {
		for (int j = 0; j < NZ; j++) {
			for (int i = 0; i < NX; i++) {
				vertex(pose, out, i, j);
				vertex(pose, out, i, j + 1);
				vertex(pose, out, i + 1, j + 1);
				vertex(pose, out, i + 1, j);
			}
		}
	}

	private void vertex(PoseStack.Pose pose, VertexConsumer out, int i, int j) {
		int o = (j * (NX + 1) + i) * 4;
		out.addVertex(pose, points[o], points[o + 1], points[o + 2]).setColor(255, 255, 255, (int) (points[o + 3] * 255)).setUv((float) i / NX, (float) j / NZ)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
	}
}
