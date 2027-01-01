package io.github.boyutov.b2.story.land;

/**
 * The shape of the land of the story: Norvel in the north, Meridan in the south, the grey strait between them and the islands in it. Nothing
 * but arithmetic, so the server can build chunks from it and the game of a player can draw the far shore without asking.
 */
public final class Strait {
	/** First free height above the water. */
	public static final int SEA = 63;

	/** What a place is like: this decides about soil, plants and the weather. */
	public enum Kind {SEA, NORTH, MOUNTAIN, ISLE, SOUTH, CANYON}

	/** What is known about a place. One object belongs to one thread. */
	static final class Spot {
		double height;
		/** Blocks from the nearest shore, positive on land; 0..1 how much of a mountain or of a canyon it is; whether the ground was levelled here. */
		double inland, wild;
		Kind kind;
		boolean levelled;
	}

	/** Curves of the two shores: x and z. */
	private static final double[][] NORTH = {{-9000, -1250}, {-7200, -900}, {-6000, -1080}, {-5400, -1010}, {-4400, -1180}, {-3300, -1430}, {-2300, -1180}, {-1450, -960}, {-500, -1300}, {630, -1650}, {1700, -1250}, {2680, -970}, {3500, -1300}, {4500, -1560}, {5300, -1500}, {6000, -1600}, {7500, -1100}, {9000, -1500}};
	private static final double[][] SOUTH = {{-9000, 1500}, {-7300, 1900}, {-6000, 1680}, {-4600, 1890}, {-3500, 1640}, {-2540, 1480}, {-1400, 1720}, {-400, 1950}, {650, 1680}, {1700, 1440}, {2700, 1650}, {3500, 1810}, {4890, 1570}, {6000, 1810}, {7500, 1500}, {9000, 1800}};

	/** An island: middle, half its length and width, angle in degrees, height, and how rugged it is. */
	record Isle(double x, double z, double a, double b, double angle, double high, double rough) {
	}

	/** The eight of the map, and the ninth that is on none. */
	static final Isle[] ISLES = {
			new Isle(840, 30, 190, 130, 25, 26, 0.55), new Isle(1690, -100, 170, 125, -15, 18, 0.35), new Isle(1280, 330, 225, 150, 10, 38, 0.8), new Isle(2090, 330, 240, 170, -30, 22, 0.4),
			new Isle(2490, -40, 185, 140, 40, 44, 0.95), new Isle(3270, -10, 225, 160, 5, 24, 0.45), new Isle(2860, 400, 170, 120, -45, 16, 0.3), new Isle(3640, 330, 170, 130, 20, 30, 0.7),
			new Isle(4950, -40, 380, 215, 0, 17, 0.5)
	};
	/** The low sandbank with the targets of the range. */
	static final Isle RANGE = new Isle(-4330, -330, 330, 190, 8, 5, 0.1);

	/** The airbase of the player: middle of the levelled ground, half its size, and its height. */
	public static final int BASE_X = -4500, BASE_Z = -2230, BASE_Y = 78;
	static final int BASE_HALF_X = 190, BASE_HALF_Z = 300;

	private Strait() {
	}

	/** Goes softly through all the points of a line. */
	private static double curve(double[][] p, double x) {
		int i = 1;
		while (i < p.length - 2 && x > p[i + 1][0]) i++;
		double x0 = p[i - 1][0], y0 = p[i - 1][1], x1 = p[i][0], y1 = p[i][1], x2 = p[i + 1][0], y2 = p[i + 1][1], x3 = i + 2 < p.length ? p[i + 2][0] : x2 + 1000, y3 = i + 2 < p.length ? p[i + 2][1] : y2;
		double t = Math.clamp((x - x1) / (x2 - x1), -0.5, 1.5), h = x2 - x1, m1 = (y2 - y0) / (x2 - x0) * h, m2 = (y3 - y1) / (x3 - x1) * h, tt = t * t, ttt = tt * t;
		return (2 * ttt - 3 * tt + 1) * y1 + (ttt - 2 * tt + t) * m1 + (3 * tt - 2 * ttt) * y2 + (ttt - tt) * m2;
	}

	/** Distance from a bay that is cut into the land: negative inside. */
	private static double bay(double x, double z, double cx, double cz, double rx, double rz) {
		double dx = (x - cx) / rx, dz = (z - cz) / rz;
		return (Math.sqrt(dx * dx + dz * dz) - 1) * Math.min(rx, rz);
	}

	/** Blocks from the northern shore, positive on land. */
	static double north(double x, double z) {
		double d = curve(NORTH, x) - z + Noise.waves(x, z, 900, 5, 11) * 230 + fjords(x, z, 14) - 50;
		// the bay below the base, and the harbour of Port Lane
		d = soft(d, bay(x, z, -4560, -1390, 560, 420) + Noise.waves(x, z, 420, 4, 12) * 150, 60);
		d = soft(d, bay(x, z, 4090, -1520, 420, 275) + Noise.waves(x, z, 260, 3, 13) * 34, 40);
		return d;
	}

	/** Blocks from the southern shore, positive on land. */
	static double south(double x, double z) {
		return z - curve(SOUTH, x) + Noise.waves(x, z, 850, 5, 21) * 200 + fjords(x, z, 24) * 0.7 - 35;
	}

	/** Capes and narrow bays along a shore. */
	private static double fjords(double x, double z, int seed) {
		double w = Noise.waves(x, z, 330, 4, seed);
		return 150 * w * Math.abs(w) * 2.2 + 26 * Noise.waves(x, z, 85, 3, seed + 1);
	}

	/** The smaller of two numbers, without a sharp edge between them. */
	private static double soft(double a, double b, double k) {
		double h = Math.clamp(0.5 + 0.5 * (b - a) / k, 0, 1);
		return b + (a - b) * h - k * h * (1 - h);
	}

	/** How far inside an island a place lies: 1 in the middle, 0 at the shore, negative in the water. */
	static double inside(Isle i, double x, double z) {
		double r = Math.toRadians(i.angle), dx = x - i.x, dz = z - i.z;
		if (Math.abs(dx) > i.a * 2.2 || Math.abs(dz) > i.a * 2.2) return -9;
		double u = (dx * Math.cos(r) + dz * Math.sin(r)) / i.a, v = (dz * Math.cos(r) - dx * Math.sin(r)) / i.b;
		double edge = i == RANGE ? 0.12 : 0.34;
		return 1 - Math.sqrt(u * u + v * v) + Noise.waves(x + i.x, z + i.z, i.a * 0.9, 4, 31) * edge;
	}

	/** Height of the ground, or of the bottom of the sea: the first free block above it. */
	public static double height(double x, double z) {
		return look(x, z, new Spot()).height;
	}

	static Spot look(double x, double z, Spot o) {
		double n = north(x, z), s = south(x, z), h;
		o.wild = 0;
		o.inland = Math.max(n, s);
		if (n > -60) {
			h = northern(x, z, n, o);
			o.kind = o.wild > 0.3 ? Kind.MOUNTAIN : Kind.NORTH;
		} else if (s > -60) {
			h = southern(x, z, s, o);
			o.kind = o.wild > 0.35 ? Kind.CANYON : Kind.SOUTH;
		} else {
			h = bottom(x, z, Math.max(n, s));
			o.kind = Kind.SEA;
		}
		if (o.inland < -60) {
			for (Isle i : ISLES) h = island(i, x, z, h, o);
			h = island(RANGE, x, z, h, o);
		}
		double before = h;
		h = level(x, z, h);
		o.levelled = Math.abs(h - before) > 0.01;
		o.height = h;
		if (h < SEA) o.kind = Kind.SEA;
		// ground that was heaped up in the water for a town
		else if (o.kind == Kind.SEA) o.kind = z < 0 ? Kind.NORTH : Kind.SOUTH;
		return o;
	}

	private static double bottom(double x, double z, double d) {
		return SEA - 3 - 30 * (1 - Math.exp(Math.min(0, d + 4) / 260)) + Noise.waves(x, z, 180, 3, 41) * 3.5;
	}

	/** Woods and meadows above cliffs, and mountains behind them. */
	private static double northern(double x, double z, double d, Spot o) {
		if (d < 0) return bottom(x, z, d);
		double steep = Noise.smooth(-0.12, 0.22, Noise.waves(x, z, 760, 2, 51));
		double plain = 7 + 10 * Noise.smooth(40, 900, d) + 11 * Noise.waves(x, z, 430, 4, 53) + 3 * Noise.waves(x, z, 90, 2, 54) + 8 * steep;
		// a cliff rises at once, a beach takes its time
		double low = Math.max(1.5, plain) * (1 - Math.exp(-d / Noise.mix(95, 7, steep)));
		double far = Noise.smooth(520, 2100, d), wall = Noise.ridges(x, z, 1150, 5, 55);
		// the mountains keep clear of the base, of the towns and of the way in between
		far *= Noise.smooth(330, 820, Math.hypot((x - BASE_X) * 1.15, z - BASE_Z)) * Noise.smooth(380, 900, Math.hypot(x - 333, z + 2870)) * Noise.smooth(380, 900, Math.hypot(x - 4040, z + 1990));
		o.wild = far;
		// the rock that gave the base its name
		double rock = 1 - Math.hypot((x + 4840) / 150, (z + 2560) / 120) + 0.35 * Noise.waves(x, z, 110, 3, 57);
		if (rock > 0) {
			low += Noise.smooth(0, 0.75, rock) * 62 + Noise.smooth(0, 0.2, rock) * 10;
			o.wild = Math.max(o.wild, Noise.smooth(0, 0.12, rock));
		}
		double high = far * (26 + 150 * wall * wall + 26 * Noise.waves(x, z, 520, 3, 56));
		return SEA + low + Math.max(0, high);
	}

	/** Dry land that falls in steps, and canyons in the west of it. */
	private static double southern(double x, double z, double d, Spot o) {
		if (d < 0) return bottom(x, z, d);
		double steep = Noise.smooth(-0.05, 0.25, Noise.waves(x, z, 700, 2, 66));
		double plain = Math.max(1.5, 7 + 8 * Noise.smooth(60, 1000, d) + 6 * Noise.waves(x, z, 500, 3, 61) + 9 * steep) * (1 - Math.exp(-d / Noise.mix(100, 8, steep)));
		double table = Noise.smooth(0.05, 0.14, Noise.waves(x, z, 620, 3, 62)) * Noise.smooth(250, 700, d);
		double up = table * (18 + 10 * Noise.waves(x, z, 300, 2, 63)) + Noise.smooth(0.24, 0.31, Noise.waves(x, z, 620, 3, 62)) * Noise.smooth(400, 900, d) * 17;
		// where the canyons are, the land is a high plain with deep cuts
		double region = Noise.smooth(900, 560, Math.hypot((x + 2000) * 0.62, z - 2650) + 330 * Noise.waves(x, z, 700, 3, 67)) * Noise.smooth(120, 330, d);
		double cut = Math.abs(Noise.waves(x, z, 520, 3, 64)), deep = Noise.smooth(0.045, 0.10, cut);
		o.wild = Math.max(region, table);
		up = Noise.mix(up, 52 * deep + 5 * Noise.waves(x, z, 140, 2, 65), region);
		up *= Noise.smooth(330, 760, Math.hypot(x - 130, z - 2620)) * Noise.smooth(330, 760, Math.hypot(x - 2960, z - 2350));
		return SEA + Math.max(0.8, plain) + Math.max(0, up);
	}

	private static double island(Isle i, double x, double z, double h, Spot o) {
		double k = inside(i, x, z);
		if (k < -0.5) return h;
		double top;
		if (i == RANGE) top = Math.min(k * 26, 3 + 1.2 * Noise.waves(x, z, 60, 2, 71));
		else if (k < 0) top = k * 60;
		else {
			double crag = Noise.ridges(x, z, i.a * 0.8, 4, 72), rim = Math.min(k * i.b * (0.35 + i.rough), 3 + i.high * 0.5);
			top = rim + Noise.smooth(0.06, 0.6, k) * i.high * Noise.mix(0.45 + 0.3 * Noise.waves(x, z, 90, 2, 73), crag * 1.25, i.rough);
		}
		if (SEA + top <= h) return h;
		o.kind = Kind.ISLE;
		o.inland = k * i.b;
		return SEA + top;
	}

	/** Levelled ground: the bases and the towns. */
	private static double level(double x, double z, double h) {
		h = flat(h, x, z, BASE_X, BASE_Z, BASE_HALF_X, BASE_HALF_Z, BASE_Y, 90);
		Isle nine = ISLES[8];
		h = flat(h, x, z, nine.x - 10, nine.z, 175, 42, SEA + 11, 24);
		h = flat(h, x, z, 4040, -1985, 270, 225, SEA + 4, 60);
		h = flat(h, x, z, 333, -2870, 330, 280, SEA + 17, 170);
		h = flat(h, x, z, 130, 2620, 330, 280, SEA + 13, 170);
		h = flat(h, x, z, 2960, 2350, 260, 170, SEA + 12, 110);
		return h;
	}

	/** @param bank width of the slope between the levelled ground and the land around it */
	private static double flat(double h, double x, double z, double cx, double cz, double hx, double hz, double y, double bank) {
		double dx = Math.max(0, Math.abs(x - cx) - hx), dz = Math.max(0, Math.abs(z - cz) - hz), d = Math.hypot(dx, dz);
		return d >= bank ? h : Noise.mix(y, h, Noise.smooth(0, bank, d));
	}

	/** How much the ground rises here, blocks for one block. */
	static double steepness(double x, double z) {
		return Math.hypot(height(x + 2, z) - height(x - 2, z), height(x, z + 2) - height(x, z - 2)) / 4;
	}
}
