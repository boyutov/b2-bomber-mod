package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.Stand;
import io.github.boyutov.b2.story.Shot;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Moves the camera through the takes of a scene. */
public final class Director {
	/** Numbers of one key: place, what is looked at, view, bank. */
	private static final int SIZE = 8;

	private record Take(int ticks, int on, int by, int at, int as, int ease, float shake, float hand, float soft, int sharp, int[] without, boolean exact, float[] keys) {
		int count() {
			return keys.length / SIZE;
		}
	}

	private static @Nullable Take take;
	/** How many of its ticks are over, and how many of them pass in one tick now: fewer while somebody takes his time over his words. */
	private static float spent, pace = 1;
	private static float fov = 50;
	/** Where the camera was last, for takes whose people have gone. */
	private static Vec3 last = Vec3.ZERO, lastLook = new Vec3(0, 0, 1);
	/** What the camera looks at, a little later than it really is there. */
	private static @Nullable Vec3 eased;
	private static long easedAt;
	private static float focus = 1000, soft;

	private Director() {
	}

	static void shoot(CompoundTag t) {
		int[] raw = t.getIntArray("k").orElse(new int[0]);
		if (raw.length < SIZE) return;
		float[] keys = new float[raw.length];
		for (int i = 0; i < raw.length; i++) keys[i] = Float.intBitsToFloat(raw[i]);
		take = new Take(Math.max(1, t.getIntOr("t", 1)), t.getIntOr("on", -1), t.getIntOr("by", 0), t.getIntOr("at", -1), t.getIntOr("as", 0), t.getIntOr("e", 1), t.getFloatOr("s", 0), t.getFloatOr("h", 0.3F), t.getFloatOr("b", 1), t.getIntOr("f", -1), t.getIntArray("no").orElse(new int[0]), t.getBooleanOr("x", false), keys);
		spent = 0;
		pace = take.exact ? 1 : Stage.pace();
		eased = null;
		young = 2;
		places();
	}

	/** Ticks for which a take counts as new: who is put somewhere else for it does not go there in front of the camera. */
	private static int young;

	private static void places() {
		if (Minecraft.getInstance().level != null) for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) if (e instanceof PersonEntity p) p.cut();
	}

	private static long joltAt;
	private static float joltFor;

	/** Something hits the ground near the camera. */
	static void jolt(float k) {
		joltAt = System.nanoTime();
		joltFor = k;
	}

	/** At the beginning of every tick. */
	static void tick() {
		spent += pace;
		pace = take != null && take.exact ? 1 : Stage.pace();
		if (young > 0) {
			young--;
			places();
		}
	}

	/** Back to the eyes of the player. */
	static void cut() {
		take = null;
		young = 2;
		places();
	}

	/** Whether the camera belongs to a scene now. */
	public static boolean active() {
		return take != null;
	}

	/** The aircraft with which the camera flies, or null when it stands somewhere. */
	public static @Nullable B2Entity ride() {
		Take t = take;
		return t != null && t.on >= 0 && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(t.on) instanceof B2Entity a ? a : null;
	}

	/** Somebody is left out of this take. */
	public static boolean without(int id) {
		Take t = take;
		if (t != null) for (int i : t.without) if (i == id) return true;
		return false;
	}

	/** The camera is in a room that flies along. */
	public static boolean indoors() {
		Take t = take;
		return t != null && t.on >= 0 && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(t.on) instanceof SetEntity;
	}

	/** The scenery in which the camera is, or null when it is somewhere in the land. */
	static SetEntity.@Nullable Kind room() {
		Take t = take;
		return t != null && t.on >= 0 && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(t.on) instanceof SetEntity s ? s.kind() : null;
	}

	/** Distance at which the picture is sharp, blocks. */
	public static float focus() {
		return focus;
	}

	/** How soft the rest gets: lines of a picture that is 720 lines high. */
	public static float soft() {
		return soft;
	}

	/** Height of the view, degrees. */
	public static float fov() {
		return fov;
	}

	/** Place and direction of the camera in this frame, or null. */
	public static io.github.boyutov.b2.client.CameraRig.@Nullable Shot now(float partial) {
		Take t = take;
		if (t == null) return null;
		float k = Mth.clamp((spent + partial * pace) / t.ticks, 0, 1);
		k = switch (t.ease) {
			case 0 -> k;
			case 2 -> k * k;
			case 3 -> k * (2 - k);
			default -> k * k * (3 - 2 * k);
		};
		float[] v = new float[SIZE];
		int n = t.count();
		float at = k * (n - 1);
		int i = Math.min((int) at, Math.max(0, n - 2));
		for (int j = 0; j < SIZE; j++) v[j] = n == 1 ? t.keys[j] : curve(t.keys, i, n, j, at - i);
		Vec3 eye = place(t.on, t.by, v[0], v[1], v[2], partial), look = place(t.at, t.as, v[3], v[4], v[5], partial);
		if (eye == null) eye = last;
		if (look == null) look = eye.add(lastLook);
		last = eye;
		// whoever holds the camera follows somebody a moment later
		long now = System.nanoTime();
		if (t.at >= 0 && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(t.at) instanceof PersonEntity p && p.carrier() == null) {
			eased = eased == null || eased.distanceToSqr(look) > 9 ? look : eased.lerp(look, 1 - Math.exp(-(now - easedAt) / 1e9 * 7));
			easedAt = now;
			look = eased;
		}
		Vec3 way = look.subtract(eye);
		if (way.lengthSqr() < 1e-6) way = lastLook;
		lastLook = way;
		fov = v[6] < 1 ? Mth.lerp(k, 50, Minecraft.getInstance().options.fov().get()) : v[6];
		lens(t, eye, way, partial);
		float yaw = (float) Mth.atan2(-way.x, way.z), pitch = (float) -Mth.atan2(way.y, way.horizontalDistance());
		v[7] += bank(t, way, partial);
		double s = (now / 1000000L % 1000000L) / 1000.0;
		if (t.hand > 0) {
			// nobody holds a camera quite still
			float h = t.hand, far = Mth.clamp((float) way.length() / 6, 0.4F, 1.4F);
			yaw += (float) (Math.sin(s * 0.61) + 0.55 * Math.sin(s * 1.37 + 1) + 0.22 * Math.sin(s * 3.1 + 2)) * h * 0.0105F / far;
			pitch += (float) (Math.sin(s * 0.73 + 4) + 0.55 * Math.sin(s * 1.61 + 2) + 0.22 * Math.sin(s * 2.7)) * h * 0.0085F / far;
			v[7] += (float) (Math.sin(s * 0.43 + 1) + 0.5 * Math.sin(s * 0.97)) * h * 0.5F;
			eye = eye.add(Math.sin(s * 0.52) * h * 0.022, Math.sin(s * 0.83 + 2) * h * 0.016, Math.sin(s * 0.47 + 3) * h * 0.022);
		}
		if (t.shake > 0) {
			// everything trembles
			yaw += (float) (Math.sin(s * 1.3) + 0.6 * Math.sin(s * 2.9 + 1) + 0.3 * Math.sin(s * 6.1 + 2)) * t.shake * 0.5F * Mth.DEG_TO_RAD;
			pitch += (float) (Math.sin(s * 1.7 + 4) + 0.6 * Math.sin(s * 3.3 + 2) + 0.3 * Math.sin(s * 7.3)) * t.shake * 0.5F * Mth.DEG_TO_RAD;
		}
		float since = (now - joltAt) / 1e9F, jolt = joltFor * (float) Math.exp(-since * 4.2);
		if (jolt > 0.01F && since >= 0) {
			yaw += (float) (Math.sin(since * 61) + 0.6 * Math.sin(since * 97 + 1)) * jolt * 0.016F;
			pitch += (float) (Math.sin(since * 73 + 2) + 0.6 * Math.sin(since * 113)) * jolt * 0.018F;
			v[7] += (float) Math.sin(since * 53 + 1) * jolt * 1.3F;
			eye = eye.add(Math.sin(since * 67) * jolt * 0.03, Math.sin(since * 83 + 1) * jolt * 0.04, Math.sin(since * 71 + 2) * jolt * 0.03);
		}
		return new io.github.boyutov.b2.client.CameraRig.Shot(eye, new Quaternionf().rotationYXZ(Mth.PI - yaw, -pitch, -v[7] * Mth.DEG_TO_RAD));
	}

	/** A camera in an aircraft leans with it: the horizon is tilted then, and not the face. Degrees, clockwise. */
	private static float bank(Take t, Vec3 way, float partial) {
		if (t.by != Shot.BODY || t.on < 0 || Minecraft.getInstance().level == null || !(Minecraft.getInstance().level.getEntity(t.on) instanceof Stand on)) return 0;
		Vec3 up = on.toWorld(0, 1, 0, partial).subtract(on.toWorld(0, 0, 0, partial)), right = way.cross(new Vec3(0, 1, 0));
		if (right.lengthSqr() < 0.02 * way.lengthSqr()) return 0;
		right = right.normalize();
		return 0.86F * (float) Math.toDegrees(Math.atan2(up.dot(right), up.dot(right.cross(way.normalize()))));
	}

	/** Sharp is what the camera looks at, or somebody. The nearer it is and the narrower the view, the softer is the rest. */
	private static void lens(Take t, Vec3 eye, Vec3 way, float partial) {
		Entity who = t.sharp < 0 || Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(t.sharp);
		float z = (float) (who == null ? way.length() : eyes(who, partial).subtract(eye).dot(way.normalize()));
		focus = Math.max(0.3F, z);
		soft = 11.5F * t.soft * (float) Math.pow(Mth.clamp(36 / fov, 0.4F, 1.7F), 1.4) * Mth.clamp(4.6F / focus, 0, 1.15F);
		if (soft < 0.4F) soft = 0;
	}

	private static Vec3 eyes(Entity who, float partial) {
		Stand on = who instanceof PersonEntity p ? p.carrier() : null;
		if (on != null) {
			Vector3f v = ((PersonEntity) who).turned(on, partial).transform(new Vector3f(0, 1.5F, 0));
			return ((PersonEntity) who).pinned(on, partial).add(v.x, v.y, v.z);
		}
		if (who instanceof PersonEntity p && p.rest().low()) return p.head();
		return who.getPosition(partial).add(0, 1.5 * (who instanceof PersonEntity p ? p.size() : 1), 0);
	}

	/** Through all keys without a corner. */
	private static float curve(float[] keys, int i, int n, int j, float t) {
		float b = keys[i * SIZE + j], c = keys[(i + 1) * SIZE + j];
		if (n == 2) return Mth.lerp(t, b, c);
		float a = i == 0 ? 2 * b - c : keys[(i - 1) * SIZE + j], d = i + 2 >= n ? 2 * c - b : keys[(i + 2) * SIZE + j];
		return 0.5F * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
	}

	/** A point that belongs to somebody, in the world. */
	private static @Nullable Vec3 place(int id, int by, float x, float y, float z, float partial) {
		if (id < 0 || by == Shot.WORLD) return new Vec3(x, y, z);
		Entity e = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(id);
		if (e == null) return null;
		Stand on = e instanceof PersonEntity p ? p.carrier() : null;
		Vec3 at = on != null ? ((PersonEntity) e).pinned(on, partial) : e.getPosition(partial);
		if (by == Shot.PLACE) return at.add(x, y, z);
		if (by == Shot.BODY && e instanceof Stand s) return s.toWorld(x, y, z, partial);
		if (on != null) {
			// he looks along +z there, and his left is +x
			Vector3f v = ((PersonEntity) e).turned(on, partial).transform(new Vector3f(-x, y, -z));
			return at.add(v.x, v.y, v.z);
		}
		float yaw = e instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getViewYRot(partial);
		// x to the right of somebody, z behind him
		Vector3f v = new Quaternionf().rotationY(Mth.PI - yaw * Mth.DEG_TO_RAD).transform(new Vector3f(x, y, z));
		return at.add(v.x, v.y, v.z);
	}
}
