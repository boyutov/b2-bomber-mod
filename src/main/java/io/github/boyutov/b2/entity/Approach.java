package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.world.Land;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The way of an interceptor down to its runway: a turn, straight on, a second turn into the direction of the runway and a glide. That is the
 * shortest way between two places with given directions for something that cannot turn more tightly than on a circle of a certain size.
 */
final class Approach {
	/** Speed at the beginning and when the wheels touch the ground, m/s, and how far it rolls after that, blocks. */
	static final double FAST = 58, SLOW = 47, RUN = 118;
	/** Radius of the turns, and length of the straight end. */
	private static final double RADIUS = 115, FINAL = 210;
	private static final int PIECES = 160;
	/** Length over which the glide ends softly, height over which it begins softly, steepest slope, and how far it stays clear of the land. */
	private static final double FLARE = 14, ROUND = 7, STEEP = 0.31, CLEAR = 7;
	/** Share of the way that is left when it starts to go down. */
	private static final double[] LATE = {0.93, 0.8, 0.66, 0.52};

	/** The point of touch-down and the place where it comes to rest. */
	final Vec3 touch, spot;
	final double length;
	/** Points of the way over the ground, equally far from each other. */
	private final double[] xs = new double[PIECES + 1], zs = new double[PIECES + 1];
	private double high, slope, scale;

	/**
	 * @param first, second -1 for a turn to the one side and 1 for one to the other
	 * @param t, p, q       length of the first turn, of the straight line and of the second turn
	 */
	private Approach(Vec3 from, double heading, Vec3 touch, Vec3 spot, int first, int second, double t, double p, double q) {
		this.touch = touch;
		this.spot = spot;
		length = t + p + q + FINAL;
		double x = from.x, z = from.z, step = length / PIECES / 8;
		xs[0] = x;
		zs[0] = z;
		for (int i = 0; i < PIECES * 8; i++) {
			double s = (i + 0.5) * step, turned = first * Math.min(s, t) + second * Mth.clamp(s - t - p, 0, q), h = heading + turned / RADIUS;
			x += Math.cos(h) * step;
			z += Math.sin(h) * step;
			if (i % 8 == 7) {
				xs[i / 8 + 1] = x;
				zs[i / 8 + 1] = z;
			}
		}
	}

	/**
	 * Looks for a way that stays clear of the land.
	 *
	 * @param path where it is flying to at the moment
	 * @param line direction of the runway; the landing goes against it
	 * @return null if there is none
	 */
	static Approach find(ServerLevel level, Vec3 from, Vec3 path, Vec3 spot, Vec3 line) {
		Vec3 touch = spot.add(line.scale(RUN)), end = touch.add(line.scale(FINAL));
		if (from.y - touch.y < 25) return null;
		double dx = end.x - from.x, dz = end.z - from.z, d = Math.hypot(dx, dz) / RADIUS, way = Math.atan2(dz, dx), heading = Math.atan2(path.z, path.x);
		double a = heading - way, b = Math.atan2(-line.z, -line.x) - way;
		Approach best = null;
		for (int first = -1; first <= 1; first += 2) {
			for (int second = -1; second <= 1; second += 2) {
				// seen in a mirror, both kinds of a first turn are the same
				double sa = first * Math.sin(a), ca = Math.cos(a), sb = first * Math.sin(b), cb = Math.cos(b), ab = Math.cos(a - b), pp, turn;
				if (first == second) {
					pp = 2 + d * d - 2 * ab + 2 * d * (sa - sb);
					if (pp < 0) continue;
					turn = Math.atan2(cb - ca, d + sa - sb);
				} else {
					pp = d * d - 2 + 2 * ab + 2 * d * (sa + sb);
					if (pp < 0) continue;
					turn = Math.atan2(-ca - cb, d + sa + sb) - Math.atan2(-2, Math.sqrt(pp));
				}
				double t = around(turn - first * a), q = first == second ? around(first * b - turn) : around(turn - first * b);
				Approach one = new Approach(from, heading, touch, spot, first, second, t * RADIUS, Math.sqrt(pp) * RADIUS, q * RADIUS);
				if ((best == null || one.length < best.length) && one.descend(level, from.y - touch.y)) best = one;
			}
		}
		return best;
	}

	private static double around(double angle) {
		return Mth.positiveModulo(angle, Math.PI * 2);
	}

	/** Chooses where the glide begins. @return whether there is one that stays clear of the land */
	private boolean descend(ServerLevel level, double high) {
		this.high = high;
		for (double late : LATE) {
			slope = high / (late * length);
			scale = 1;
			scale = high / height(length);
			if (slope <= STEEP && clear(level)) return true;
		}
		return false;
	}

	private boolean clear(ServerLevel level) {
		for (double s = length; s > 25; s -= 12) {
			Vec3 p = at(s);
			// the last part is above the runway
			if (p.y < Land.height(level, p.x, p.z) + Math.min(CLEAR, (s - 20) * 0.08)) return false;
		}
		return true;
	}

	/** Height above the runway: level at first, then a straight glide that ends softly. */
	private double height(double left) {
		double glide = slope * (Math.sqrt(left * left + FLARE * FLARE) - FLARE);
		return -scale * ROUND * Math.log(Math.exp(-high / ROUND) + Math.exp(-glide / ROUND));
	}

	/** @param left way that is left until the wheels touch the ground */
	Vec3 at(double left) {
		double k = Mth.clamp((length - left) / length, 0, 1) * PIECES;
		int i = Math.min(PIECES - 1, (int) k);
		return new Vec3(Mth.lerp(k - i, xs[i], xs[i + 1]), touch.y + Math.max(0, height(left)), Mth.lerp(k - i, zs[i], zs[i + 1]));
	}

	/** Direction of the path. */
	Vec3 direction(double left) {
		return at(Math.max(0, left - 5)).subtract(at(Math.min(length, left + 5))).normalize();
	}

	double speed(double left) {
		return Mth.lerp(Math.min(1, left / length), SLOW, FAST);
	}

	/** The bank that the turn needs, right wing down positive, radians. */
	double bank(double left) {
		Vec3 a = direction(Math.min(length, left + 10)), b = direction(Math.max(0, left - 10));
		double turn = Math.atan2(a.x * b.z - a.z * b.x, a.x * b.x + a.z * b.z) / 20, v = speed(left);
		return Mth.clamp(Math.atan(v * v * turn / 9.81), -1.2, 1.2);
	}
}
