package io.github.boyutov.b2.story.land;

/** Smooth chance: hills, bays and patches of wood that are the same in every game. */
final class Noise {
	private Noise() {
	}

	private static int hash(int x, int z, int seed) {
		int h = x * 0x27D4EB2D ^ z * 0x165667B1 ^ seed * 0x9E3779B1;
		h = (h ^ h >>> 15) * 0x85EBCA6B;
		h = (h ^ h >>> 13) * 0xC2B2AE35;
		return h ^ h >>> 16;
	}

	/** A number from 0 to 1 that belongs to a place. */
	static double chance(int x, int z, int seed) {
		return (hash(x, z, seed) >>> 1) / (double) Integer.MAX_VALUE;
	}

	private static double slope(int x, int z, int seed, double dx, double dz) {
		int h = hash(x, z, seed);
		return switch (h & 7) {
			case 0 -> dx + dz;
			case 1 -> dx - dz;
			case 2 -> -dx + dz;
			case 3 -> -dx - dz;
			case 4 -> 1.414 * dx;
			case 5 -> -1.414 * dx;
			case 6 -> 1.414 * dz;
			default -> -1.414 * dz;
		};
	}

	/** Waves of about the length of 1, from -1 to 1. */
	static double at(double x, double z, int seed) {
		int i = (int) Math.floor(x), k = (int) Math.floor(z);
		double a = x - i, b = z - k, u = a * a * a * (a * (a * 6 - 15) + 10), v = b * b * b * (b * (b * 6 - 15) + 10);
		double n = slope(i, k, seed, a, b), e = slope(i + 1, k, seed, a - 1, b), s = slope(i, k + 1, seed, a, b - 1), w = slope(i + 1, k + 1, seed, a - 1, b - 1);
		double top = n + (e - n) * u, low = s + (w - s) * u;
		return (top + (low - top) * v) * 1.1;
	}

	/** Several waves on top of each other, every one half as long and half as high as the one before. @param size length of the longest, blocks */
	static double waves(double x, double z, double size, int count, int seed) {
		double sum = 0, high = 1, all = 0;
		x /= size;
		z /= size;
		for (int i = 0; i < count; i++) {
			sum += at(x, z, seed + i * 101) * high;
			all += high;
			high *= 0.5;
			// turned a little, so that the grid does not show
			double t = x * 1.62 + z * 1.18;
			z = z * 1.62 - x * 1.18;
			x = t;
		}
		return sum / all;
	}

	/** The same with sharp crests, from 0 in the valleys to 1. */
	static double ridges(double x, double z, double size, int count, int seed) {
		double sum = 0, high = 1, all = 0, before = 1;
		x /= size;
		z /= size;
		for (int i = 0; i < count; i++) {
			double r = 1 - Math.abs(at(x, z, seed + i * 101)) * 1.6;
			r = Math.max(0, r);
			r *= r;
			sum += r * high * before;
			all += high;
			before = Math.min(1, r * 1.6);
			high *= 0.52;
			double t = x * 1.66 + z * 1.12;
			z = z * 1.66 - x * 1.12;
			x = t;
		}
		return sum / all;
	}

	static double smooth(double from, double to, double v) {
		double k = Math.clamp((v - from) / (to - from), 0, 1);
		return k * k * (3 - 2 * k);
	}

	static double mix(double a, double b, double k) {
		return a + (b - a) * k;
	}
}
