package io.github.boyutov.b2.client.audio;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Calculates what is heard of everything that flies. Each engine is a few loops of noise and tones. Where it was when the sound left it and how long
 * the way to the ear is decide about the rest: the sound comes late, gets higher and lower, is heard once more from the ground, and far away only the
 * low part of it is left. Knows nothing of the game, so that it can be listened to without it.
 *
 * <p>The game tells it twenty times a second where everything is, and for every picture where the ear is. The sound itself is made on another thread,
 * a few hundredths of a second before it is played. All times are seconds of the game.
 */
public final class AirSynth {
	public static final int RATE = 44100;
	/** Samples for which everything is calculated in one go. */
	static final int BLOCK = 256;
	/** Metres per second. */
	private static final double SOUND = 340;
	private static final double TICK = 0.05;
	/** So many are heard at once. The others are too far away or too quiet to be missed. */
	private static final int MOST = 9;

	/** What they are made of, see {@link #even}. @param rate samples a second */
	public record Loops(int rate, float[] whine, float[] roar, float[] crackle, float[] whineBig, float[] roarBig, float[] rocket, float[] gun, float[] gunFar) {
	}

	public enum Kind {
		FIGHTER(20, 1), BIG(38, 1), ROCKET(7, 0.9F);

		/** As loud as it can get at this distance, metres. */
		final double near;
		final float loud;

		Kind(double near, float loud) {
			this.near = near;
			this.loud = loud;
		}
	}

	/**
	 * Where somebody listens.
	 *
	 * @param nano   when that was, {@link System#nanoTime}, and @param time the same as time of the game
	 * @param place  another number whenever it is suddenly somewhere else
	 * @param rx     direction to the right of the head
	 * @param ground height of the ground below
	 * @param open   1 under the sky, 0 deep inside a house
	 * @param glass  behind the glass of a cockpit
	 */
	public record Ear(long nano, double time, int place, double x, double y, double z, double vx, double vy, double vz, double rx, double ry, double rz, double ground, float open, boolean glass) {
	}

	/** Something that flies, with its last seconds. Only the game writes, only the sound reads. */
	public static final class Body {
		/** So many ticks are kept: sound comes three kilometres far in this time. There is room for a few more, so that nobody writes where somebody reads. */
		private static final int KEPT = 190, ROOM = 255, SIZE = 12;
		final Kind kind;
		/** Numbers for every tick: place, direction of the nose, strength of compressor, roar, afterburner and cannon, and how far compressor and roar have run. */
		private final double[] past = new double[(ROOM + 1) * SIZE];
		/** Number of the first and of the next tick, and when it was no longer there. */
		private volatile long first = Long.MAX_VALUE, next;
		private volatile double end = Double.MAX_VALUE;
		/** It is as loud as it is right now, as a part of that. */
		public volatile float share = 1;
		/** Every one of them sounds a little different. */
		final double key, offset;
		final Way straight = new Way(), ground = new Way();
		/** What both ears are going to hear: the last three thousandths of a second. */
		final float[] line = new float[128];
		int at;
		float left, right, late, early, lowL, lowR, loudness;

		public Body(Kind kind, double key, double offset) {
			this.kind = kind;
			this.key = key;
			this.offset = offset;
		}

		/** @param tick number of this tick, @param whine, roar, burner, gun how strong each of them is, 0 to 1, @param turns, flow how fast compressor and roar run, 1 is normal */
		public void add(long tick, double x, double y, double z, double nx, double ny, double nz, double whine, double roar, double burner, double gun, double turns, double flow) {
			if (first != Long.MAX_VALUE) {
				int last = (int) (next - 1 & ROOM) * SIZE;
				if (tick < next) return;
				// it has been put somewhere else: what was before has nothing to do with it
				if (tick - next > 40 || Math.abs(x - past[last]) + Math.abs(y - past[last + 1]) + Math.abs(z - past[last + 2]) > 34 * (tick - next + 1)) first = Long.MAX_VALUE;
			}
			double w = offset, f = offset * 0.7;
			if (first == Long.MAX_VALUE) next = tick;
			else {
				int last = (int) (next - 1 & ROOM) * SIZE;
				w = past[last + 10];
				f = past[last + 11];
			}
			for (; next <= tick; next++) {
				int i = (int) (next & ROOM) * SIZE;
				w += turns * TICK;
				f += flow * TICK;
				past[i] = x;
				past[i + 1] = y;
				past[i + 2] = z;
				past[i + 3] = nx;
				past[i + 4] = ny;
				past[i + 5] = nz;
				past[i + 6] = whine;
				past[i + 7] = roar;
				past[i + 8] = burner;
				past[i + 9] = gun;
				past[i + 10] = w;
				past[i + 11] = f;
				if (first == Long.MAX_VALUE) first = tick;
			}
			if (next - first > KEPT) first = next - KEPT;
		}

		/** Nothing comes from it any more. What is on its way is still heard. */
		public void end(double time) {
			if (end == Double.MAX_VALUE) end = time;
		}

		public boolean ended() {
			return end != Double.MAX_VALUE;
		}

		/** What it was like at a time. A little into the future and as far back as needed it goes on as it was. */
		private void find(double time, double[] out) {
			long high = next - 1, low = Math.min(first, high);
			double t = time / TICK;
			long k = (long) Math.floor(t);
			if (k >= high || k < low) {
				// straight on
				long a = k < low ? low : Math.max(low, high - 1), b = Math.min(high, a + 1);
				int i = (int) (a & ROOM) * SIZE, j = (int) (b & ROOM) * SIZE;
				double u = b == a ? 0 : t - a;
				for (int n = 0; n < SIZE; n++) out[n] = n < 3 || n > 9 ? past[i + n] + (past[j + n] - past[i + n]) * u : k < low ? past[i + n] : past[j + n];
				return;
			}
			int i = (int) (k & ROOM) * SIZE, j = (int) (k + 1 & ROOM) * SIZE, h = (int) (Math.max(low, k - 1) & ROOM) * SIZE, l = (int) (Math.min(high, k + 2) & ROOM) * SIZE;
			double u = t - k, u2 = u * u, u3 = u2 * u;
			for (int n = 0; n < 3; n++) {
				double a = past[i + n], b = past[j + n], p = (b - past[h + n]) * (k > low ? 0.5 : 1), q = (past[l + n] - a) * (k + 2 <= high ? 0.5 : 1);
				out[n] = (2 * u3 - 3 * u2 + 1) * a + (u3 - 2 * u2 + u) * p + (3 * u2 - 2 * u3) * b + (u3 - u2) * q;
			}
			for (int n = 3; n < SIZE; n++) out[n] = past[i + n] + (past[j + n] - past[i + n]) * u;
		}
	}

	/** One way from the engine to the ear: straight, or over the ground. */
	private static final class Way {
		boolean live;
		/** When the sound that arrives now has left, and how fast this moves on: faster than the time when it comes nearer. */
		double sent, rate = 1;
		double whine, roar;
		final float[] gain = new float[5];
		float one, two;
	}

	private final Loops loops;
	private final List<Body> bodies = new CopyOnWriteArrayList<>();
	private volatile Ear ear;
	private volatile boolean still;
	/** Time of the game at which the next sample is heard. */
	private double head = Double.NaN;
	/** How far this is behind the game, on an average. */
	private double lag;
	private int place;
	private final double buffered;
	private final float[] part = new float[BLOCK], sum = new float[BLOCK], left = new float[BLOCK], right = new float[BLOCK], echo = new float[BLOCK];
	private final float[] want = new float[5];
	/** What the engine was like when the sound left it, and the way from there to the ear. */
	private final double[] then = new double[Body.SIZE];
	private double dx, dy, dz, r;
	/** The land around gives some of it back. */
	private final float[][] hills = {new float[1687], new float[2143], new float[2671], new float[3229]};
	private final int[] hill = new int[4];
	private final float[] damp = new float[4], given = new float[4];
	private float send1, send2, send3, calm = 1, strength;

	/** @param buffered seconds from the moment in which something is calculated until it is heard */
	public AirSynth(Loops loops, double buffered) {
		this.loops = loops;
		this.buffered = buffered;
	}

	/** Makes a loop as loud as all the others, and lets it end with its first sample once more. */
	public static float[] even(float[] loop) {
		double sum = 0;
		for (float v : loop) sum += v * v;
		float k = (float) (0.22 / Math.sqrt(sum / loop.length + 1e-12));
		float[] out = new float[loop.length + 1];
		for (int i = 0; i <= loop.length; i++) out[i] = loop[i % loop.length] * k;
		return out;
	}

	public void listen(Ear ear) {
		this.ear = ear;
	}

	/** Time stands still, and nothing moves on. */
	public void pause(boolean still) {
		this.still = still;
	}

	public void add(Body body) {
		bodies.add(body);
	}

	public void clear() {
		bodies.clear();
	}

	/** Whether nothing is left that could be heard. */
	public boolean silent() {
		return bodies.isEmpty() && strength < 1e-4F;
	}

	/** How loud everything together was a moment ago. */
	public float strength() {
		return strength;
	}

	/** The next samples, left and right in turn, 16 bits each. */
	public void render(ByteBuffer out, int blocks) {
		for (int n = 0; n < blocks; n++) {
			block();
			put(out);
		}
	}

	/** One block of a given time, for those who listen without the game. */
	void test(Ear e, double from, double to, boolean jump, ByteBuffer out) {
		Arrays.fill(left, 0);
		Arrays.fill(right, 0);
		Arrays.fill(echo, 0);
		mix(e, from, to, jump);
		finish(e);
		put(out);
	}

	private void put(ByteBuffer out) {
		for (int i = 0; i < BLOCK; i++) {
			out.putShort((short) Math.round(soft(left[i]) * 32600));
			out.putShort((short) Math.round(soft(right[i]) * 32600));
		}
	}

	private static float soft(float x) {
		if (x > 3) return 1;
		if (x < -3) return -1;
		float q = x * x;
		return x * (27 + q) / (27 + 9 * q);
	}

	private void block() {
		Arrays.fill(left, 0);
		Arrays.fill(right, 0);
		Arrays.fill(echo, 0);
		Ear e = ear;
		if (e != null && !still) {
			double now = e.time + (System.nanoTime() - e.nano) * 1e-9 + buffered, step = (double) BLOCK / RATE, off = now - head;
			boolean jump = !(Math.abs(off) < 0.3);
			if (jump) {
				head = now;
				off = lag = 0;
			}
			// the clock of the game and that of the sound card never agree completely. Nobody hears how one follows the other, as long as it does so slowly
			lag += (off - lag) * 0.02;
			double next = head + step * (1 + Math.clamp(lag * 0.4, -0.03, 0.03));
			mix(e, head, next, jump);
			head = next;
		}
		finish(e);
	}

	/** One block for a given time. @param jump whether what is heard has nothing to do with the block before */
	private void mix(Ear e, double from, double to, boolean jump) {
		if (e.place != place) jump = true;
		place = e.place;
		List<Body> heard = bodies, gone = null;
		if (bodies.size() > MOST) {
			heard = new ArrayList<>(bodies);
			heard.sort((a, b) -> Float.compare(b.loudness, a.loudness));
		}
		int n = 0;
		for (Body b : heard) {
			if (b.first == Long.MAX_VALUE ? b.ended() : sound(b, e, from, to, jump, n++ < MOST)) (gone == null ? gone = new ArrayList<>() : gone).add(b);
		}
		if (gone != null) bodies.removeAll(gone);
	}

	/** When the sound left that arrives at a time. It also finds out what the engine was like then. @param guess a time from which it looks */
	private double leave(Body b, Ear e, double time, boolean ground, double guess, int steps) {
		double since = Math.min(time - e.time, 0.6), x = e.x + e.vx * since, y = e.y + e.vy * since, z = e.z + e.vz * since, sent = guess;
		for (int i = 0; i < steps; i++) {
			b.find(sent, then);
			dx = x - then[0];
			dy = y - (ground ? 2 * e.ground - then[1] : then[1]);
			dz = z - then[2];
			r = Math.max(0.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
			double better = time - r / SOUND;
			if (Math.abs(better - sent) < 1e-7) break;
			sent = better;
		}
		return sent;
	}

	/** @return whether nothing will ever come from it again */
	private boolean sound(Body b, Ear e, double from, double to, boolean jump, boolean loud) {
		double step = to - from, far = 0, px = 0, py = 0, pz = 0;
		boolean any = false, over = false;
		Arrays.fill(sum, 0);
		for (int w = 0; w < 2; w++) {
			boolean ground = w == 1;
			Way way = ground ? b.ground : b.straight;
			// what comes back from the ground is heard close to it only
			double back = ground ? 0.62 * Math.clamp((70 - e.y + e.ground) / 50, 0, 1) : 1;
			if (ground && (back <= 0 || e.glass || far > 900)) {
				way.live = false;
				continue;
			}
			double guess = way.sent + way.rate * step, before = way.sent, sent = way.live && !jump ? leave(b, e, to, ground, guess, 5) : 0;
			if (!way.live || jump || Math.abs(sent - guess) > 0.1) {
				// it begins here
				before = leave(b, e, from, ground, from - far / SOUND, 24);
				b.find(before, then);
				way.whine = then[10];
				way.roar = then[11];
				sent = leave(b, e, to, ground, before + step, 24);
				way.rate = Math.clamp((sent - before) / step, 0.1, 4);
				way.live = true;
				Arrays.fill(way.gain, 0);
			} else {
				// small corrections must not be heard as a change of pitch
				double error = sent - guess;
				sent = guess + 0.5 * error;
				way.rate = Math.clamp(way.rate + 0.1 * error / step, 0.1, 4);
			}
			way.sent = sent;
			b.find(sent, then);
			double whine = way.whine, roar = way.roar, c = (dx * then[3] + (ground ? -dy : dy) * then[4] + dz * then[5]) / r;
			way.whine = then[10];
			way.roar = then[11];
			boolean there = loud && sent < b.end && (b.kind != Kind.ROCKET || sent > b.first * TICK);
			gains(b, r, c, there ? b.share * back * b.kind.loud : 0);
			if (!ground) {
				far = r;
				px = -dx / r;
				py = -dy / r;
				pz = -dz / r;
				over = sent > b.end + 0.3;
				b.loudness = Math.max(want[0], want[1]) + want[3];
			}
			double low = Math.min(18000 / (1 + Math.pow(r / 130, 1.35)), ground ? 5200 : 18000);
			if (e.glass) low = Math.min(low, 620);
			else if (e.open < 1) low = Math.min(low, 700 + 15000 * e.open * e.open);
			any |= run(b, way, whine, roar, before, (float) low);
		}
		if (any) ears(b, e, far, px, py, pz, (float) (Math.clamp(far / 260, 0.25, 1) * (e.glass ? 0.3 : 1)));
		else b.left = b.right = 0;
		return over;
	}

	private static double smooth(double x, double a, double b) {
		double k = Math.clamp((x - a) / (b - a), 0, 1);
		return k * k * (3 - 2 * k);
	}

	/** How loud every part of it is. @param c 1 when it comes straight at the ear, -1 when it flies away from it */
	private void gains(Body b, double r, double c, double k) {
		double near = b.kind.near, spread = Math.pow(near / Math.max(r, near), 0.86) * k;
		// the compressor is heard in front of it, the torn air behind
		double ahead = 0.07 + 0.93 * smooth(c, -0.55, 0.9), behind = 0.17 + 0.83 * smooth(-c, -0.75, 0.5) * (1 - 0.22 * smooth(-c, 0.86, 1));
		if (b.kind == Kind.ROCKET) {
			want[0] = (float) (0.9 * spread * then[7]);
			want[1] = (float) (0.5 * spread * then[7] * behind);
			want[2] = want[3] = want[4] = 0;
			return;
		}
		want[0] = (float) (0.58 * then[6] * ahead * spread * Math.exp(-r / 420));
		want[1] = (float) (then[7] * behind * spread);
		want[2] = (float) (0.85 * then[8] * behind * spread * Math.exp(-r / 1100));
		// a cannon rips close to it, and from far away only its blows arrive
		double gun = then[9] * k;
		want[3] = (float) (0.95 * gun * Math.pow(14 / Math.max(r, 14), 0.78) * Math.exp(-r / 560));
		want[4] = (float) (gun * Math.pow(30 / Math.max(r, 30), 0.72) * Math.min(1, r / 160));
	}

	/** Plays the loops along this way and takes away what the air has swallowed. */
	private boolean run(Body b, Way way, double whine, double roar, double sent, float low) {
		float[] g = way.gain;
		float all = 0;
		for (int i = 0; i < 5; i++) all += g[i] + want[i];
		if (all < 2e-4F) {
			Arrays.fill(g, 0);
			return false;
		}
		boolean big = b.kind == Kind.BIG, rocket = b.kind == Kind.ROCKET;
		float[] one = rocket ? loops.rocket : big ? loops.whineBig : loops.whine, two = big ? loops.roarBig : loops.roar;
		layer(one, whine, way.whine, b.key, g, 0);
		layer(two, roar, way.roar, 1, g, 1);
		layer(loops.crackle, roar, way.roar, 1, g, 2);
		layer(loops.gun, sent, way.sent, 1, g, 3);
		layer(loops.gunFar, sent, way.sent, 1, g, 4);
		// everything of this way goes through one filter
		float f = (float) Math.tan(Math.PI * Math.min(low, 19000) / RATE), k = 1.5F, a1 = 1 / (1 + f * (f + k)), a2 = f * a1, a3 = f * a2, s1 = way.one, s2 = way.two;
		for (int i = 0; i < BLOCK; i++) {
			float v3 = part[i] - s2, v1 = a1 * s1 + a2 * v3, v2 = s2 + a2 * s1 + a3 * v3;
			s1 = 2 * v1 - s1;
			s2 = 2 * v2 - s2;
			sum[i] += v2;
			part[i] = 0;
		}
		way.one = Math.abs(s1) < 1e-15F ? 0 : s1;
		way.two = Math.abs(s2) < 1e-15F ? 0 : s2;
		return true;
	}

	/** Adds a loop that runs from one of its seconds to another. */
	private void layer(float[] loop, double from, double to, double key, float[] gain, int n) {
		float g = gain[n], up = (want[n] - g) / BLOCK;
		gain[n] = want[n];
		if (loop == null || g < 1e-5F && want[n] < 1e-5F) return;
		int size = loop.length - 1;
		double at = from * key * loops.rate % size, step = (to - from) * key * loops.rate / BLOCK;
		if (at < 0) at += size;
		if (!(Math.abs(step) < 8)) step = 1;
		for (int i = 0; i < BLOCK; i++) {
			int k = (int) at;
			float q = (float) (at - k), v = loop[k];
			part[i] += (v + (loop[k + 1] - v) * q) * g;
			g += up;
			at += step;
			if (at >= size) at -= size;
			else if (at < 0) at += size;
		}
	}

	/** Two ears: the one on the other side hears it a little later, quieter and duller. */
	private void ears(Body b, Ear e, double far, double px, double py, double pz, float wet) {
		float side = (float) Math.clamp((px * e.rx + py * e.ry + pz * e.rz) * Math.min(1, far / 9), -1, 1);
		double turn = (side * 0.52 + 1) * Math.PI / 4;
		float l = (float) Math.cos(turn) * 1.2F, r = (float) Math.sin(turn) * 1.2F, early = Math.max(0, side) * 28, late = Math.max(0, -side) * 28, dullL = 1 - 0.72F * Math.max(0, side), dullR = 1 - 0.72F * Math.max(0, -side);
		float gl = b.left, gr = b.right, dl = b.early, dr = b.late, ul = (l - gl) / BLOCK, ur = (r - gr) / BLOCK, vl = (early - dl) / BLOCK, vr = (late - dr) / BLOCK, pl = b.lowL, pr = b.lowR;
		float[] line = b.line;
		int at = b.at;
		for (int i = 0; i < BLOCK; i++) {
			line[at] = sum[i];
			int k = (int) dl, j = (int) dr;
			float q = dl - k, w = dr - j, a = line[at - k & 127], c = line[at - j & 127];
			a += (line[at - k - 1 & 127] - a) * q;
			c += (line[at - j - 1 & 127] - c) * w;
			pl += (a - pl) * dullL;
			pr += (c - pr) * dullR;
			left[i] += pl * gl;
			right[i] += pr * gr;
			echo[i] += sum[i] * wet;
			gl += ul;
			gr += ur;
			dl += vl;
			dr += vr;
			at = at + 1 & 127;
		}
		b.at = at;
		b.left = l;
		b.right = r;
		b.early = early;
		b.late = late;
		b.lowL = pl;
		b.lowR = pr;
	}

	/** What the land gives back, and not louder than an ear can stand. */
	private void finish(Ear e) {
		float open = e == null ? 1 : e.open, back = 0.34F + 0.2F * (1 - open), sum = 0;
		for (int i = 0; i < BLOCK; i++) {
			// only the low part of it comes back
			send1 += (echo[i] - send1) * 0.11F;
			send2 += (send1 - send2) * 0.11F;
			send3 += (send2 - send3) * 0.012F;
			float in = send2 - send3, all = 0;
			for (int h = 0; h < 4; h++) {
				damp[h] += (hills[h][hill[h]] - damp[h]) * 0.3F;
				given[h] = damp[h];
				all += damp[h];
			}
			for (int h = 0; h < 4; h++) {
				hills[h][hill[h]] = in + (given[h] - all * 0.5F) * 0.86F;
				if (++hill[h] == hills[h].length) hill[h] = 0;
			}
			float l = left[i] + (given[0] + given[2]) * back, r = right[i] + (given[1] + given[3]) * back;
			sum += l * l + r * r;
			left[i] = l;
			right[i] = r;
		}
		if (!(sum < 1e9F)) sum = reset();
		float now = (float) Math.sqrt(sum / (2 * BLOCK));
		strength += (now - strength) * (now > strength ? 0.5F : 0.02F);
		// the ear closes itself a little
		float gain = strength > 0.34F ? (float) Math.pow(0.34F / strength, 0.6) : 1, up = (gain - calm) / BLOCK;
		for (int i = 0; i < BLOCK; i++) {
			calm += up;
			left[i] *= calm * 1.5F;
			right[i] *= calm * 1.5F;
		}
		calm = gain;
	}

	/** Something went wrong: silence instead of noise. */
	private float reset() {
		Arrays.fill(left, 0);
		Arrays.fill(right, 0);
		for (float[] line : hills) Arrays.fill(line, 0);
		Arrays.fill(damp, 0);
		send1 = send2 = send3 = strength = 0;
		for (Body b : bodies) {
			b.straight.live = b.ground.live = false;
			b.straight.one = b.straight.two = b.ground.one = b.ground.two = b.lowL = b.lowR = 0;
			Arrays.fill(b.line, 0);
		}
		return 0;
	}
}
