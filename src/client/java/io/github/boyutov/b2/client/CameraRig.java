package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.fx.Effects;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where the camera stands while flying: in the pilot's head, far behind the aircraft or in the targeting pod. */
public final class CameraRig {
	/** Position and orientation; the camera looks along its -Z axis. */
	public record Shot(Vec3 at, Quaternionf turn) {
	}

	private CameraRig() {
	}

	/**
	 * @param yaw   where the game would look, degrees; other mods may already have turned it
	 * @param front the camera stands in front of the player and looks back
	 * @param plain without looking back or after a target
	 * @return the view from an aircraft, or null when the viewer does not sit in one
	 */
	public static Shot shot(Entity viewer, boolean detached, boolean front, float yaw, float pitch, float partial, boolean plain) {
		if (viewer.getVehicle() instanceof ParachuteEntity seat && detached) {
			Quaternionf turn = level(yaw, pitch);
			return new Shot(behind(viewer, seat.getPosition(partial).add(0, 4.2, 0), turn, 15), turn);
		}
		if (!(viewer.getVehicle() instanceof B2Entity aircraft)) return null;
		Quaternionf turn = level(yaw, pitch);
		if (Sight.active()) return new Shot(Sight.eye(aircraft, partial), turn);
		boolean pilot = aircraft.isPilot(viewer);
		float stunts = Stunts.share(partial);
		// what other mods have added to the direction of the player, for example to look around
		float side = Mth.wrapDegrees(yaw - viewer.getViewYRot(partial) - (front ? 180 : 0)), down = (front ? -pitch : pitch) - viewer.getViewXRot(partial);
		if (detached) {
			if (!pilot) stunts = 0;
			// in aerobatics the wings may stand upright, so the camera steps back until they fit into the picture
			double[] place = aircraft.watch();
			Vec3 above = new Vec3(0, place[1], 0);
			if (stunts > 0) {
				Quaternionf behind = Stunts.outside(side, down, partial);
				turn.slerp(front ? behind.rotateY(Mth.PI) : behind, stunts);
				above = above.lerp(new Vec3(turn.transform(new Vector3f(0, (float) place[1], 0))), stunts);
			}
			if (!plain) Head.outside(aircraft, turn, 1 - stunts, partial);
			return new Shot(behind(viewer, aircraft.toWorld(0, 3.2, 0, partial).add(above), turn, Mth.lerp(stunts, place[0], place[2]) * (1 + 0.22 * rush(aircraft, partial)) * Head.distance(partial)), turn);
		}
		// tilt the head with the aircraft: compare its "up" with the level view
		Vector3f up = new Quaternionf(turn).conjugate().mul(aircraft.attitude(partial)).transform(new Vector3f(0, 1, 0));
		turn.rotateZ((float) -Mth.atan2(up.x, up.y));
		if (stunts > 0) turn.slerp(pilot ? Stunts.inside(aircraft, side, down, partial) : Stunts.seat(aircraft, yaw, pitch, partial), stunts);
		int seat = Math.max(0, aircraft.getPassengers().indexOf(viewer));
		if (plain) return new Shot(aircraft.view(seat, partial), turn);
		Vec3 eye = Head.inside(aircraft, seat, turn, partial);
		return new Shot(aircraft.toWorld(eye.x, eye.y, eye.z, partial), turn);
	}

	private static float rushOld, rush;

	/** How much a nimble aircraft runs away from the camera, 0..1: with its speed and with the thrust. */
	private static float rush(B2Entity a, float partial) {
		return a.flight.frame.nimble() ? Mth.lerp(partial, rushOld, rush) : 0;
	}

	/** Every tick. @param a the aircraft of the player, or null */
	static void tick(B2Entity a) {
		rushOld = rush;
		float wish = a == null || !a.flight.frame.nimble() ? 0 : Mth.clamp(((float) a.velocity().length() - 40) / 62, 0, 1) * 0.6F + Mth.clamp((a.power() - 0.6F) / 0.4F, 0, 1) * 0.4F;
		rush += (wish - rush) * 0.07F;
	}

	/** The faster, the wider the picture; degrees. */
	public static float widen(B2Entity a, float partial) {
		return 9 * rush(a, partial);
	}

	/** Orientation of a level camera. */
	static Quaternionf level(float yaw, float pitch) {
		return new Quaternionf().rotationYXZ(Mth.PI - yaw * Mth.DEG_TO_RAD, -pitch * Mth.DEG_TO_RAD, 0);
	}

	/** A place behind a point, nearer if a wall is in the way. */
	private static Vec3 behind(Entity viewer, Vec3 pivot, Quaternionf turn, double distance) {
		Vec3 back = new Vec3(turn.transform(new Vector3f(0, 0, 1))), wish = pivot.add(back.scale(distance));
		HitResult hit = viewer.level().clip(new ClipContext(pivot, wish, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
		return hit.getType() == HitResult.Type.MISS ? wish : hit.getLocation().add(back.scale(-0.6));
	}

	/** Trembling after an explosion or a hard landing, degrees. */
	public static float tremble(int axis) {
		float s = Effects.shake();
		if (s < 0.01F) return 0;
		double t = System.nanoTime() / 1e9 * 31 + axis * 17;
		return (float) (Math.sin(t) + Math.sin(t * 1.7 + 1) * 0.6 + Math.sin(t * 2.9 + 2) * 0.35) * s * 0.9F;
	}
}
