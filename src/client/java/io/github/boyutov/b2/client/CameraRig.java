package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.fx.Effects;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Where the camera stands while flying: in the pilot's head, far behind the aircraft or in the targeting pod. */
public final class CameraRig {
	private static final double DISTANCE = 40;

	public record Shot(Vec3 at, float yaw, float pitch, float roll) {
	}

	private CameraRig() {
	}

	/** @return the view from an aircraft, or null when the viewer does not sit in one */
	public static Shot shot(Entity viewer, boolean detached, boolean mirrored, float partial) {
		if (viewer.getVehicle() instanceof ParachuteEntity seat && detached) {
			float y = viewer.getViewYRot(partial) + (mirrored ? 180 : 0), p = viewer.getViewXRot(partial) * (mirrored ? -1 : 1);
			return new Shot(behind(viewer, seat.getPosition(partial).add(0, 4.2, 0), y, p, 15), y, p, 0);
		}
		if (!(viewer.getVehicle() instanceof B2Entity aircraft)) return null;
		float yaw = viewer.getViewYRot(partial), pitch = viewer.getViewXRot(partial);
		if (Sight.active()) return new Shot(Sight.eye(aircraft, partial), yaw, pitch, 0);
		if (detached) {
			if (mirrored) {
				yaw += 180;
				pitch = -pitch;
			}
			return new Shot(behind(viewer, aircraft.toWorld(0, 3.2, 0, partial).add(0, 4.5, 0), yaw, pitch, DISTANCE), yaw, pitch, 0);
		}
		Vec3 eye = aircraft.view(Math.max(0, aircraft.getPassengers().indexOf(viewer)), partial);
		// tilt the head with the aircraft: compare its "up" with the level view
		Vector3f up = aircraft.attitude(partial).transform(new Vector3f(0, 1, 0));
		Vec3 ahead = Vec3.directionFromRotation(pitch, yaw), right = new Vec3(-Mth.cos(yaw * Mth.DEG_TO_RAD), 0, -Mth.sin(yaw * Mth.DEG_TO_RAD)), level = right.cross(ahead);
		float roll = (float) -Mth.atan2(up.x * right.x + up.z * right.z, up.x * level.x + up.y * level.y + up.z * level.z);
		return new Shot(eye, yaw, pitch, roll);
	}

	/** A place behind a point, nearer if a wall is in the way. */
	private static Vec3 behind(Entity viewer, Vec3 pivot, float yaw, float pitch, double distance) {
		Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-distance), wish = pivot.add(back);
		HitResult hit = viewer.level().clip(new ClipContext(pivot, wish, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
		return hit.getType() == HitResult.Type.MISS ? wish : hit.getLocation().add(back.normalize().scale(-0.6));
	}

	/** Trembling after an explosion or a hard landing, degrees. */
	public static float tremble(int axis) {
		float s = Effects.shake();
		if (s < 0.01F) return 0;
		double t = System.nanoTime() / 1e9 * 31 + axis * 17;
		return (float) (Math.sin(t) + Math.sin(t * 1.7 + 1) * 0.6 + Math.sin(t * 2.9 + 2) * 0.35) * s * 0.9F;
	}
}
