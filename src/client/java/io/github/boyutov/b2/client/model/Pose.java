package io.github.boyutov.b2.client.model;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How somebody holds himself: the turns of his joints. Everything is measured in pixels of his skin, from the middle between his soles: y up, z to where
 * he faces, x to his left. Of two things the first is on his right side.
 */
public final class Pose {
	static final float HIP = 12, WAIST = 17, NECK = 24, SHOULDER = 22.4F, ELBOW = 18, KNEE = 6;
	/** From the elbow to the palm, and from the knee to the sole. */
	static final float FORE = 5.3F, SHIN = 6;
	static final int RIGHT = 0, LEFT = 1;

	/** Where the hips are, compared with somebody who stands straight. */
	public final Vector3f root = new Vector3f();
	public final Quaternionf hips = new Quaternionf(), chest = new Quaternionf(), head = new Quaternionf();
	/** How far the head turns to what he looks at; that comes on top of everything else. */
	final Quaternionf gaze = new Quaternionf();
	final Quaternionf[] arm = {new Quaternionf(), new Quaternionf()}, leg = {new Quaternionf(), new Quaternionf()};
	/** How far elbows and knees are bent, how far the shoulders are pulled up, how much longer the shins are than they should be. */
	final float[] elbow = new float[2], knee = new float[2], shrug = new float[2], longer = new float[2];
	/** From the middle to a shoulder and to a hip. */
	float wide = 6;
	static final float HIPS = 2;

	public Pose set(Pose p) {
		root.set(p.root);
		hips.set(p.hips);
		chest.set(p.chest);
		head.set(p.head);
		gaze.set(p.gaze);
		wide = p.wide;
		for (int i = 0; i < 2; i++) {
			arm[i].set(p.arm[i]);
			leg[i].set(p.leg[i]);
			elbow[i] = p.elbow[i];
			knee[i] = p.knee[i];
			shrug[i] = p.shrug[i];
			longer[i] = p.longer[i];
		}
		return this;
	}

	/** Goes a part of the way to another pose. */
	public Pose mix(Pose to, float k) {
		if (k <= 0) return this;
		if (k >= 1) return set(to);
		root.lerp(to.root, k);
		hips.slerp(to.hips, k);
		chest.slerp(to.chest, k);
		head.slerp(to.head, k);
		for (int i = 0; i < 2; i++) {
			mixArm(to, i, k);
			leg[i].slerp(to.leg[i], k);
			knee[i] = Mth.lerp(k, knee[i], to.knee[i]);
			longer[i] = Mth.lerp(k, longer[i], to.longer[i]);
		}
		return this;
	}

	void mixArm(Pose to, int i, float k) {
		arm[i].slerp(to.arm[i], k);
		elbow[i] = Mth.lerp(k, elbow[i], to.elbow[i]);
		shrug[i] = Mth.lerp(k, shrug[i], to.shrug[i]);
	}

	// ---- joints by their angles --------------------------------------------------------------------------------------------------

	/** An arm that swings. @param forward and @param out radians, @param bend of the elbow, @param inward how far the forearm turns to the other side */
	Pose arm(int side, float forward, float out, float bend, float inward) {
		int s = side == RIGHT ? -1 : 1;
		arm[side].rotationZYX(s * out, -s * inward, -forward);
		elbow[side] = bend;
		return this;
	}

	Pose arms(float forward, float out, float bend, float inward) {
		return arm(RIGHT, forward, out, bend, inward).arm(LEFT, forward, out, bend, inward);
	}

	/** @param down forward and down, @param left the face or the body turns to the left, @param tilt to the right shoulder */
	static Quaternionf turn(float down, float left, float tilt) {
		return new Quaternionf().rotationYXZ(left, down, tilt);
	}

	// ---- joints by the place that hands and feet reach for -------------------------------------------------------------------------

	/** A hand goes to a place. @param at in front of the upright chest, @param pole where the elbow points */
	Pose hand(int side, Vector3f at, Vector3f pole) {
		Vector3f from = new Vector3f(side == RIGHT ? -wide : wide, SHOULDER + shrug[side], 0);
		elbow[side] = reach(from, at, SHOULDER - ELBOW, FORE, pole, true, arm[side]);
		return this;
	}

	/** Coordinates for the right hand; the left one does the same on its side. */
	Pose hand(int side, float x, float y, float z, float poleX, float poleY, float poleZ) {
		int s = side == RIGHT ? 1 : -1;
		return hand(side, new Vector3f(s * x, y, z), new Vector3f(s * poleX, poleY, poleZ));
	}

	Pose hands(float x, float y, float z, float poleX, float poleY, float poleZ) {
		return hand(RIGHT, x, y, z, poleX, poleY, poleZ).hand(LEFT, x, y, z, poleX, poleY, poleZ);
	}

	/** A place that belongs to the head, seen from the chest. */
	Vector3f atHead(float x, float y, float z) {
		return new Quaternionf(gaze).mul(head).transform(new Vector3f(x, y - NECK, z)).add(0, NECK, 0);
	}

	/** A place that belongs to the hips, seen from the chest. */
	Vector3f atHips(float x, float y, float z) {
		return chest.conjugate(new Quaternionf()).transform(new Vector3f(x, y - WAIST, z)).add(0, WAIST, 0);
	}

	/** A place on the ground around him, seen from the chest. */
	Vector3f atFloor(Vector3f at) {
		Vector3f v = hips.conjugate(new Quaternionf()).transform(new Vector3f(at).sub(root).sub(0, HIP, 0)).add(0, HIP, 0);
		return atHips(v.x, v.y, v.z);
	}

	/** A foot stands on a place of the ground around him. */
	Pose foot(int side, float x, float y, float z, float out) {
		int s = side == RIGHT ? -1 : 1;
		Vector3f at = hips.conjugate(new Quaternionf()).transform(new Vector3f(s * x, y, z).sub(root).sub(0, HIP, 0)).add(0, HIP, 0);
		Vector3f from = new Vector3f(s * HIPS, HIP, 0);
		knee[side] = reach(from, at, HIP - KNEE, SHIN + longer[side], new Vector3f(s * out, 0, 1), false, leg[side]);
		return this;
	}

	Pose feet(float x, float y, float z, float out) {
		return foot(RIGHT, x, y, z, out).foot(LEFT, x, y, z, out);
	}

	/** Two bones of the lengths a and b. @param arm the joint opens to the front, otherwise to the back, @return how far it is bent */
	private static float reach(Vector3f from, Vector3f to, float a, float b, Vector3f pole, boolean arm, Quaternionf out) {
		Vector3f u = to.sub(from, new Vector3f());
		float d = u.length();
		if (d < 1e-3F) u.set(0, -1, 0);
		else u.div(d);
		d = Mth.clamp(d, Math.abs(a - b) + 0.5F, a + b - 0.01F);
		Vector3f p = pole.sub(u.mul(pole.dot(u), new Vector3f()), new Vector3f());
		if (p.lengthSquared() < 1e-5F) p.set(u.z, 0, -u.x);
		if (p.lengthSquared() < 1e-5F) p.set(1, 0, 0);
		p.normalize();
		float angle = acos((a * a + d * d - b * b) / (2 * a * d));
		Vector3f bone = u.mul(Mth.cos(angle), new Vector3f()).add(new Vector3f(p).mul(Mth.sin(angle)));
		Vector3f y = bone.negate(new Vector3f()), z = new Vector3f(p).sub(new Vector3f(bone).mul(p.dot(bone)));
		if (z.lengthSquared() < 1e-6F) z.set(0, 0, 1);
		z.normalize().mul(arm ? -1 : 1);
		out.setFromNormalized(new Matrix3f(y.cross(z, new Vector3f()), y, z));
		return Mth.PI - acos((a * a + b * b - d * d) / (2 * a * b));
	}

	private static float acos(float x) {
		return (float) Math.acos(Mth.clamp(x, -1, 1));
	}

	// ---- the frames of the parts ------------------------------------------------------------------------------------------------------

	/** Where each part is: a place of the upright figure goes in, the place in this pose comes out. */
	static final class Bones {
		final Matrix4f hips = new Matrix4f(), chest = new Matrix4f(), head = new Matrix4f();
		final Matrix4f[] upper = {new Matrix4f(), new Matrix4f()}, fore = {new Matrix4f(), new Matrix4f()}, thigh = {new Matrix4f(), new Matrix4f()}, shin = {new Matrix4f(), new Matrix4f()};

		Bones(Pose p) {
			about(hips.translation(p.root), 0, HIP, 0, p.hips);
			about(chest.set(hips), 0, WAIST, 0, p.chest);
			about(head.set(chest), 0, NECK, 0, p.head);
			for (int i = 0; i < 2; i++) {
				float x = i == RIGHT ? -p.wide : p.wide, leg = i == RIGHT ? -HIPS : HIPS;
				about(upper[i].set(chest).translate(0, p.shrug[i], 0), x, SHOULDER, 0, p.arm[i]);
				about(fore[i].set(upper[i]), x, ELBOW, 0, new Quaternionf().rotationX(-p.elbow[i]));
				about(thigh[i].set(hips), leg, HIP, 0, p.leg[i]);
				about(shin[i].set(thigh[i]), leg, KNEE, 0, new Quaternionf().rotationX(p.knee[i]));
			}
		}

		private static void about(Matrix4f m, float x, float y, float z, Quaternionf turn) {
			m.translate(x, y, z).rotate(turn).translate(-x, -y, -z);
		}
	}
}
