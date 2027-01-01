package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.Aerobatics.Figure;
import io.github.boyutov.b2.flight.Aerobatics.Mode;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.Vectors;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Flight without limits. It begins by itself when the pilot raises the nose steeply or holds a roll key, and ends when the aircraft
 * flies level again. Here are the mouse that goes on over the zenith, a camera that can stand on its head, and the names of the figures.
 */
public final class Stunts {
	/** The picture runs ahead of the aircraft no further than this: it should be seen from behind, and the cockpit has a roof. Radians. */
	private static final float AHEAD = 11 * Mth.DEG_TO_RAD;
	private static final Aerobatics WISH = new Aerobatics();

	private static double rollBefore;
	/** Ticks since a roll key was pressed, and how often the pilot has heard that it is too low for a roll. */
	private static int asked, told;
	/** The aircraft had to save itself: the roll keys work again when they have been let go. */
	private static boolean blocked;
	/** How far the mouse has raised the nose within the last moments, degrees, and where the pilot looked a tick ago. */
	private static float raised, pitchBefore;
	/** The brake key has done its work for this time; and so has the key that raises the nose, which would only stall the slow aircraft after the cobra. */
	private static boolean braked, spent;

	/** How much of the picture is taken with the camera of this class, 0..1. */
	private static float share, shareOld;
	/** The camera behind the aircraft. */
	private static final Quaternionf outside = new Quaternionf(), outsideOld = new Quaternionf();
	/** Where the pilot looks, in the axes of the aircraft, and what is left of an earlier direction. */
	private static final Vector3f eyes = new Vector3f(0, 0, -1), eyesOld = new Vector3f(0, 0, -1);
	private static final Quaternionf rest = new Quaternionf();
	private static boolean chaseBefore, fresh;
	/** The present limit; it begins with what normal flight has left behind and shrinks to {@link #AHEAD}. */
	private static float most = AHEAD;
	/** The copilot looks around from this heading of the aircraft. */
	private static float seatYaw;
	/** Looking around: degrees from the normal view. */
	private static float lookYaw, lookPitch, lookYawOld, lookPitchOld;

	/** What was flown: angles that have come together, ticks in one position, and the name for the display. */
	private static double rolled, circled, steepest, deepest;
	private static int rolls, still, straight;
	private static final int[] kept = new int[5];
	private static double[] pathBefore;
	private static Component feat;
	private static int featAge = 1000, leaning;

	private Stunts() {
	}

	public static boolean active() {
		return WISH.active();
	}

	private static boolean byHand() {
		return WISH.mode == Mode.BY_HAND;
	}

	/** How often the roll keys have taken turns. */
	static int swings() {
		return WISH.swings();
	}

	/** Levelling out, by wish or because the ground came near. */
	public static boolean levelling() {
		return WISH.mode == Mode.LEVELLING;
	}

	/** The nose stands across the path on purpose. */
	static boolean rearing() {
		return WISH.rearing();
	}

	/** The mouse moves the aim, so it is worth a mark on the display. */
	public static boolean steering() {
		return byHand() && !WISH.pulling();
	}

	/** The aircraft has stayed on its wing or on its back for a while, and the pilot may wonder how to get back. */
	public static boolean waiting() {
		return leaning > 24;
	}

	/** The name of what the pilot has just done, or null. */
	public static Component feat() {
		return featAge < 50 ? feat : null;
	}

	/** 1 when the name is new, 0 when it is about to go. */
	public static float featFresh(float partial) {
		return Mth.clamp((50 - featAge - partial) / 14, 0, 1);
	}

	public static void reset() {
		WISH.stop();
		share = shareOld = 0;
		featAge = 1000;
		leaning = 0;
		blocked = braked = spent = false;
		raised = 0;
	}

	// ---- beginning and end ---------------------------------------------------------------------------------------------------

	/**
	 * Every tick before the physics.
	 *
	 * @param clean wheels up, in the air, nothing else to do: the aircraft may do what it likes
	 * @param roll  the roll keys, -1 left to 1 right
	 * @param pull  the key that raises the nose
	 * @param look  the pilot only looks around
	 * @param brake the brake key: together with a nose that goes up it makes a brake of the whole aircraft, if the nozzles can turn
	 * @return whether the aircraft flies without limits now
	 */
	static boolean begin(B2Entity a, LocalPlayer player, boolean clean, double roll, boolean pull, boolean look, boolean brake) {
		raised = raised * 0.75F + (active() || look ? 0 : pitchBefore - player.getXRot());
		pitchBefore = player.getXRot();
		if (!brake) braked = false;
		if (!pull) spent = false;
		if (brake && !braked && clean && (!active() || byHand()) && (pull || raised > 16) && Aerobatics.mayRear(a.flight, a.terrain)) {
			if (!active()) start(a, player, true);
			WISH.rear();
			braked = spent = true;
			return true;
		}
		pull &= !spent;
		if (roll == 0) blocked = false;
		boolean pressed = roll != 0 && roll != rollBefore;
		rollBefore = roll;
		if (active() || !clean) return active();
		asked = pressed ? 0 : asked + 1;
		// too near to the ground for a roll the keys only bank the aircraft, as they always did
		if (roll != 0 && !blocked && asked % 8 == 0 && Aerobatics.fits(a.flight, roll < 0 ? Figure.ROLL_LEFT : Figure.ROLL_RIGHT, a.terrain) || pull) start(a, player, true);
		else if (roll != 0 && !blocked && asked == 20 && told++ < 3) player.displayClientMessage(Component.translatable("b2.message.too_low"), true);
		else if (!look && player.getXRot() < -Math.toDegrees(a.flight.frame.steep) && a.flight.airspeed > 26 && Vectors.angle(a.flight.path(), array(player.getViewVector(1))) < 1.05) start(a, player, false);
		return active();
	}

	/** For aircraft that may be steered straight down: pulls out in the last moment. @return whether that was necessary */
	static boolean save(B2Entity a, LocalPlayer player) {
		if (active() || !WISH.rescue(a.flight, a.terrain)) return false;
		look(a, player, true);
		Voice.say("recover", 30, null);
		return true;
	}

	/** Everything goes on from the present picture. */
	private static void start(B2Entity a, LocalPlayer player, boolean keys) {
		double[][] v = look(a, player, keys);
		WISH.byHand(a.flight, v[0], v[1]);
		most = Math.max(AHEAD, (float) Vectors.angle(a.flight.path(), WISH.aim));
	}

	/** Takes the camera over. @return where the pilot looks and what is up in his picture */
	private static double[][] look(B2Entity a, LocalPlayer player, boolean keys) {
		Quaternionf view = CameraRig.level(player.getYRot(), player.getXRot());
		if (share == 0) {
			outside.set(view);
			outsideOld.set(view);
			a.attitude(1).conjugate().transform(view.transform(new Vector3f(0, 0, -1)), eyes);
			eyesOld.set(eyes);
			lookYaw = lookPitch = lookYawOld = lookPitchOld = 0;
		}
		fresh = true;
		double[] look = array(view.transform(new Vector3f(0, 0, -1))), top = array(view.transform(new Vector3f(0, 1, 0))), path = a.flight.path();
		// a pilot who looks around while pressing a key still means the way ahead
		if (keys && Vectors.angle(path, look) > 0.45) {
			look = path;
			top = new double[] {0, 1, 0};
		}
		most = Math.max(AHEAD, (float) Vectors.angle(path, look));
		rolled = circled = steepest = deepest = 0;
		rolls = still = straight = 0;
		Arrays.fill(kept, 0);
		pathBefore = null;
		return new double[][] {look, top};
	}

	/** Back to level flight and to the normal controls. */
	static void finish(B2Entity a) {
		if (active()) WISH.level(a.flight, 0);
	}

	/** Fills in the controls while the aircraft flies without limits. */
	static void controls(B2Entity a, FlightModel.Controls c, double roll, boolean pull) {
		if (WISH.guard(a.flight, a.terrain)) {
			Voice.say("recover", 30, null);
			blocked = true;
		}
		WISH.tick(a.flight, c, roll, pull && !spent);
		// over before the camera was here at all: the pilot must not look at the ground again
		if (!active() && share < 1) giveBack(Minecraft.getInstance().player);
	}

	/** After the physics: moves the camera, and gives the view back when everything is over. */
	static void follow(B2Entity a, LocalPlayer player, boolean keys) {
		boolean before = active();
		if (before && (a.flight.onGround || a.has(B2Entity.DYING) || !keys && WISH.ordinary(a.flight))) WISH.stop();
		shareOld = share;
		outsideOld.set(outside);
		eyesOld.set(eyes);
		lookYawOld = lookYaw;
		lookPitchOld = lookPitch;
		featAge++;
		if (byHand()) judge(a.flight);
		leaning = WISH.leaning() ? leaning + 1 : 0;
		share = Mth.approach(share, active() ? 1 : 0, active() ? 0.125F : 0.07F);
		if (share == 0) return;
		if (!Keys.LOOK.isDown()) {
			lookYaw *= 0.6F;
			lookPitch *= 0.6F;
		}
		boolean chase = !steering();
		most = Math.max(AHEAD, most - 1.4F * Mth.DEG_TO_RAD);
		// behind the aircraft while a key bends the path, otherwise where the mouse points
		Vector3f path = vector(a.flight.path()), ahead = chase ? path : near(path, vector(WISH.aim)), top = vector(byHand() ? WISH.head : WISH.up);
		top.sub(new Vector3f(ahead).mul(ahead.dot(top))).normalize();
		Vector3f right = new Vector3f(ahead).cross(top);
		outside.slerp(new Quaternionf().setFromNormalized(new Matrix3f(right, top, new Vector3f(ahead).negate())), chase ? 0.24F : 0.4F).normalize();
		turnEyes(a, chase);
		if (Sight.active()) return;
		if (!active()) {
			if (before) giveBack(player);
		} else if (share == 1) {
			// nobody needs the player's own direction now, so the head of the pilot points along the aircraft
			Sight.turn(player, a.getYRot(), 0);
		}
	}

	/** The normal camera goes on in the same direction. */
	private static void giveBack(LocalPlayer player) {
		double[] v = WISH.aim;
		Sight.turn(player, (float) (Mth.atan2(-v[0], v[2]) * Mth.RAD_TO_DEG), (float) (-Math.asin(Mth.clamp(v[1], -0.5, 0.5)) * Mth.RAD_TO_DEG));
	}

	// ---- mouse ----------------------------------------------------------------------------------------------------------------

	/** The mouse moved. @return whether it was used here and must not turn the player */
	static boolean mouse(double x, double y) {
		B2Entity a = Hud.aircraft();
		if (a == null || !active() || !a.isLocalPilot() || Sight.active()) return false;
		float right = (float) x * 0.15F, up = (float) -y * 0.15F;
		if (Keys.LOOK.isDown()) {
			lookYaw += right;
			lookYawOld += right;
			float before = lookPitch;
			lookPitch = Mth.clamp(lookPitch + up, -85, 85);
			lookPitchOld += lookPitch - before;
			return true;
		}
		if (!steering()) return true;
		raised += up;
		// the picture follows the hand at once, the aircraft later
		Vector3f before = vector(WISH.aim);
		WISH.look(Math.toRadians(up), Math.toRadians(right));
		Quaternionf turn = new Quaternionf().rotationTo(before, vector(WISH.aim));
		Vector3f path = vector(a.flight.path()), nose = new Vector3f(0, 0, -1);
		for (Quaternionf q : new Quaternionf[] {outside, outsideOld}) {
			q.premul(turn);
			Vector3f v = q.transform(new Vector3f(0, 0, -1));
			q.premul(new Quaternionf().rotationTo(v, near(path, new Vector3f(v))));
		}
		Quaternionf attitude = a.attitude(1), body = new Quaternionf(attitude).conjugate().mul(turn).mul(attitude);
		near(nose, body.transform(eyes));
		near(nose, body.transform(eyesOld));
		return true;
	}

	private static void turnEyes(B2Entity a, boolean chase) {
		Vector3f goal = chase ? new Vector3f(0, 0, -1) : near(new Vector3f(0, 0, -1), a.attitude(1).conjugate().transform(vector(WISH.aim)));
		// another way of steering: keep the direction and let the difference fade away
		if (fresh || chase != chaseBefore) rest.rotationTo(goal, eyes);
		fresh = false;
		chaseBefore = chase;
		rest.slerp(new Quaternionf(), 0.2F);
		rest.transform(eyes.set(goal));
	}

	/** Pulls a direction back until it is close enough to another one. */
	private static Vector3f near(Vector3f to, Vector3f v) {
		float angle = to.angle(v);
		return angle <= most ? v : v.set(new Quaternionf().slerp(new Quaternionf().rotationTo(to, v), most / angle).transform(new Vector3f(to)));
	}

	/** Every tick for the copilot: the head turns with the aircraft while it flies without limits. */
	static void ride(B2Entity a, LocalPlayer player) {
		shareOld = share;
		boolean stunts = a.has(B2Entity.STUNT);
		if (stunts && share == 0) seatYaw = a.getYRot();
		if (!stunts && share == 1) {
			Vector3f v = seat(a, player.getYRot(), player.getXRot(), 1).transform(new Vector3f(0, 0, -1));
			Sight.turn(player, (float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG), (float) -Math.asin(Mth.clamp(v.y, -1, 1)) * Mth.RAD_TO_DEG);
			share = 0;
		}
		share = Mth.approach(share, stunts ? 1 : 0, 0.125F);
	}

	// ---- the names of the figures --------------------------------------------------------------------------------------------

	private static void judge(FlightModel f) {
		double[] path = f.path(), roof = f.axis(1), wing = f.axis(0);
		double turn = -f.wz * 0.05;
		still = Math.abs(turn) < 0.02 || turn * rolled < 0 ? still + 1 : 0;
		if (still > 6) {
			rolled = 0;
			rolls = 0;
		} else {
			rolled += turn;
			if (Math.abs(rolled) > (rolls + 1) * 2 * Math.PI - 0.3) {
				rolls++;
				Stage.deed("roll");
				name(rolls == 1 ? Component.translatable("b2.figure.roll") : Component.translatable("b2.figure.rolls", rolls));
			}
		}
		if (pathBefore != null) {
			double pull = Vectors.dot(Vectors.plus(path, pathBefore, -1), roof);
			straight = pull < 0.008 ? straight + 1 : 0;
			if (straight > 8) circled = steepest = deepest = 0;
			else circled += Math.max(0, pull);
			steepest = Math.max(steepest, path[1]);
			deepest = Math.min(deepest, path[1]);
			if (circled > 2 * Math.PI - 0.45) {
				boolean loop = steepest > 0.8 && deepest < -0.8;
				Stage.deed(loop ? "loop" : "circle");
				name(Component.translatable(loop ? "b2.figure.loop" : "b2.figure.circle"));
				circled = steepest = deepest = 0;
			}
		}
		pathBefore = path;
		boolean level = Math.abs(path[1]) < 0.35;
		keep(4, WISH.rearing() && f.alpha > 1.1, 3, "cobra");
		keep(0, path[1] > 0.95, 20, "climb");
		keep(1, path[1] < -0.94 && circled < 1.8, 14, "dive");
		keep(2, level && roof[1] < -0.9, 30, "inverted");
		keep(3, level && Math.abs(wing[1]) > 0.94, 26, "knife");
	}

	private static void keep(int which, boolean now, int enough, String name) {
		kept[which] = now ? kept[which] + 1 : 0;
		if (kept[which] == enough) name(Component.translatable("b2.figure." + name));
	}

	static void name(Component name) {
		feat = name;
		featAge = 0;
		Audio.play("ping", Minecraft.getInstance().player.position(), 0.5F, 1.5F, 0);
	}

	// ---- picture ------------------------------------------------------------------------------------------------------------

	/** How far the picture has moved over from the normal camera, 0..1. */
	static float share(float partial) {
		float k = Mth.lerp(partial, shareOld, share);
		return k * k * (3 - 2 * k);
	}

	/** The view from behind. @param yaw, pitch how far another mod has turned the camera away from the player's direction */
	static Quaternionf outside(float yaw, float pitch, float partial) {
		return around(new Quaternionf(outsideOld).slerp(outside, partial), yaw, pitch, partial);
	}

	/** The view from the cockpit. */
	static Quaternionf inside(B2Entity a, float yaw, float pitch, float partial) {
		Vector3f e = new Vector3f(eyesOld).lerp(eyes, partial).normalize();
		return around(a.attitude(partial).mul(new Quaternionf().rotationTo(new Vector3f(0, 0, -1), e)), yaw, pitch, partial);
	}

	/** The view of the copilot. */
	static Quaternionf seat(B2Entity a, float yaw, float pitch, float partial) {
		return a.attitude(partial).rotateY((seatYaw - yaw) * Mth.DEG_TO_RAD).rotateX(-pitch * Mth.DEG_TO_RAD);
	}

	private static Quaternionf around(Quaternionf q, float yaw, float pitch, float partial) {
		return q.rotateY(-(Mth.lerp(partial, lookYawOld, lookYaw) + yaw) * Mth.DEG_TO_RAD).rotateX((Mth.lerp(partial, lookPitchOld, lookPitch) - pitch) * Mth.DEG_TO_RAD);
	}

	/** Direction the pilot wants to fly to. */
	static Vec3 aim() {
		return new Vec3(WISH.aim[0], WISH.aim[1], WISH.aim[2]);
	}

	private static Vector3f vector(double[] v) {
		return new Vector3f((float) v[0], (float) v[1], (float) v[2]);
	}

	private static double[] array(Vector3f v) {
		return Vectors.unit(new double[] {v.x, v.y, v.z});
	}

	private static double[] array(Vec3 v) {
		return new double[] {v.x, v.y, v.z};
	}
}
