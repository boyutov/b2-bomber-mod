package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.entity.B2Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The head of the pilot. It turns back over the shoulder, or stays with the locked target, while the aircraft flies on. In the cockpit it leans out to
 * look past the seat and down over the edge. The wheel of the mouse makes the picture wider or narrower.
 */
public final class Head {
	private enum Way { AHEAD, BACK, TARGET }

	/** Ticks for which the lock key has to be held until the eyes stay with the target. */
	private static final int HOLD = 5;
	/** How much more than elsewhere is seen from the cockpit, and the narrowest and widest picture, degrees from top to bottom. */
	private static final float WIDER = 14, NARROWEST = 24, WIDEST = 112;

	private static Way way = Way.AHEAD;
	/** 0 looking where the aircraft goes, 1 all the way there. */
	private static float share, shareOld;
	/** The other direction in the axes of the aircraft, to the right and up, and what the mouse has added while looking back, degrees. */
	private static float yaw, pitch, yawOld, pitchOld, handYaw, handPitch;
	private static int side = 1;
	/** Where the pilot last looked, degrees to the right of the nose, and towards which side he leans: -1 left, 1 right. He goes over from the one to the other when somebody passes behind the seat. */
	private static float seen, bend, bendOld;
	/** The camera at the tail has taken over. */
	private static boolean tail;
	/** Ticks since the lock key went down, and whether it has already done something this time. */
	private static int held;
	private static boolean done;
	/** Width of the picture in the cockpit and distance of the camera outside, compared with the usual ones; they stay from flight to flight. */
	private static float width = 1, widthOld = 1, widthWish = 1, distance = 1, distanceOld = 1, distanceWish = 1;
	private static boolean again;

	private Head() {
	}

	// ---- keys and mouse -----------------------------------------------------------------------------------------------------

	/** The lock key: a short touch takes the next target, held down it keeps the eyes on the one that is locked. */
	static void lock(LocalPlayer player, B2Entity a) {
		boolean down = Keys.LOCK.isDown(), pressed = false;
		while (Keys.LOCK.consumeClick()) pressed = true;
		if (pressed) {
			held = 0;
			done = Sight.active() || !Sight.locked() || !down;
			if (done) Sight.lockNext(player, a);
		}
		if (down) held++;
		else {
			if (held > 0 && held <= HOLD && !done) Sight.lockNext(player, a);
			held = 0;
		}
	}

	/** The mouse moved. @return whether it was used here and must not turn the player */
	public static boolean mouse(LocalPlayer player, double x, double y) {
		B2Entity a = Hud.aircraft();
		if (a == null || again) return false;
		if (way == Way.BACK && Keys.BACK.isDown()) {
			handYaw += (float) x * 0.15F;
			handPitch = Mth.clamp(handPitch - (float) y * 0.15F, -70, 80);
			return true;
		}
		// a narrow picture needs a calm hand, a look around a quick one
		boolean look = Keys.LOOK.isDown() && !Sight.active();
		if (look && a.isLocalPilot() && !Stunts.active()) PilotController.lookAround(player);
		double k = look ? 1.5 : inside() && !Sight.active() ? Math.min(1, width) : 1;
		if (Stunts.mouse(x * k, y * k)) return true;
		if (k == 1) return false;
		again = true;
		player.turn(x * k, y * k);
		again = false;
		return true;
	}

	/** The wheel of the mouse. @return whether it was used here */
	public static boolean wheel(double steps) {
		B2Entity a = Hud.aircraft();
		if (a == null || steps == 0) return false;
		// who presses the wheel to look back often turns it a little
		if (Keys.BACK.isDown() && !Sight.active()) return true;
		if (Sight.active()) Sight.closer(steps > 0);
		else if (inside()) widthWish = Mth.clamp(widthWish * (float) Math.pow(0.87, steps), 0.3F, 1.5F);
		else distanceWish = Mth.clamp(distanceWish * (float) Math.pow(0.9, steps), 0.5F, 2.2F);
		return true;
	}

	private static boolean inside() {
		return Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	/** Every tick. @param a the aircraft of the player, or null */
	static void tick(B2Entity a) {
		shareOld = share;
		yawOld = yaw;
		pitchOld = pitch;
		widthOld = width;
		distanceOld = distance;
		width += (widthWish - width) * 0.35F;
		distance += (distanceWish - distance) * 0.35F;
		bendOld = bend;
		bend += (Math.signum(seen) - bend) * 0.4F;
		if (a == null) {
			way = Way.AHEAD;
			share = shareOld = 0;
			held = 0;
			tail = false;
			return;
		}
		Way wish = Sight.active() ? Way.AHEAD : Keys.BACK.isDown() ? Way.BACK : held > HOLD && a.isLocalPilot() && Sight.locked() ? Way.TARGET : Way.AHEAD;
		boolean begins = wish != Way.AHEAD && wish != way;
		if (begins) {
			way = wish;
			handYaw = handPitch = 0;
			side = shoulder(a);
		}
		share = Mth.approach(share, wish == Way.AHEAD ? 0 : 1, 0.2F);
		if (share == 0) way = Way.AHEAD;
		// without windows at the back everything behind the bulkhead is seen by the camera at the tail
		tail = a.rearCamera() != null && share > 0.3F && (way == Way.BACK || way == Way.TARGET && Math.abs(Mth.wrapDegrees(yaw)) > (tail ? 105 : 120));
		if (way == Way.AHEAD) return;
		// right back is just past the edge of the seat
		float right = side * 178 + handYaw, up = 4 + handPitch;
		if (way == Way.TARGET) {
			Vec3 target = Sight.target(1);
			if (target == null) return;
			Vec3 to = a.toBodyAxes(target.subtract(a.view(0, 1)));
			right = (float) Math.toDegrees(Math.atan2(to.x, -to.z));
			up = (float) Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
		}
		if (begins && shareOld == 0) {
			yaw = yawOld = right;
			pitch = pitchOld = up;
		} else {
			yaw += Mth.clamp(Mth.wrapDegrees(right - yaw) * 0.5F, -45, 45);
			pitch += Mth.clamp((up - pitch) * 0.5F, -45, 45);
		}
	}

	/** Over which shoulder: where the locked target is, or else to the inside of the turn. */
	private static int shoulder(B2Entity a) {
		Vec3 target = Sight.target(1);
		if (target != null && a.isLocalPilot()) {
			Vec3 to = a.toBodyAxes(target.subtract(a.position()));
			if (to.z > 0) return to.x < 0 ? -1 : 1;
		}
		return a.toBodyAxes(new Vec3(0, 1, 0)).x > 0.05 ? -1 : 1;
	}

	// ---- picture ------------------------------------------------------------------------------------------------------------

	private static float smooth(float k) {
		k = Mth.clamp(k, 0, 1);
		return k * k * (3 - 2 * k);
	}

	private static float share(float partial) {
		return smooth(Mth.lerp(partial, shareOld, share));
	}

	/** Vertical field of view, degrees. @param usual as the player has set it */
	public static float view(float usual, B2Entity a, float partial) {
		float wide = usual + CameraRig.widen(a, partial);
		if (!inside()) return wide;
		float k = Mth.lerp(partial, widthOld, width);
		if (way == Way.BACK) k = Mth.lerp(share(partial), k, Math.max(k, 1));
		double half = Math.toRadians(Math.min(wide + WIDER, WIDEST)) / 2;
		return Mth.clamp((float) Math.toDegrees(2 * Math.atan(Math.tan(half) * k)), NARROWEST, WIDEST);
	}

	/** How far away the camera outside stands, compared with the usual distance. */
	static float distance(float partial) {
		return Mth.lerp(partial, distanceOld, distance);
	}

	/** The picture comes from the camera at the tail. */
	public static boolean rear() {
		return tail && inside();
	}

	/** Turns a view from the cockpit. @param turn how the pilot would look, changed here, @return where his eyes are, in the axes of the aircraft */
	static Vec3 inside(B2Entity a, int seat, Quaternionf turn, float partial) {
		Quaternionf attitude = a.attitude(partial);
		Vector3f e = new Quaternionf(attitude).conjugate().mul(turn).transform(new Vector3f(0, 0, -1));
		float right = (float) Math.toDegrees(Mth.atan2(e.x, -e.z)), up = (float) Math.toDegrees(Math.asin(Mth.clamp(e.y, -1, 1))), k = share(partial);
		if (tail) {
			boolean back = way == Way.BACK;
			turn.set(attitude).rotateY(-(back ? 180 + handYaw : Mth.lerp(partial, yawOld, yaw)) * Mth.DEG_TO_RAD).rotateX((back ? Mth.clamp(handPitch - 4, -60, 60) : Mth.lerp(partial, pitchOld, pitch)) * Mth.DEG_TO_RAD);
			return a.rearCamera();
		}
		if (k > 0 && !(way == Way.BACK && a.rearCamera() != null)) {
			right = Mth.lerp(k, right, Mth.lerp(partial, yawOld, yaw));
			up = Mth.lerp(k, up, Mth.lerp(partial, pitchOld, pitch));
			// the usual view is banked a little differently: it takes a moment to change over
			turn.slerp(new Quaternionf(attitude).rotateY(-right * Mth.DEG_TO_RAD).rotateX(up * Mth.DEG_TO_RAD), Math.min(1, k * 4));
		}
		seen = Mth.wrapDegrees(right);
		return a.eye(seat).add(lean(Math.abs(seen), up, Mth.lerp(partial, bendOld, bend)));
	}

	/** The eyes move with the head: to the side and forward when it turns, and out over the edge to look down. Blocks. @param turned degrees away from the nose */
	private static Vec3 lean(float turned, float up, float side) {
		float far = smooth((turned - 85) / 70), down = smooth((-up - 10) / 35) * smooth((turned - 15) / 45);
		return new Vec3(side * Math.min(0.30F, 0.13F * smooth((turned - 20) / 60) + 0.13F * far + 0.11F * down), 0.05 * far + 0.04 * down, -0.17 * far);
	}

	/** Turns a view from outside. @param turn how the camera would look, changed here, @param level how much the horizon counts, 0..1, @return the same */
	static Quaternionf outside(B2Entity a, Quaternionf turn, float level, float partial) {
		float k = share(partial);
		if (k == 0) return turn;
		Quaternionf attitude = a.attitude(partial);
		if (way == Way.BACK) {
			if (k < 0.5F) return turn;
			// from in front of the aircraft to whatever is behind it
			Quaternionf fixed = new Quaternionf(attitude).rotateY((180 - handYaw) * Mth.DEG_TO_RAD).rotateX(Mth.clamp(handPitch - 7, -80, 80) * Mth.DEG_TO_RAD);
			return turn.set(CameraRig.level(a.getYRot(partial) + 180 + handYaw, Mth.clamp(7 - handPitch, -80, 80)).slerp(fixed, 1 - level));
		}
		Vector3f to = new Quaternionf(attitude).rotateY(-Mth.lerp(partial, yawOld, yaw) * Mth.DEG_TO_RAD).rotateX(Mth.lerp(partial, pitchOld, pitch) * Mth.DEG_TO_RAD).transform(new Vector3f(0, 0, -1));
		Vector3f up = new Vector3f(0, 1, 0).mul(level).add(turn.transform(new Vector3f(0, 1, 0)).mul(1.001F - level)), right = new Vector3f(to).cross(up);
		if (right.length() < 0.05F) return turn;
		right.normalize();
		up.set(right).cross(to);
		return turn.slerp(new Quaternionf().setFromNormalized(new Matrix3f(right, up, new Vector3f(to).negate())), k);
	}
}
