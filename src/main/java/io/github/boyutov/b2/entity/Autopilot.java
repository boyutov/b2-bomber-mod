package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.world.Land;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/**
 * Flies an aircraft of the story: along a line, beside somebody or after somebody. It goes exactly where the script wants it, but banks and
 * climbs as the laws of physics would have it. Metres and seconds; 20 steps a second.
 */
public final class Autopilot {
	private enum Task { STAND, LINE, FORM, HUNT }

	private static final double DT = 0.05, G = 9.81;
	/** Blocks between two points of a line that has been worked out. */
	private static final double FINE = 2;

	private final B2Entity me;
	private Task task = Task.STAND;
	private Vec3 at = Vec3.ZERO, speed = Vec3.ZERO, push = Vec3.ZERO;
	/** Quickest and slowest flight, and the hardest turn, m/s and m/s2. */
	private double fastest = 118, slowest = 26, hardest = 46;

	// ---- along a line
	private final List<Vec3> line = new ArrayList<>();
	private double[] pace = {};
	private double gone, going, eager = 9;
	/** Height of the ground on which the wheels roll, or far below when there is none. */
	private double floor = -1e9;

	// ---- beside somebody
	private B2Entity leader;
	private Vec3 slot = Vec3.ZERO;
	private Vec3 ahead = new Vec3(0, 0, 1);

	// ---- after somebody
	private B2Entity prey;
	private int burst, rest = 60;

	// ---- for show
	private double rolled, rollLeft, rollRate;
	private double rocking;

	Autopilot(B2Entity me) {
		this.me = me;
	}

	// ---- what the script asks for --------------------------------------------------------------------------------------------

	/** Stays where it is, on its wheels. */
	public void stand() {
		task = Task.STAND;
		speed = push = Vec3.ZERO;
	}

	/**
	 * A line through the given points, from where the aircraft is now.
	 *
	 * @param eager how quickly it gets faster or slower, m/s2
	 * @param paces speed at each point; the last one also holds beyond the end, 0 means that it stops there
	 */
	public void fly(double eager, List<Vec3> points, double... paces) {
		here();
		List<Vec3> all = new ArrayList<>();
		List<Double> speeds = new ArrayList<>();
		all.add(at);
		// from a standing start as quickly as it can
		speeds.add(Math.max(speed.length(), paces[0]));
		// it cannot turn on the spot: first a little further in the direction in which it flies
		if (speed.length() > 12 && points.getFirst().distanceTo(at) > speed.length() * 1.6) {
			all.add(at.add(speed.scale(0.8)));
			speeds.add(speed.length());
		}
		for (int i = 0; i < points.size(); i++) {
			if (i == 0 && points.get(i).distanceTo(at) < 0.5) continue;
			all.add(points.get(i));
			speeds.add(paces[Math.min(i, paces.length - 1)]);
		}
		this.eager = eager;
		going = speed.length();
		gone = 0;
		line.clear();
		List<Double> along = new ArrayList<>();
		int n = all.size();
		for (int i = 0; i + 1 < n; i++) {
			Vec3 a = all.get(Math.max(0, i - 1)), b = all.get(i), c = all.get(i + 1), d = all.get(Math.min(n - 1, i + 2));
			int steps = Math.max(1, (int) Math.ceil(b.distanceTo(c) / FINE));
			for (int j = 0; j < steps; j++) {
				double t = (double) j / steps;
				line.add(between(a, b, c, d, t));
				along.add(Mth.lerp(t, speeds.get(i), speeds.get(i + 1)));
			}
		}
		line.add(all.getLast());
		along.add(speeds.getLast());
		pace = along.stream().mapToDouble(v -> v).toArray();
		task = Task.LINE;
	}

	/** It arrives later than it would have: as far as a point of its line it flies more slowly from now on. @param there whether it has passed that point */
	public void late(double seconds, Predicate<Vec3> there) {
		int from = Math.min((int) gone, line.size() - 1), to = from;
		double left = 0;
		for (; to + 1 < line.size() && !there.test(line.get(to)); to++) left += line.get(to).distanceTo(line.get(to + 1)) / Math.max(1, pace[to]);
		for (int i = from; i < to; i++) pace[i] = Math.max(slowest, pace[i] * left / (left + seconds));
	}

	/** A smooth curve through b and c that knows where it came from and where it goes on; the points may be unevenly far apart. */
	private static Vec3 between(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double t) {
		double t0 = 0, t1 = t0 + root(a, b), t2 = t1 + root(b, c), t3 = t2 + root(c, d), at = Mth.lerp(t, t1, t2);
		Vec3 p1 = mix(a, b, t0, t1, at), p2 = mix(b, c, t1, t2, at), p3 = mix(c, d, t2, t3, at);
		return mix(mix(p1, p2, t0, t2, at), mix(p2, p3, t1, t3, at), t1, t2, at);
	}

	private static double root(Vec3 a, Vec3 b) {
		return Math.max(1e-3, Math.sqrt(a.distanceTo(b)));
	}

	private static Vec3 mix(Vec3 a, Vec3 b, double from, double to, double at) {
		return a.lerp(b, (at - from) / (to - from));
	}

	/** Keeps a place beside another aircraft. @param slot to the right, up and behind it, blocks */
	public void beside(B2Entity leader, Vec3 slot) {
		if (task != Task.FORM || this.leader != leader) {
			here();
			ahead = flat(leader.velocity().lengthSqr() > 9 ? leader.velocity() : leader.toWorld(0, 0, -1).subtract(leader.toWorld(0, 0, 0)));
		}
		this.leader = leader;
		this.slot = slot;
		task = Task.FORM;
	}

	/** Sits behind another aircraft and shoots at it now and then. */
	public void hunt(B2Entity prey) {
		here();
		this.prey = prey;
		task = Task.HUNT;
	}

	/** Rolls about its own axis. @param turns to the right, or to the left when negative */
	public void roll(double turns, double seconds) {
		rollLeft = turns * 2 * Math.PI;
		rollRate = Math.abs(rollLeft) / seconds;
	}

	/** Rocks the wings for a moment. */
	public void rock() {
		rocking = 2.6;
	}

	public void limits(double slowest, double fastest, double hardest) {
		this.slowest = slowest;
		this.fastest = fastest;
		this.hardest = hardest;
	}

	/** Where the wheels may touch the ground. */
	public void floor(double y) {
		floor = y;
	}

	public void wheels(boolean down) {
		me.set(B2Entity.GEAR, down);
	}

	/** Is there at once, and already as fast as it should be. */
	public void put(Vec3 at, Vec3 speed) {
		this.at = at;
		this.speed = speed;
		push = Vec3.ZERO;
		me.place(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-speed.x, speed.z)));
		FlightModel f = me.flight;
		f.vx = speed.x;
		f.vy = speed.y;
		f.vz = speed.z;
		f.onGround = me.has(B2Entity.GEAR) && at.y < floor + 0.06;
		f.airspeed = speed.length();
		// where no land is loaded, only what flies goes on
		me.set(B2Entity.GROUND, f.onGround);
	}

	/** It keeps a place beside somebody. */
	boolean follows() {
		return task == Task.FORM;
	}

	/** Nobody has told it to go anywhere. */
	public boolean idle() {
		return task == Task.STAND;
	}

	// ---- every tick --------------------------------------------------------------------------------------------------------------

	private void here() {
		FlightModel f = me.flight;
		at = me.position();
		speed = new Vec3(f.vx, f.vy, f.vz);
	}

	void tick(ServerLevel level) {
		Vec3 before = speed;
		switch (task) {
			case STAND -> {
				// straight on when it has been put into the air and does not know yet where to go
				if (speed.lengthSqr() > 1 && !me.has(B2Entity.GROUND)) at = at.add(speed.scale(DT));
				else {
					at = me.position();
					speed = Vec3.ZERO;
				}
			}
			case LINE -> along();
			case FORM -> form(level);
			case HUNT -> hunt(level);
		}
		push = push.lerp(speed.subtract(before).scale(1 / DT), task == Task.LINE ? 0.35 : 0.25);
		attitude();
	}

	private void along() {
		int last = line.size() - 1, i = Math.min((int) gone, last);
		double wish = pace[i];
		// brakes early enough for what comes
		for (int k = 1; k < 90; k += 3) {
			int j = i + k;
			if (j > last) {
				if (pace[last] > 0) break;
				j = last;
			}
			double room = line.get(i).distanceTo(line.get(j)), later = pace[j];
			wish = Math.min(wish, Math.sqrt(later * later + 2 * eager * Math.max(0, room)));
			if (j == last) break;
		}
		going += Mth.clamp(wish - going, -eager * DT * 1.6, eager * DT);
		if (i >= last) {
			if (pace[last] <= 0.01) {
				stand();
				return;
			}
			// on and on in the same direction
			speed = speed.lengthSqr() < 1 ? line.get(last).subtract(line.get(Math.max(0, last - 1))).normalize().scale(going) : speed.normalize().scale(going);
			at = at.add(speed.scale(DT));
			return;
		}
		if (pace[last] <= 0.01 && i > last - 3 || going < 0.4 && wish > 0) going = Math.max(going, 0.4);
		double step = going * DT;
		Vec3 from = at;
		// the points are not exactly evenly spaced, so the way is measured
		while (step > 0) {
			int j = Math.min((int) gone, last);
			if (j >= last) break;
			double length = Math.max(1e-4, line.get(j).distanceTo(line.get(j + 1))), left = (j + 1 - gone) * length;
			if (left > step) {
				gone += step / length;
				step = 0;
			} else {
				gone = j + 1;
				step -= left;
			}
		}
		int j = Math.min((int) gone, last);
		at = j >= last ? line.get(last) : line.get(j).lerp(line.get(j + 1), gone - j);
		Vec3 moved = at.subtract(from);
		if (moved.lengthSqr() > 1e-8) speed = moved.normalize().scale(going);
	}

	private void form(ServerLevel level) {
		if (leader == null || leader.isRemoved()) {
			at = at.add(speed.scale(DT));
			return;
		}
		Vec3 his = leader.velocity();
		// while he flies upright or on his back, "behind him" stays where it was
		if (his.lengthSqr() > 100 && Math.abs(his.y) < his.length() * 0.75) ahead = ahead.lerp(flat(his), 0.09).normalize();
		Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
		double t = me.tickCount * 0.021 + me.getId();
		Vec3 sway = new Vec3(Math.sin(t * 1.1) * 0.9, Math.sin(t * 0.8 + 2) * 0.7, Math.sin(t * 0.6 + 4) * 1.2);
		Vec3 place = leader.position().add(right.scale(slot.x)).add(0, slot.y, 0).add(ahead.scale(-slot.z)).add(sway);
		toward(level, place, his);
	}

	/** To a place that moves itself. */
	private void toward(ServerLevel level, Vec3 place, Vec3 motion) {
		double ground = level == null ? -1e9 : Land.height(level, at.x + speed.x, at.z + speed.z);
		place = new Vec3(place.x, Math.max(place.y, ground + 22), place.z);
		Vec3 gap = place.subtract(at);
		double far = gap.length();
		Vec3 wish;
		if (far > 160) wish = gap.scale(Math.min(fastest, motion.length() + 14 + far * 0.12) / far).subtract(speed).scale(1.3);
		else wish = gap.scale(0.95).add(motion.subtract(speed).scale(1.95));
		double hard = wish.length(), most = far > 400 ? hardest * 0.7 : hardest;
		if (hard > most) wish = wish.scale(most / hard);
		speed = speed.add(wish.scale(DT));
		// it cannot stand still in the air, and not fly backwards either
		double v = speed.length(), kept = Mth.clamp(v, slowest, fastest);
		if (v < 1) speed = ahead.scale(slowest);
		else if (kept != v) speed = speed.scale(kept / v);
		at = at.add(speed.scale(DT));
	}

	private void hunt(ServerLevel level) {
		if (prey == null || prey.isRemoved() || prey.has(B2Entity.DYING)) {
			at = at.add(speed.scale(DT));
			return;
		}
		Vec3 his = prey.velocity(), tail = prey.position().subtract((his.lengthSqr() > 1 ? his.normalize() : ahead).scale(95)).add(0, 7, 0);
		toward(level, tail, his);
		shoot(level);
		if (me.tickCount % 30 == 0 && me.pursuer(level) != null) me.throwDecoys();
	}

	/** Short bursts that go past him: how the fight ends is a matter for the script. */
	private void shoot(ServerLevel level) {
		if (rest > 0) {
			rest--;
			return;
		}
		Vec3 to = prey.toWorld(0, 2.6, 0).subtract(me.toWorld(0, 2.6, 0));
		double far = to.length();
		if (far > 260 || to.normalize().dot(speed.normalize()) < 0.985) return;
		if (burst == 0) burst = 22;
		RandomSource random = level.getRandom();
		if (--burst % 2 == 0) {
			Vec3 lead = Cannon.lead(me.muzzle(1), me.velocity(), prey.toWorld(0, 2.6, 0), prey.velocity());
			double miss = 5 / Math.max(40, far);
			if (lead != null) Cannon.fire(level, me, null, me.muzzle(1), lead.add(random.nextGaussian() * miss, 0.02 + random.nextGaussian() * miss, random.nextGaussian() * miss).normalize());
		}
		if (burst == 0) rest = 50 + random.nextInt(70);
	}

	/** The nose goes where the aircraft flies, a little above it when it is slow; the roof goes where the lift has to pull. */
	private void attitude() {
		FlightModel f = me.flight;
		double v = speed.length();
		boolean rolling = me.has(B2Entity.GEAR) && at.y < floor + 0.06;
		f.x = at.x;
		f.y = at.y + B2Entity.CG;
		f.z = at.z;
		f.vx = speed.x;
		f.vy = speed.y;
		f.vz = speed.z;
		f.airspeed = v;
		f.onGround = rolling;
		f.stalled = false;
		if (v > 0.2) {
			Vec3 path = speed.scale(1 / v), roof = rolling ? new Vec3(0, 1, 0) : push.add(0, G, 0);
			roof = roof.subtract(path.scale(roof.dot(path)));
			roof = roof.lengthSqr() < 0.5 ? me.toWorld(0, 1, 0).subtract(me.toWorld(0, 0, 0)) : roof.normalize();
			f.loadFactor = rolling ? 1 : Mth.clamp(push.add(0, G, 0).length() / G, 0, 9);
			// slower means more angle between the wing and the path
			double lean = rolling ? 0 : Mth.clamp(0.012 + 95 * f.loadFactor / Math.max(700, v * v) * 0.6, 0.01, 0.24);
			Vec3 nose = path.scale(Math.cos(lean)).add(roof.scale(Math.sin(lean))), top = roof.scale(Math.cos(lean)).subtract(path.scale(Math.sin(lean))), wing = nose.cross(top).normalize();
			Quaternionf turn = new Quaternionf().setFromUnnormalized(new Matrix3f(wing.toVector3f(), top.toVector3f(), nose.reverse().toVector3f()));
			if (rollLeft != 0) {
				double step = Math.min(Math.abs(rollLeft), rollRate * DT) * Math.signum(rollLeft);
				rollLeft = Math.abs(rollLeft) <= Math.abs(step) + 1e-6 ? 0 : rollLeft - step;
				rolled += step;
			} else if (rolled != 0) rolled = 0;
			double tilt = rolled;
			if (rocking > 0) {
				rocking -= DT;
				tilt += Math.sin(rocking * 5.2) * 0.5 * Math.min(1, rocking);
			}
			if (tilt != 0) turn.rotateZ((float) -tilt);
			Quaternionf now = new Quaternionf((float) f.qx, (float) f.qy, (float) f.qz, (float) f.qw);
			now.slerp(turn, rolled != 0 ? 0.75F : rolling ? 0.5F : 0.22F).normalize();
			f.qx = now.x;
			f.qy = now.y;
			f.qz = now.z;
			f.qw = now.w;
		}
		double wish = task == Task.STAND ? 0 : rolling && going < 9 ? 0.12 : Mth.clamp(0.42 + speed.normalize().dot(push) * 0.05 + (v - 40) * 0.004, 0.08, 1);
		f.power += Mth.clamp(wish - f.power, -0.03, 0.03);
	}

	private static Vec3 flat(Vec3 v) {
		double l = v.horizontalDistance();
		return l < 1e-3 ? new Vec3(0, 0, 1) : new Vec3(v.x / l, 0, v.z / l);
	}
}
