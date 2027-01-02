package io.github.boyutov.b2.client.model;

import io.github.boyutov.b2.client.render.PersonState;
import io.github.boyutov.b2.client.story.Breath;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Turns what somebody does into the pose of his body: he stands, walks or sits, does something with his hands, speaks with them, and looks somewhere. */
public final class Acting {
	/** Pixels of a skin in a block. */
	public static final float PIXELS = 16 / 0.9375F;

	private Acting() {
	}

	public static Pose pose(PersonState s) {
		Pose p = new Pose();
		p.wide = s.slim ? 5.5F : 6;
		float t = s.ageInTicks, move = s.move;
		// a short gesture lies on top of what he does all the time
		Gesture base = s.base();
		boolean pilot = base == Gesture.FLY || base == Gesture.YOKE, low = base.low() && !pilot;
		float body = base == Gesture.HUG ? 0 : low ? 0.1F : 0.28F;
		// the head turns to what he looks at, and the chest follows it a little
		float yaw = -s.yRot * Mth.DEG_TO_RAD, pitch = s.xRot * Mth.DEG_TO_RAD;
		p.gaze.rotationYXZ(yaw * (1 - body), pitch * 0.92F, yaw * 0.10F);
		// how somebody stands who does nothing
		stand(p, s, t);
		if (move > 0.002F) {
			Pose walking = new Pose();
			walking.wide = p.wide;
			walking.gaze.set(p.gaze);
			walk(walking, s);
			p.mix(walking, move);
		}
		if (base != Gesture.NONE) p = with(p, base, base == s.gesture ? s.gestureFor : 200, move > 0.002F && !base.sits() && !base.low(), t, s, 1);
		if (base != s.gesture && s.gesture != Gesture.NONE) p = with(p, s.gesture, s.gestureFor, move > 0.002F || base.sits() || base.low(), t, s, in(s.gesture, s.gestureFor));
		if (s.talk > 0.01F && !low) talk(p, s, t);
		// the dead do not breathe
		if (base == Gesture.FALLEN || base == Gesture.GONE || base == Gesture.PRONE || base == Gesture.COVERED) return p;
		breathe(p, s, t);
		p.chest.premul(new Quaternionf().rotationY(yaw * body));
		p.head.premul(p.gaze);
		return p;
	}

	/** @param legs whether his legs go on with what they have been doing: whoever walks or sits needs them for it */
	private static Pose with(Pose p, Gesture g, float n, boolean legs, float t, PersonState s, float k) {
		Pose q = new Pose().set(p);
		act(q, g, t, n, s);
		if (legs) {
			for (int i = 0; i < 2; i++) {
				q.leg[i].set(p.leg[i]);
				q.knee[i] = p.knee[i];
			}
			q.root.set(p.root);
			q.hips.set(p.hips);
		}
		p.mix(q, k);
		return p;
	}

	/** In and out of a short gesture. */
	private static float in(Gesture g, float n) {
		return g.ticks == 0 ? 1 : soft(Mth.clamp((g.ticks - n) / 7F, 0, 1));
	}

	static float soft(float k) {
		return k * k * (3 - 2 * k);
	}

	private static float soft(float k, float from, float to) {
		return soft(Mth.clamp((k - from) / (to - from), 0, 1));
	}

	// ---- on his feet -------------------------------------------------------------------------------------------------------------

	private static void stand(Pose p, PersonState s, float t) {
		// the weight rests on one leg, and after some seconds on the other one
		float w = Mth.clamp(Mth.sin(t * 0.017F + s.id * 1.9F) * 2.6F, -1, 1), step = s.step * 1.1F;
		p.root.set(w * 0.62F, -0.10F - 0.16F * Math.abs(w), 0);
		p.hips.rotationYXZ(-w * 0.05F, 0, w * 0.035F);
		p.chest.rotationYXZ(w * 0.07F, 0.015F, -w * 0.05F);
		p.foot(Pose.RIGHT, 2.15F + 0.25F * Math.max(0, w), step * Math.max(0, Mth.sin(s.turned)), 0.75F * Math.max(0, w), 0.16F + 0.16F * Math.max(0, w));
		p.foot(Pose.LEFT, 2.15F + 0.25F * Math.max(0, -w), step * Math.max(0, -Mth.sin(s.turned)), 0.75F * Math.max(0, -w), 0.16F + 0.16F * Math.max(0, -w));
		float a = Mth.sin(t * 0.021F + s.id) * 0.03F;
		p.arm(Pose.RIGHT, 0.02F + a, 0.055F + 0.03F * Math.max(0, -w), 0.24F + a, 0.35F).arm(Pose.LEFT, 0.02F - a, 0.055F + 0.03F * Math.max(0, w), 0.24F - a, 0.35F);
	}

	private static void walk(Pose p, PersonState s) {
		float run = soft(s.pace, 0.13F, 0.19F), cycle = s.walked, turn = cycle * Mth.TWO_PI;
		// how long a sole stays on the ground, and how far it goes back meanwhile
		float stance = Mth.lerp(run, 0.58F, 0.40F), half = Math.min(Mth.lerp(run, 4.9F, 5.6F), stance * length(s.pace) * PIXELS / 2);
		p.root.set(0.34F * Mth.sin(turn) * (1 - run), Mth.lerp(run, -0.62F, -1.15F) - Mth.lerp(run, 0.34F, 0.75F) * Mth.cos(turn * 2 + Mth.lerp(run, 0.5F, 1.6F)), 0);
		p.hips.rotationYXZ(Mth.lerp(run, 0.11F, 0.18F) * Mth.cos(turn), Mth.lerp(run, 0.03F, 0.16F), 0.035F * Mth.sin(turn));
		p.chest.rotationYXZ(-Mth.lerp(run, 0.22F, 0.40F) * Mth.cos(turn), Mth.lerp(run, 0.03F, 0.14F), -0.03F * Mth.sin(turn));
		for (int i = 0; i < 2; i++) {
			float k = Mth.frac(cycle + i * 0.5F), z, y = 0;
			if (k < stance) z = half - 2 * half * k / stance;
			else {
				float a = (k - stance) / (1 - stance);
				z = -half + 2 * half * soft(a);
				y = Mth.lerp(run, 1.5F, 4.2F) * Mth.sin(Mth.PI * (float) Math.pow(a, Mth.lerp(run, 1, 0.8F)));
			}
			p.foot(i, Mth.lerp(run, 1.75F, 1.5F), y, z + 0.5F * run, 0.04F);
			// the arm goes with the other leg
			float swing = -Mth.cos(turn + i * Mth.PI + 0.35F);
			p.arm(i, 0.06F + Mth.lerp(run, 0.36F, 0.72F) * swing, 0.07F, Mth.lerp(run, 0.34F + 0.20F * swing, 1.62F + 0.25F * swing), Mth.lerp(run, 0.3F, 0.5F));
		}
	}

	/** Blocks that two steps take. @param pace blocks per tick */
	public static float length(float pace) {
		return Mth.lerp(soft(pace, 0.13F, 0.19F), 0.86F + 2.4F * pace, 1.95F);
	}

	// ---- with his hands --------------------------------------------------------------------------------------------------------------

	private static void act(Pose p, Gesture g, float t, float n, PersonState s) {
		Quaternionf q = new Quaternionf();
		switch (g) {
			case WAVE -> {
				p.hand(0, -9.2F + 1.7F * Mth.sin(n * 0.52F), 29.5F, 2.2F, -1, -0.6F, 0);
				p.chest.rotateZ(0.05F);
				p.head.rotationZ(0.08F);
			}
			case SALUTE -> {
				p.root.set(0, 0, 0);
				p.hips.identity();
				p.chest.rotationX(-0.05F);
				p.feet(1.9F, 0, 0, 0.1F);
				p.hand(0, p.atHead(-3.6F, 29.6F, 4.0F), new Vector3f(-1, -0.15F, 0.25F)).arm(1, 0, 0.03F, 0.06F, 0);
			}
			case POINT -> {
				Vector3f to = aim(p, s, new Vector3f(-4, 23, 30)), from = new Vector3f(-p.wide, Pose.SHOULDER, 0);
				float k = soft(n, 0, 7) + 0.05F * Mth.sin(n * 0.25F);
				p.hand(0, to.sub(from).normalize(6 + 3.6F * k).add(from), new Vector3f(-0.7F, -1, 0));
				p.chest.rotateY(0.10F);
			}
			case SHRUG -> {
				float k = Mth.sin(Mth.PI * Math.min(1, n / g.ticks));
				p.shrug[0] = p.shrug[1] = 1.1F * k;
				p.hands(-7.4F, 16.2F + 1.6F * k, 4.6F, -0.5F, -1, -0.5F);
				p.head.rotationZ(0.16F * k);
			}
			case NOD -> p.head.rotationX(0.26F * Math.max(0, Mth.sin(n * 0.5F)));
			case SHAKE -> p.head.rotationYXZ(0.40F * Mth.sin(n * 0.46F), 0.06F, 0);
			case LAUGH -> {
				float ha = Mth.sin(n * 0.95F);
				p.chest.rotateX(0.05F + 0.09F * ha);
				p.head.rotationYXZ(0, -0.22F + 0.10F * Mth.sin(n * 0.95F + 1), 0.07F);
				p.shrug[0] = p.shrug[1] = 0.35F + 0.35F * ha;
				p.hand(0, p.atHips(-1.0F, 17.2F, 3.4F), new Vector3f(-1, -0.2F, 0.2F));
			}
			case FACEPALM -> {
				p.head.rotationYXZ(0, 0.46F, 0.05F);
				p.chest.rotateX(0.08F);
				p.hand(0, p.atHead(-0.4F, 29.2F, 5.0F), new Vector3f(-0.7F, -1, 0.5F));
			}
			case CLAP -> {
				float open = 0.9F + 2.0F * Math.max(0, Mth.sin(n * 0.62F));
				p.hands(-open, 20.2F, 6.0F, -0.7F, -1, 0);
			}
			case THUMB -> p.hand(0, -4.6F, 21.4F, 7.6F, -0.4F, -1, -0.2F);
			case WATCH -> {
				p.head.rotationYXZ(0.22F, 0.46F, 0);
				p.hand(1, 1.2F, 20.2F, 5.6F, -0.9F, -0.8F, 0).hand(0, 0.6F, 21.0F, 6.3F, -1, -0.8F, 0.1F);
			}
			case CROSSED -> {
				p.hand(0, 0.9F, 18.5F, 3.9F, -0.7F, -1, -0.1F).hand(1, 0.4F, 19.9F, 4.4F, -0.7F, -1, -0.1F);
				p.chest.rotateX(-0.03F);
			}
			case HIPS -> p.hand(0, p.atHips(-4.5F, 14.2F, 1.0F), new Vector3f(-1, 0.1F, -0.35F)).hand(1, p.atHips(4.5F, 14.2F, 1.0F), new Vector3f(1, 0.1F, -0.35F));
			case BEHIND -> {
				p.chest.rotateX(-0.05F);
				p.hand(0, p.atHips(-0.6F, 14.6F, -3.0F), new Vector3f(-1, 0, -0.3F)).hand(1, p.atHips(0.8F, 15.4F, -3.2F), new Vector3f(1, 0, -0.3F));
			}
			case SIT, SIT_BACK, SLUMP, LEAN_TABLE, CARDS, EAT, WRITE -> sit(p, g, t, s);
			case SLEEP, FALLEN, PRONE, WOUNDED, GONE, STRETCHER, COVERED, FLOOR, PRESS, CRADLE, FLY, YOKE -> low(p, g, t, n, s);
			case HURT -> {
				p.chest.rotateX(0.24F).rotateZ(0.06F);
				p.head.rotationX(0.10F);
				p.hand(0, p.atHips(1.0F, 16.8F, 3.2F), new Vector3f(-1, -0.2F, 0.2F)).arm(1, 0.05F, 0.10F, 0.3F, 0.3F);
			}
			case SCREAM -> {
				float shake = Mth.sin(t * 1.9F) * 0.02F;
				p.hips.rotateX(-0.05F);
				p.chest.rotationYXZ(shake, -0.16F, 0);
				p.head.rotationYXZ(-shake, -0.42F, 0);
				p.hand(0, -7.6F, 16.4F, 3.4F, -1, -0.2F, -0.8F).hand(1, -7.6F, 16.4F, 3.4F, -1, -0.2F, -0.8F);
				p.shrug[0] = p.shrug[1] = 0.7F;
			}
			case REACH -> {
				Vector3f to = aim(p, s, new Vector3f(-3, 24, 30)), from = new Vector3f(-p.wide, Pose.SHOULDER, 0);
				p.hand(0, to.sub(from).normalize(9.4F).add(from), new Vector3f(-0.6F, -1, 0));
				p.chest.rotateX(0.12F).rotateY(0.14F);
			}
			case TOAST -> {
				float up = soft(n, 0, 12);
				p.hand(0, new Vector3f(-3.2F, 19.0F, 6.0F).lerp(new Vector3f(-4.4F, 26.0F, 8.0F), up), new Vector3f(-0.9F, -1, 0));
				p.head.rotationX(-0.06F * up);
			}
			case CALL -> {
				// both hands around the mouth
				p.hand(0, p.atHead(-2.2F, 25.4F, 5.2F), new Vector3f(-1, -0.6F, 0.2F)).hand(1, p.atHead(2.2F, 25.4F, 5.2F), new Vector3f(1, -0.6F, 0.2F));
				p.head.rotationX(-0.12F);
				p.chest.rotateX(-0.04F);
			}
			case EAT_RUNNING -> {
				p.hand(0, p.atHead(-0.5F, 24.9F, 5.9F), new Vector3f(-1, -0.7F, 0));
				p.head.rotationX(0.04F);
			}
			case LIFT -> {
				// both arms up: here I am
				float a = Mth.sin(t * 0.34F);
				p.hand(0, -7.0F - 1.8F * a, 31.0F, 1.0F, -1, -0.3F, 0).hand(1, -7.0F + 1.8F * a, 31.0F, 1.0F, -1, -0.3F, 0);
			}
			case LEAN -> {
				p.hips.rotationX(0.20F);
				p.root.add(0, 0, -1.6F);
				p.feet(2.3F, 0, -1.0F, 0.15F);
				p.chest.rotationX(0.34F);
				p.hands(-5.4F, 13.6F, 7.0F, -1, 0, -0.3F);
				p.head.rotationX(-0.20F);
			}
			case TYPE -> {
				p.chest.rotateX(0.06F);
				p.hand(0, -2.6F, 18.3F + 0.35F * Mth.sin(t * 0.8F + s.id), 6.6F, -0.6F, -1, -0.2F).hand(1, -2.6F, 18.3F + 0.35F * Mth.sin(t * 0.93F + 2), 6.6F, -0.6F, -1, -0.2F);
				p.head.rotationX(0.16F);
			}
			case WRENCH -> {
				float a = t * 0.3F;
				p.hand(0, -2.6F + 0.9F * Mth.cos(a), 25.6F + 1.2F * Mth.sin(a), 6.4F, -1, -0.8F, 0).hand(1, -2.2F, 24.2F, 6.8F, -1, -0.8F, 0);
				p.chest.rotateX(-0.06F);
				p.head.rotationX(-0.26F);
			}
			case DRINK -> {
				float sip = Mth.clamp(Mth.sin(t * 0.035F + s.id) * 6 - 5, 0, 1);
				p.head.rotationX(-0.20F * sip);
				Vector3f mouth = p.atHead(-0.6F, 25.0F, 6.2F);
				p.hand(0, new Vector3f(-3.0F, 19.2F, 5.4F).lerp(mouth, sip), new Vector3f(-1, -0.9F, 0));
			}
			case HOLD -> {
				p.hand(0, -2.6F, 18.2F, 5.4F, -0.9F, -0.8F, -0.2F).hand(1, -2.4F, 18.2F, 5.4F, -0.9F, -0.8F, -0.2F);
				p.head.rotationX(0.28F);
			}
			case RADIO -> {
				p.head.rotationYXZ(-0.08F, 0.05F, 0.07F);
				p.hand(1, p.atHead(4.6F, 27.6F, 1.2F), new Vector3f(1, -0.5F, 0.6F));
			}
			case GIVE -> {
				Vector3f to = aim(p, s, new Vector3f(-2.4F, 20.4F, 10)), from = new Vector3f(-p.wide, Pose.SHOULDER, 0);
				Vector3f way = to.sub(from);
				p.hand(0, way.normalize(Math.min(way.length(), 8.9F)).add(from), new Vector3f(-0.5F, -1, 0));
				p.chest.rotateX(0.05F).rotateY(0.10F);
			}
			case TAKE -> {
				Vector3f to = aim(p, s, new Vector3f(-2.4F, 20.4F, 10)), from = new Vector3f(-p.wide, Pose.SHOULDER, 0);
				Vector3f way = to.sub(from);
				p.hand(0, way.normalize(Math.min(way.length(), 8.9F)).add(from), new Vector3f(-0.5F, -1, 0));
				p.head.rotationX(0.10F);
			}
			case HOLD_UP -> {
				// he looks at what he has in his hand
				p.head.rotationYXZ(-0.16F, 0.26F, 0);
				p.hand(0, -2.0F, 20.2F, 6.2F, -0.8F, -1, 0);
			}
			case KNEEL -> {
				p.root.set(0, -5.1F, -0.8F);
				p.hips.rotationX(0.05F);
				p.foot(Pose.RIGHT, 2.2F, 0, 3.6F, 0.15F);
				p.leg[1].rotationX(0.10F);
				p.knee[1] = 1.52F;
				p.chest.rotationX(0.20F);
				p.hand(0, -2.6F, 17.6F + 0.8F * Mth.sin(t * 0.3F), 6.4F, -0.8F, -1, 0).hand(1, -2.4F, 16.8F, 5.4F, -0.8F, -1, 0);
				p.head.rotationX(0.16F);
			}
			case HUG -> {
				float k = soft(n, 0, 12), sway = 0.02F * Mth.sin(t * 0.07F);
				p.root.add(0, 0, 0.8F * k);
				p.hips.rotateX(0.10F * k);
				p.feet(2.2F, 0, -0.4F, 0.1F);
				p.chest.rotateX(0.10F * k).rotateZ(sway);
				// around somebody who stands in front of him: one arm above, one below
				p.hand(0, new Vector3f(-6.5F, 20, 5).lerp(new Vector3f(2.2F, 22.2F, 8.4F), k), new Vector3f(-1, -0.15F, 0.1F)).hand(1, new Vector3f(6.5F, 19, 5).lerp(new Vector3f(-1.6F, 18.4F, 8.4F), k), new Vector3f(1, -0.5F, 0.1F));
				p.head.rotationYXZ(-0.42F * k, 0.16F * k, 0.16F * k);
			}
			case PAT -> {
				Vector3f to = aim(p, s, new Vector3f(-4, 22, 9)), from = new Vector3f(-p.wide, Pose.SHOULDER, 0), way = to.sub(from);
				p.hand(0, way.normalize(Math.min(way.length(), 9.3F)).add(from).add(0, 0.9F * Math.max(0, Mth.sin(n * 0.5F)) * (n < 22 ? 1 : 0), 0), new Vector3f(-0.6F, -1, 0));
				p.chest.rotateX(0.05F).rotateY(0.12F);
			}
			case THINK -> {
				p.head.rotationYXZ(0.10F, 0.14F, -0.06F);
				p.hand(0, p.atHead(-0.9F, 23.6F, 4.9F), new Vector3f(-0.6F, -1, 0.3F)).hand(1, 1.8F, 18.6F, 4.0F, -1, -0.5F, 0);
			}
			case SHY -> {
				p.head.rotationYXZ(0.12F, 0.20F, 0.12F);
				p.hand(0, p.atHead(-2.0F, 25.6F, -4.6F), new Vector3f(-1, 0.35F, 0.55F));
			}
			case GASP -> {
				float k = soft(n, 0, 5);
				p.chest.rotateX(-0.08F * k);
				p.head.rotationX(-0.06F * k);
				p.hand(0, p.atHead(-0.7F, 25.0F, 5.0F), new Vector3f(-0.8F, -1, 0.3F)).hand(1, p.atHead(0.9F, 24.6F, 5.3F), new Vector3f(0.8F, -1, 0.3F));
			}
			case GRIEF -> {
				p.chest.rotateX(0.22F);
				p.head.rotationYXZ(0, 0.55F, 0);
				p.hand(0, p.atHead(-2.9F, 30.4F, 3.6F), new Vector3f(-1, -0.5F, 0.5F)).hand(1, p.atHead(2.9F, 30.4F, 3.6F), new Vector3f(1, -0.5F, 0.5F));
				p.root.y -= 0.4F;
			}
			case WIPE -> {
				float a = Mth.sin(n * 0.35F);
				p.head.rotationX(0.20F);
				p.hand(0, p.atHead(-1.9F + 0.6F * a, 27.0F, 4.9F), new Vector3f(-1, -0.8F, 0.3F));
			}
			case DUCK -> {
				float k = soft(n, 0, 5), shake = Mth.sin(t * 1.7F) * 0.02F;
				p.root.add(0, -4.6F * k, -1.0F * k);
				p.hips.rotateX(0.35F * k);
				p.feet(2.6F, 0, 0.6F, 0.3F);
				p.chest.rotateX(0.55F * k).rotateZ(shake);
				p.head.rotationX(0.40F * k);
				p.hand(0, p.atHead(-2.0F, 32.0F, -2.0F), new Vector3f(-1, 0.1F, 0.9F)).hand(1, p.atHead(2.0F, 32.0F, -2.0F), new Vector3f(1, 0.1F, 0.9F));
			}
			case LOOK_OUT -> {
				p.head.rotationX(-0.12F);
				p.hand(0, p.atHead(-2.6F, 30.0F, 5.0F), new Vector3f(-1, -0.2F, 0.3F));
			}
			case HELMET -> p.hand(1, 7.0F, 16.6F, 1.6F, -1, 0, -0.5F);
			case BECKON -> {
				float a = Math.max(0, Mth.sin(n * 0.42F));
				p.hand(0, -3.2F - 2.6F * (1 - a), 21.5F + 3.0F * a, 8.2F - 4.4F * a, -0.6F, -1, 0);
				p.chest.rotateY(0.10F);
			}
			case HURRY -> {
				float a = Mth.sin(n * 0.6F);
				p.hand(0, -8.6F, 23.4F + 0.5F * a, 3.8F + 2.2F * a, -0.4F, -1, -0.3F);
				p.chest.rotateY(-0.16F);
			}
			case FIST -> {
				float k = soft(n, 0, 6);
				p.hand(0, -3.8F, 24.2F + 0.5F * Mth.sin(n * 0.8F) * k, 5.2F, -0.7F, -1, 0.2F);
				p.chest.rotateX(-0.04F);
			}
			case CARRY -> p.hands(-3.4F, 16.6F, 6.6F, -0.8F, -0.8F, -0.4F);
			case BOW -> {
				p.chest.rotateX(0.16F);
				p.head.rotationX(0.50F);
				p.arms(0.02F, 0.03F, 0.12F, 0.2F);
			}
			case CLIMB -> {
				float a = t * 0.28F;
				for (int i = 0; i < 2; i++) {
					float up = Mth.sin(a + i * Mth.PI);
					p.hand(i, -3.4F, 25.5F + 2.2F * up, 5.6F, -1, -0.6F, 0);
					p.foot(i, 2.2F, 1.8F - 1.8F * up, 3.4F, 0.25F);
				}
			}
			default -> { }
		}
	}

	/** On the ground, in a bed or in an aircraft: nothing of how he stands is left. */
	private static void low(Pose p, Gesture g, float t, float n, PersonState s) {
		float id = Mth.frac(s.id * 0.618F) - 0.5F, slow = Mth.sin(t * 0.045F + s.id), gasp = Mth.sin(t * 0.16F + s.id);
		p.root.set(0, 0, 0);
		p.hips.identity();
		p.chest.identity();
		p.head.identity();
		p.shrug[0] = p.shrug[1] = 0;
		for (int i = 0; i < 2; i++) {
			p.leg[i].identity();
			p.knee[i] = 0;
			p.longer[i] = 0;
		}
		switch (g) {
			case SLEEP -> {
				// on his back, a little turned to one side, one hand on his chest
				p.root.set(0, 2.1F - Pose.HIP, 0);
				p.hips.rotationX(-Mth.HALF_PI).rotateY(0.10F);
				p.chest.rotationYXZ(0.06F, 0.05F + 0.014F * slow, 0);
				p.head.rotationYXZ(0.42F, 0.16F, 0.08F);
				p.hand(0, -0.8F, 19.4F + 0.15F * slow, 2.9F + 0.25F * slow, -1, -0.3F, 0.1F).arm(1, -0.05F, 0.16F, 0.25F, 0.4F);
				p.leg[0].rotationZYX(-0.06F, 0, 0);
				p.leg[1].rotationZYX(0.12F, 0.35F, -0.18F);
				p.knee[1] = 0.36F;
			}
			case FALLEN -> {
				p.root.set(0, 2.1F - Pose.HIP, 0);
				p.hips.rotationX(-Mth.HALF_PI).rotateY(0.16F * id);
				p.chest.rotationYXZ(0.14F * id, -0.05F, 0.10F);
				p.head.rotationYXZ(0.75F * (id < 0 ? -1 : 1), 0.02F, 0.10F);
				p.arm(0, -0.06F, 1.15F + 0.5F * id, 0.55F, -0.3F).arm(1, 0.10F, 0.42F - 0.3F * id, 0.30F, 0.9F);
				p.leg[0].rotationZYX(-0.20F, 0.1F, -0.05F);
				p.leg[1].rotationZYX(0.26F, 0.5F, -0.42F);
				p.knee[1] = 0.95F;
			}
			case PRONE -> {
				p.root.set(0, 2.0F - Pose.HIP, 0);
				p.hips.rotationX(Mth.HALF_PI);
				p.chest.rotationYXZ(0.05F, -0.04F, -0.05F);
				p.head.rotationYXZ(1.25F * (id < 0 ? -1 : 1), -0.05F, 0);
				// the arm before his face lies along his side
				int up = id < 0 ? 1 : 0;
				p.arm(up, -0.02F, 2.35F + 0.4F * id, 0.5F, 0).arm(1 - up, -0.05F, 0.35F, 0.25F, 0);
				p.leg[0].rotationZYX(-0.12F, 0, 0);
				p.leg[1].rotationZYX(0.30F, 0.6F, -0.05F);
				p.knee[1] = 0.55F;
			}
			case WOUNDED -> {
				// he tries to raise his head, and breathes hard
				p.root.set(0, 2.1F - Pose.HIP, 0);
				p.hips.rotationX(-Mth.HALF_PI + 0.05F).rotateY(0.08F);
				p.chest.rotationYXZ(0.05F, 0.20F + 0.035F * gasp, 0.03F);
				p.head.rotationYXZ(0.06F * slow, 0.34F + 0.05F * gasp, 0.05F);
				p.hand(0, p.atHips(-1.2F, 15.6F, 3.1F + 0.3F * gasp), new Vector3f(-1, 0, 0.2F)).arm(1, -0.08F, 0.50F, 0.65F, 0.2F);
				p.leg[0].rotationZYX(-0.08F, 0.1F, -0.55F);
				p.knee[0] = 1.0F + 0.05F * slow;
				p.leg[1].rotationZYX(0.14F, 0.2F, -0.06F);
				p.knee[1] = 0.12F;
			}
			case GONE -> {
				// nothing holds his head any more, and his hand slides down to the ground
				p.root.set(0, 2.1F - Pose.HIP, 0);
				p.hips.rotationX(-Mth.HALF_PI + 0.05F).rotateY(0.08F);
				p.chest.rotationYXZ(0.06F, -0.03F, 0.03F);
				p.head.rotationYXZ(0.40F, 0.10F, 0.16F);
				p.arm(0, -0.10F, 0.62F, 0.45F, 0.5F).arm(1, -0.08F, 0.50F, 0.65F, 0.2F);
				p.leg[0].rotationZYX(-0.10F, 0.35F, -0.45F);
				p.knee[0] = 0.85F;
				p.leg[1].rotationZYX(0.14F, 0.3F, -0.04F);
				p.knee[1] = 0.08F;
			}
			case STRETCHER -> {
				p.root.set(0, 13.6F - Pose.HIP, 0);
				p.hips.rotationX(-Mth.HALF_PI);
				p.chest.rotationYXZ(0, 0.06F + 0.02F * gasp, 0);
				p.head.rotationYXZ(0.25F * slow, 0.22F, 0);
				p.hand(0, p.atHips(-1.5F, 16.6F, 2.9F), new Vector3f(-1, 0, 0.1F)).arm(1, 0.02F, 0.05F, 0.1F, 0);
				p.leg[0].rotationZ(-0.03F);
				p.leg[1].rotationZ(0.03F);
			}
			case COVERED -> {
				p.root.set(0, 2.1F - Pose.HIP, 0);
				p.hips.rotationX(-Mth.HALF_PI);
				p.leg[0].rotationZYX(-0.10F, -0.3F, 0);
				p.leg[1].rotationZYX(0.10F, 0.3F, 0);
			}
			case FLOOR -> {
				// with the back to a wall, the knees drawn up, the arms on them
				p.root.set(0, 2.4F - Pose.HIP, 0);
				p.hips.rotationX(-0.16F);
				p.foot(0, 2.3F, 0, 7.6F, 0.22F).foot(1, 2.6F, 0, 8.6F, 0.28F);
				p.chest.rotationYXZ(0.05F * slow, 0.30F + 0.02F * slow, 0);
				p.head.rotationX(0.42F);
				p.hand(0, p.atHips(-2.0F, 17.6F, 8.2F), new Vector3f(-1, -0.1F, 0)).hand(1, p.atHips(1.8F, 17.0F, 8.8F), new Vector3f(1, -0.1F, 0));
			}
			case PRESS, CRADLE -> {
				// on both knees beside somebody
				p.root.set(0, -5.9F, -1.2F);
				p.hips.rotationX(g == Gesture.PRESS ? 0.34F : 0.16F);
				p.leg[0].rotationZYX(-0.12F, 0, g == Gesture.PRESS ? -0.50F : -0.30F);
				p.leg[1].rotationZYX(0.12F, 0, g == Gesture.PRESS ? -0.50F : -0.30F);
				p.knee[0] = p.knee[1] = g == Gesture.PRESS ? 1.70F : 1.66F;
				if (g == Gesture.PRESS) {
					// with his whole weight, again and again
					float push = 0.5F + 0.5F * Mth.sin(t * 0.38F);
					p.chest.rotationX(0.42F + 0.07F * push);
					p.head.rotationX(0.10F);
					Vector3f to = s.aim == null ? new Vector3f(-0.4F, 11.4F - 0.5F * push, 9.6F) : p.atFloor(s.aim).add(0, -0.5F * push, 0);
					p.hand(0, new Vector3f(to).add(-0.7F, 0, 0), new Vector3f(-1, 0.1F, -0.3F)).hand(1, new Vector3f(to).add(0.7F, 0.3F, 0), new Vector3f(1, 0.1F, -0.3F));
				} else {
					float rock = Mth.sin(t * 0.055F);
					p.chest.rotationYXZ(0, 0.36F + 0.035F * rock, 0.05F);
					p.head.rotationYXZ(-0.22F, 0.52F, 0.10F);
					p.hand(0, -1.0F, 14.4F, 7.2F, -1, -0.4F, 0).hand(1, -2.6F, 13.2F, 5.8F, -1, -0.4F, 0);
				}
			}
			case FLY -> {
				// the seat leans back, the legs go far to the front
				p.root.set(0, -1.1F, 0.4F);
				p.hips.rotationX(-0.16F);
				p.leg[0].rotationZYX(-0.09F, 0, -1.30F);
				p.leg[1].rotationZYX(0.09F, 0, -1.30F);
				p.knee[0] = 0.72F;
				p.knee[1] = 0.66F;
				p.chest.rotationYXZ(0.02F * slow, 0.15F, 0);
				p.head.rotationX(0.02F);
				p.hand(0, p.atHips(-3.6F, 18.2F + 0.12F * gasp, 6.2F), new Vector3f(-1, -0.5F, -0.4F)).hand(1, p.atHips(4.6F, 17.6F, 5.6F), new Vector3f(1, -0.5F, -0.4F));
			}
			case YOKE -> {
				p.hips.rotationX(-0.08F);
				p.leg[0].rotationZYX(-0.10F, 0, -1.34F);
				p.leg[1].rotationZYX(0.10F, 0, -1.34F);
				p.knee[0] = p.knee[1] = 1.0F;
				p.chest.rotationYXZ(0.02F * slow, 0.10F, 0);
				p.hand(0, p.atHips(-2.5F, 19.6F + 0.1F * gasp, 7.4F), new Vector3f(-1, -0.6F, -0.2F)).hand(1, p.atHips(2.5F, 19.6F + 0.1F * slow, 7.4F), new Vector3f(1, -0.6F, -0.2F));
			}
			default -> { }
		}
	}

	private static void sit(Pose p, Gesture g, float t, PersonState s) {
		float id = s.id % 5 - 2, slow = Mth.sin(t * 0.023F + s.id);
		p.root.set(0, 0, 0);
		p.hips.rotationX(g == Gesture.SIT_BACK ? -0.14F : 0.04F);
		p.longer[0] = p.longer[1] = 2.1F;
		// the floor is a little above the place where somebody would stand
		p.foot(0, 2.3F + 0.1F * id, 1.4F, 6.3F + 0.5F * id, 0.18F).foot(1, 2.3F, 1.4F, 6.6F - 0.6F * id, 0.18F);
		switch (g) {
			case SIT_BACK -> {
				p.chest.rotationYXZ(0.06F * slow, -0.10F, 0.03F);
				p.head.rotationX(0.16F);
				p.hand(0, p.atHips(-3.0F, 14.3F, 3.2F), new Vector3f(-1, 0.1F, -0.3F)).hand(1, p.atHips(4.6F, 15.0F, 2.0F), new Vector3f(1, 0, -0.5F));
			}
			case SLUMP -> {
				p.chest.rotationX(0.52F);
				p.head.rotationX(0.34F);
				p.hand(0, p.atHips(-1.6F, 14.6F, 7.2F), new Vector3f(-1, 0.2F, 0)).hand(1, p.atHips(1.4F, 14.2F, 7.6F), new Vector3f(1, 0.2F, 0));
			}
			case LEAN_TABLE -> {
				p.chest.rotationYXZ(0.05F * slow, 0.20F, 0);
				p.head.rotationX(-0.10F);
				p.hand(0, p.atHips(-1.2F, 19.6F, 7.4F), new Vector3f(-1, -0.3F, 0)).hand(1, p.atHips(1.4F, 19.4F, 8.0F), new Vector3f(1, -0.3F, 0));
			}
			case CARDS -> {
				p.chest.rotationX(0.12F);
				p.head.rotationX(0.20F);
				float play = Mth.clamp(Mth.sin(t * 0.045F + s.id) * 5 - 4, 0, 1);
				p.hand(1, 0.9F, 21.4F, 5.8F, -0.9F, -0.8F, 0).hand(0, -1.0F - 0.8F * play, 21.0F - 1.4F * play, 5.6F + 2.8F * play, -0.9F, -0.8F, 0);
			}
			case EAT -> {
				float a = Mth.clamp(Mth.sin(t * 0.06F + s.id) * 3 - 1.6F, 0, 1);
				p.chest.rotationX(0.20F);
				p.head.rotationX(0.16F);
				p.hand(0, p.atHips(-1.6F, 19.8F, 7.2F).lerp(p.atHead(-0.5F, 24.8F, 5.6F), soft(a)), new Vector3f(-1, -0.4F, 0)).hand(1, p.atHips(3.4F, 19.4F, 6.8F), new Vector3f(1, -0.3F, 0));
			}
			case WRITE -> {
				p.chest.rotationX(0.30F);
				p.head.rotationYXZ(-0.10F, 0.30F, 0.05F);
				p.hand(0, p.atHips(-1.8F + 0.9F * Mth.sin(t * 0.05F), 19.3F, 7.6F + 0.15F * Mth.sin(t * 0.9F)), new Vector3f(-1, -0.2F, 0)).hand(1, p.atHips(3.2F, 19.3F, 7.0F), new Vector3f(1, -0.2F, 0));
			}
			default -> {
				p.chest.rotationYXZ(0.04F * slow, 0.06F, 0);
				p.hand(0, p.atHips(-2.6F, 14.5F, 4.8F + 0.2F * slow), new Vector3f(-1, 0.1F, -0.2F)).hand(1, p.atHips(2.6F, 14.5F, 4.4F), new Vector3f(1, 0.1F, -0.2F));
			}
		}
	}

	/** Where the hand has to go that reaches for something, or a usual place. */
	private static Vector3f aim(Pose p, PersonState s, Vector3f otherwise) {
		return s.aim == null ? otherwise : p.atFloor(s.aim);
	}

	// ---- while he speaks ------------------------------------------------------------------------------------------------------------

	/** Places for the hands of somebody who explains something: right hand, left hand; 0 in the last place leaves the hand where it is. */
	private static final float[][] WORDS = {
			{-4.2F, 19.2F, 6.6F, 1, 0, 0, 0, 0}, {-4.6F, 18.6F, 6.0F, 1, -4.6F, 18.4F, 5.8F, 1}, {-1.4F, 20.8F, 4.6F, 1, 0, 0, 0, 0}, {-6.6F, 18.2F, 6.0F, 1, 0, 0, 0, 0},
			{0, 0, 0, 0, 0, 0, 0, 0}, {-2.6F, 19.8F, 6.6F, 1, -2.8F, 19.0F, 6.2F, 1}, {0, 0, 0, 0, -4.4F, 18.8F, 6.2F, 1}, {-5.4F, 20.6F, 7.0F, 1, 0, 0, 0, 0}};

	private static void talk(Pose p, PersonState s, float t) {
		// a new place about every second, sooner when somebody is lively
		float pace = t / Mth.lerp(s.lively, 34, 19) + s.id * 0.37F, at = Mth.frac(pace), k = soft(at, 0, 0.45F);
		int i = Mth.floor(pace);
		float[] a = WORDS[pick(i, s.id)], b = WORDS[pick(i + 1, s.id)];
		float beat = s.voice * 0.9F * Mth.sin(t * 0.55F);
		for (int side = 0; side < 2; side++) {
			if (side == 0 ? s.busyRight : s.busyLeft) continue;
			int o = side * 4;
			float on = Mth.lerp(k, a[o + 3], b[o + 3]) * s.talk * s.lively;
			if (on <= 0.01F) continue;
			// a hand that comes from nowhere comes from its side
			float[] f = a[o + 3] == 0 ? b : a, g = b[o + 3] == 0 ? a : b;
			Pose q = new Pose().set(p);
			q.hand(side, Mth.lerp(k, f[o], g[o]), Mth.lerp(k, f[o + 1], g[o + 1]) + beat * 0.6F, Mth.lerp(k, f[o + 2], g[o + 2]) + beat * 0.3F, -0.6F, -1, -0.25F);
			p.mixArm(q, side, on);
		}
		float slow = Mth.sin(t * 0.13F + s.id);
		p.head.rotateX(s.talk * (0.05F * s.voice * Mth.sin(t * 0.42F) - 0.02F)).rotateZ(s.talk * 0.035F * slow);
		p.chest.rotateY(s.talk * s.lively * 0.045F * slow);
	}

	private static int pick(int n, int id) {
		return Math.floorMod((n * 7349 ^ id * 911) >> 2, WORDS.length);
	}

	private static void breathe(Pose p, PersonState s, float t) {
		// what is heard of the one whom the player plays is seen as well
		float own = Breath.lungs(s.id, t - (float) Math.floor(t));
		float b = own >= 0 ? (own * 2 - 1) * (1.5F + 1.6F * s.breath) : Mth.sin(t * (0.085F + 0.05F * s.breath) + s.id) * (1 + 1.6F * s.breath);
		p.chest.rotateX(b * 0.011F);
		p.shrug[0] += b * 0.10F;
		p.shrug[1] += b * 0.10F;
		p.head.rotateX(-b * 0.008F).rotateZ(Mth.sin(t * 0.031F + s.id * 1.7F) * 0.022F);
	}
}
