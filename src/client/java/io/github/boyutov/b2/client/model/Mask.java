package io.github.boyutov.b2.client.model;

import org.jspecify.annotations.Nullable;

/**
 * Eyes and brows of a player's own picture. They are found among its pixels, so that his figure can blink, look somewhere and change with the mood like all the
 * others in a scene. Where nothing looks like a pair of eyes, his face stays as he has painted it.
 */
public final class Mask {
	/** Pixels of the face from side to side; the left half is the one of his right eye. */
	private static final int N = 8;

	/** The pixels that an eye takes in the left half: columns from left to right and rows from top to bottom, the last ones are not a part of it. The other eye is the same in a mirror. */
	final int left, right, top, bottom;
	/** The column of what moves in the eye, or -1 when it has no white. */
	final int iris;
	/** The colours of both eyes, by side, row and column from the outer end to the nose; of his skin above and below them; of lashes and brows. */
	final int[][][] eye;
	final int[] over = new int[2], under = new int[2];
	final int lash, brow;
	/** The row with brows of his own, or -1. */
	final int browRow;
	/** The row in which his mouth is, or -1 when something covers it. */
	final int mouthRow;
	/** What is seen when he opens it, and the lips around it. */
	final int inside, lips;
	final boolean white;

	private Mask(int[][] f, int left, int right, int top, int bottom, int iris, boolean white, int all, int hair, boolean[][] grown) {
		this.left = left;
		this.right = right;
		this.top = top;
		this.bottom = bottom;
		this.iris = iris;
		this.white = white;
		// only a strip of skin around the eyes may be open
		int mid = mix(f[bottom - 1][3], f[bottom - 1][4], 0.5F);
		int tone = right < 4 && far(f[bottom - 1][3], f[bottom - 1][4]) < 25 && far(mid, all) > 40 && light(mid) > light(all) + 20 ? mid : all;
		eye = new int[2][bottom - top][right - left];
		for (int side = 0; side < 2; side++) {
			for (int r = top; r < bottom; r++) for (int c = left; c < right; c++) eye[side][r - top][c - left] = at(f, r, c, side);
			over[side] = near(f, top - 1, side, tone);
			under[side] = near(f, bottom, side, tone);
		}
		// brows of his own are dark, and they are not a part of his hair
		int own = top - 1, sum = 0, dark = 0;
		if (own > 0) for (int side = 0; side < 2; side++) for (int c = left; c < right; c++) {
			int p = at(f, own, c, side);
			if (far(p, tone) > 26 && far(p, all) > 26 && light(p) < light(tone) - 12 && (!grown[own][side == 0 ? c : N - 1 - c] || far(at(f, own - 1, c, side), tone) < 30)) {
				sum++;
				dark = dark == 0 ? p : mix(dark, p, 1F / sum);
			}
		}
		browRow = sum >= right - left + 1 ? own : -1;
		int b = browRow >= 0 ? dark : far(hair, tone) > 30 ? times(hair, 0.66F) : times(tone, 0.42F);
		while (browRow < 0 && light(b) > light(tone) - 34 && light(b) > 14) b = times(b, 0.85F);
		brow = b;
		// a cloth covers the nose as well, and a beard does not
		int cloth = 0;
		for (int c = 1; c < N - 1; c++) if (far(f[Math.min(N - 1, bottom)][c], tone) > 34) cloth++;
		mouthRow = cloth > 4 ? -1 : Math.min(N - 1, bottom + 1);
		inside = mix(times(tone, 0.22F), 0xFF3A1210, 0.6F);
		lips = mix(times(tone, 0.80F), 0xFF9C4A42, 0.35F);
		lash = times(tone, light(tone) > 90 ? 0.34F : 0.22F);
	}

	/** The skin right above or below an eye, or what he has everywhere else when something lies there. */
	private int near(int[][] f, int row, int side, int tone) {
		int sum = 0, n = 0;
		if (row >= 0 && row < N) for (int c = left; c < right; c++) {
			int p = at(f, row, c, side);
			if (far(p, tone) < 30) sum = n++ == 0 ? p : mix(sum, p, 1F / n);
		}
		return n == 0 ? tone : sum;
	}

	// ---- looking for them ------------------------------------------------------------------------------------------------------------------

	/** @param skin the whole picture, 64 pixels wide or a multiple of that, @return null when there are no eyes */
	public static @Nullable Mask find(int[] skin, int wide) {
		int k = wide / 64;
		if (k < 1 || skin.length < wide * 16 * k) return null;
		int[][] f = new int[N][N];
		boolean[][] hat = new boolean[N][N];
		for (int r = 0; r < N; r++) for (int c = 0; c < N; c++) {
			f[r][c] = cell(skin, wide, k, 8 + c, 8 + r) | 0xFF000000;
			hat[r][c] = cell(skin, wide, k, 40 + c, 8 + r) >>> 24 > 127;
		}
		int tone = common(f, 3, 7, 1, 7), hair = common(f, 0, 2, 0, N);
		Mask best = null;
		float most = 0;
		boolean[][] grown = grown(f, hair, tone);
		for (int r = 2; r < 7; r++) for (int c = 0; c < 3; c++) {
			if (!white(f, r, c, tone) || c > 0 && white(f, r, c - 1, tone)) continue;
			int i = c + 1 < 4 && odd(f, r, c + 1, tone, 11) && !white(f, r, c + 1, tone) ? c + 1 : c > 0 && odd(f, r, c - 1, tone, 11) && !white(f, r, c - 1, tone) && !grown[r][c - 1] ? c - 1 : -1;
			if (i < 0 && c + 1 < 4 && white(f, r, c + 1, tone) && c + 2 < 4 && odd(f, r, c + 2, tone, 11) && !white(f, r, c + 2, tone)) i = c + 2;
			// white hair beside a face is no eye
			if (i < 0 && (grown[r][c] || grown[r][N - 1 - c])) continue;
			int a = i < 0 ? c : Math.min(c, i), b = (i < 0 ? c : Math.max(c, i)) + 1, t = r, u = r + 1;
			// whites on both sides, or two beside each other, are one eye
			while (b < 4 && white(f, r, b, tone)) b++;
			while (u < 7 && u - t < 3 && same(f, u, a, b, tone, grown, true)) u++;
			while (t > 2 && u - t < 3 && same(f, t - 1, a, b, tone, grown, true)) t--;
			// a beard, a bandage or a mask is wider than an eye, and somebody without an iris has skin all around
			if (b - a > 3 || i < 0 && (b - a > 2 || !alone(f, t, u, a, b, tone, grown))) continue;
			float score = (i < 0 ? 100 : 160) + place(t, u) + quiet(f, t, u, a, b, tone);
			if (score > most && open(hat, t, u, a, b)) {
				most = score;
				best = new Mask(f, a, b, t, u, i < 0 ? -1 : i - a, true, tone, hair, grown);
			}
		}
		if (best == null || best.iris < 0) for (int c = 0; c < 3; c++) for (int w = 1; w < 3 && c + w < 4; w++) for (int r = 2; r < 7; r++) {
			if (!same(f, r, c, c + w, tone, grown, false) || r > 2 && same(f, r - 1, c, c + w, tone, grown, false)) continue;
			int u = r + 1;
			while (u < 7 && u - r < 3 && same(f, u, c, c + w, tone, grown, false)) u++;
			float strong = 0;
			for (int y = r; y < u; y++) for (int x = c; x < c + w; x++) strong += Math.min(far(at(f, y, x, 0), tone), far(at(f, y, x, 1), tone)) / ((u - r) * w);
			float score = Math.min(strong, 120) + place(r, u) + quiet(f, r, u, c, c + w, tone) + (c == 0 ? -30 : 0);
			if (score > 76 && score > most && alone(f, r, u, c, c + w, tone, grown) && open(hat, r, u, c, c + w)) {
				most = score;
				best = new Mask(f, c, c + w, r, u, -1, false, tone, hair, grown);
			}
		}
		return best;
	}

	/** Skin on both sides and below, or it is a beard, a scar or hair. */
	private static boolean alone(int[][] f, int top, int bottom, int left, int right, int tone, boolean[][] grown) {
		if (bottom >= N || right > 3 || far(at(f, bottom, left, 0), tone) > 34) return false;
		for (int r = top; r < bottom; r++) if (far(at(f, r, right, 0), tone) > 34 || far(at(f, r, right, 1), tone) > 34 || left > 0 && far(at(f, r, left - 1, 0), tone) > 34 && !grown[r][left - 1]) return false;
		return true;
	}

	/** Eyes are in the middle of most faces. */
	private static float place(int top, int bottom) {
		return -12 * Math.abs((top + bottom) / 2F - 4.6F) + (bottom - top == 3 ? -12 : 0);
	}

	/** Between the eyes and around them there is not much. */
	private static float quiet(int[][] f, int top, int bottom, int left, int right, int tone) {
		float sum = 0;
		for (int r = top; r < bottom; r++) for (int c = right; c < 4; c++) for (int side = 0; side < 2; side++) sum -= Math.max(0, far(at(f, r, c, side), tone) - 30) * 0.3F;
		return sum;
	}

	/** Not both of them are behind glasses, a mask or hair. */
	private static boolean open(boolean[][] hat, int top, int bottom, int left, int right) {
		int[] hidden = new int[2];
		for (int r = top; r < bottom; r++) for (int c = left; c < right; c++) {
			if (hat[r][c]) hidden[0]++;
			if (hat[r][N - 1 - c]) hidden[1]++;
		}
		int all = (bottom - top) * (right - left);
		return Math.min(hidden[0], hidden[1]) * 2 < all;
	}

	/** Whether a row goes on with the same kind of pixels: none of them is skin, and both sides look alike. */
	private static boolean same(int[][] f, int r, int left, int right, int tone, boolean[][] grown, boolean white) {
		boolean any = false;
		for (int c = left; c < right; c++) {
			if (!odd(f, r, c, tone, white ? 15 : 42) || grown[r][c] || grown[r][N - 1 - c] || far(at(f, r, c, 0), at(f, r, c, 1)) > 55) return false;
			any |= white(f, r, c, tone);
		}
		return !white || any;
	}

	/** Hair that hangs down: pixels like those at the top that are connected with them. */
	private static boolean[][] grown(int[][] f, int hair, int tone) {
		boolean[][] g = new boolean[N][N];
		if (far(hair, tone) < 24) return g;
		for (int c = 0; c < N; c++) g[0][c] = far(f[0][c], hair) < 40;
		for (int again = 0; again < N; again++) for (int r = 1; r < N; r++) for (int c = 0; c < N; c++)
			if (!g[r][c] && far(f[r][c], hair) < 30 && far(f[r][c], hair) < far(f[r][c], tone) && (g[r - 1][c] || c > 0 && g[r][c - 1] || c < N - 1 && g[r][c + 1])) g[r][c] = true;
		return g;
	}

	private static boolean odd(int[][] f, int r, int c, int tone, float much) {
		return far(at(f, r, c, 0), tone) > much && far(at(f, r, c, 1), tone) > much;
	}

	private static boolean white(int[][] f, int r, int c, int tone) {
		return white(at(f, r, c, 0), tone) && white(at(f, r, c, 1), tone);
	}

	private static boolean white(int p, int tone) {
		int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255, low = Math.min(r, Math.min(g, b)), high = Math.max(r, Math.max(g, b));
		return low > 150 && high - low < 46 && far(p, tone) > 15 && light(p) > light(tone);
	}

	private static int at(int[][] f, int r, int c, int side) {
		return f[r][side == 0 ? c : N - 1 - c];
	}

	/** The colour that most of them have. */
	private static int common(int[][] f, int top, int bottom, int left, int right) {
		int best = 0;
		float most = -1;
		for (int r = top; r < bottom; r++) for (int c = left; c < right; c++) {
			float sum = 0;
			for (int y = top; y < bottom; y++) for (int x = left; x < right; x++) sum += Math.max(0, 1 - far(f[r][c], f[y][x]) / 40);
			if (sum > most) {
				most = sum;
				best = f[r][c];
			}
		}
		int n = 0, mean = best;
		for (int r = top; r < bottom; r++) for (int c = left; c < right; c++) if (far(f[r][c], best) < 24) mean = mix(mean, f[r][c], 1F / ++n);
		return mean;
	}

	/** One pixel of a picture of the usual size. */
	private static int cell(int[] skin, int wide, int k, int x, int y) {
		int a = 0, r = 0, g = 0, b = 0;
		for (int i = 0; i < k; i++) for (int j = 0; j < k; j++) {
			int p = skin[(y * k + i) * wide + x * k + j];
			a += p >>> 24;
			r += p >> 16 & 255;
			g += p >> 8 & 255;
			b += p & 255;
		}
		int n = k * k;
		return a / n << 24 | r / n << 16 | g / n << 8 | b / n;
	}

	// ---- colours ------------------------------------------------------------------------------------------------------------------------------

	static float light(int p) {
		return 0.30F * (p >> 16 & 255) + 0.59F * (p >> 8 & 255) + 0.11F * (p & 255);
	}

	/** How different two colours look. */
	static float far(int p, int q) {
		float l = light(p) - light(q), r = (p >> 16 & 255) - (q >> 16 & 255) - l, b = (p & 255) - (q & 255) - l;
		return (float) Math.sqrt(l * l * 1.3F + r * r * 0.8F + b * b * 0.5F);
	}

	static int times(int p, float k) {
		return 0xFF000000 | (int) ((p >> 16 & 255) * k) << 16 | (int) ((p >> 8 & 255) * k) << 8 | (int) ((p & 255) * k);
	}

	static int mix(int p, int q, float k) {
		int c = 0xFF000000;
		for (int s = 0; s < 24; s += 8) c |= Math.round((p >> s & 255) + ((q >> s & 255) - (p >> s & 255)) * k) << s;
		return c;
	}

	/** For trying it out. */
	@Override
	public String toString() {
		return "columns " + left + "-" + right + " rows " + top + "-" + bottom + " iris " + iris + (white ? " white" : "") + " brow " + browRow + " " + Integer.toHexString(brow) + " skin " + Integer.toHexString(over[0]) + " " + Integer.toHexString(under[1]);
	}
}
