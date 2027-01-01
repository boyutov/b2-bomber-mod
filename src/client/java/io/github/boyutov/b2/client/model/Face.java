package io.github.boyutov.b2.client.model;

import io.github.boyutov.b2.client.render.PersonState;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import net.minecraft.util.Mth;

/** Brows, lids, eyes and mouth of somebody: small planes in front of his head that move. */
public final class Face {
	/** Inner and outer end of the brows, upper and lower lids, corners of the mouth, its width, how large the eyes are, how far the mouth stays open, tears, one brow higher than the other. */
	static final int BROW_IN = 0, BROW_OUT = 1, LID = 2, LOW = 3, SMILE = 4, WIDE = 5, EYE = 6, PART = 7, TEAR = 8, ODD = 9, SIZE = 10;

	private static float[] of(Mood m) {
		return switch (m) {
			case CALM -> v(0, 0, 0.13F, 0, 0.05F, 1, 1, 0, 0, 0);
			case SMILE -> v(0.14F, 0.12F, 0.15F, 0.20F, 0.62F, 1.12F, 1, 0, 0, 0);
			case GRIN -> v(0.16F, 0.22F, 0.18F, 0.26F, 0.95F, 1.26F, 1, 0.22F, 0, 0.12F);
			case LAUGH -> v(0.28F, 0.30F, 0.62F, 0.34F, 1, 1.32F, 1, 0.62F, 0, 0);
			case TENDER -> v(0.24F, 0.02F, 0.26F, 0.14F, 0.44F, 1.02F, 1, 0, 0, 0);
			case SLY -> v(-0.10F, 0.18F, 0.34F, 0.12F, 0.50F, 1.05F, 1, 0, 0, 0.42F);
			case SAD -> v(0.42F, -0.16F, 0.30F, 0, -0.55F, 0.92F, 1, 0, 0, 0);
			case CRY -> v(0.62F, -0.18F, 0.40F, 0.24F, -0.85F, 1.04F, 1, 0.16F, 1, 0);
			case WORRY -> v(0.36F, 0.02F, 0.06F, 0, -0.28F, 0.94F, 1.05F, 0, 0, 0);
			case FEAR -> v(0.66F, 0.02F, -0.08F, 0, -0.75F, 1.06F, 1.22F, 0.24F, 0, 0);
			case SURPRISE -> v(0.50F, 0.56F, -0.10F, 0, 0, 0.82F, 1.20F, 0.45F, 0, 0);
			case ANGRY -> v(-0.46F, 0.12F, 0.22F, 0.10F, -0.50F, 1.05F, 1, 0, 0, 0);
			case STERN -> v(-0.26F, -0.02F, 0.27F, 0.04F, -0.24F, 0.98F, 1, 0, 0, 0);
			case TIRED -> v(0.06F, -0.12F, 0.46F, 0.04F, -0.10F, 0.95F, 1, 0, 0, 0);
			case FOCUS -> v(-0.20F, -0.05F, 0.25F, 0.10F, -0.06F, 0.92F, 1, 0, 0, 0);
			case PAIN -> v(0.30F, -0.26F, 0.62F, 0.35F, -0.80F, 1.18F, 1, 0.30F, 0, 0);
			case ASLEEP -> v(0, -0.05F, 1, 0, 0.05F, 1, 1, 0, 0, 0);
		};
	}

	private static float[] v(float... v) {
		return v;
	}

	/** Lets a face go to another mood. @param k how much of the way */
	public static void to(float[] face, Mood mood, float k) {
		float[] v = of(mood);
		for (int i = 0; i < SIZE; i++) face[i] = Mth.lerp(k, face[i], v[i]);
	}

	public static float[] calm() {
		return of(Mood.CALM).clone();
	}

	/** How far the lids are closed by blinking, 0 to 1. Everybody has a rhythm of his own. */
	public static float blink(float t, int id) {
		float span = 74 + id * 7 % 23, n = (t + id * 31) / span;
		int i = Mth.floor(n);
		// not always at the same moment, and now and then twice
		float at = (n - i) * span - 8 - Math.floorMod(i * 7919 + id, 40), again = Math.floorMod(i + id, 4) == 0 ? at - 7 : -1;
		return Math.max(lid(at), lid(again));
	}

	private static float lid(float at) {
		return at < 0 || at > 5 ? 0 : at < 1.6F ? at / 1.6F : 1 - (at - 1.6F) / 3.4F;
	}

	static void draw(Body b, PersonState s, Look look) {
		float[] f = s.face;
		float blink = s.blink, z = Body.FACE;
		// ---- eyes
		float w = look.eyeWide, h = look.eyeHigh * (1 + (f[EYE] - 1) * 0.8F), y = look.eyeY, half = h / 2;
		float closed = Mth.clamp(Math.max(f[LID] + (1 - f[LID]) * blink, 0), 0, 1), low = Mth.clamp(f[LOW] * 0.6F, 0, 0.45F) * (1 - blink * 0.4F);
		for (int i = -1; i <= 1; i += 2) {
			float x = i * look.eyeX, top = y + half, bottom = y - half, line = top - closed * h * (1 - low), under = bottom + low * h;
			if (line - under > 0.06F) {
				b.plane(x - w / 2, under, x + w / 2, line, z, look.white, 1);
				// where he looks; the eyes are there before the head
				float ix = x + s.eyeX * (w - look.irisWide) * 0.42F + look.cross * -i * 0.10F, iy = y + s.eyeY * 0.22F * h, small = 1 - Math.max(0, f[EYE] - 1.04F) * 1.5F, iw = look.irisWide / 2 * small, ih = Math.min(h, look.irisWide * 1.25F) / 2 * small;
				float it = Math.min(iy + ih, line), ib = Math.max(iy - ih, under);
				if (it > ib) {
					b.plane(ix - iw, ib, ix + iw, it, z + 0.03F, look.iris, 1);
					float pw = iw * 0.46F, pt = Math.min(iy + ih * 0.52F, line), pb = Math.max(iy - ih * 0.50F, under);
					if (pt > pb) b.plane(ix - pw, pb, ix + pw, pt, z + 0.05F, look.pupil, 1);
					float gt = Math.min(iy + ih * 0.86F, line), gb = iy + ih * 0.28F;
					if (gt > gb) b.plane(ix + iw * 0.10F, gb, ix + iw * 0.62F, gt, z + 0.07F, look.white, 2);
				}
			}
			// the lids, and the line of the lashes along the upper one
			if (closed > 0.01F) b.plane(x - w / 2 - 0.03F, line, x + w / 2 + 0.03F, top + 0.06F, z + 0.09F, look.lid, 1);
			if (low > 0.01F) b.plane(x - w / 2, bottom - 0.04F, x + w / 2, under, z + 0.09F, look.lid, 1);
			float lash = look.lashes ? 0.26F : 0.17F;
			b.plane(x - w / 2 - 0.06F, line - lash * 0.35F, x + w / 2 + 0.06F, line + lash * 0.65F, z + 0.11F, look.lash, 1);
			if (look.lashes) {
				float o = i > 0 ? x + w / 2 : x - w / 2;
				b.plane(Math.min(o, o + i * 0.28F), line - 0.05F, Math.max(o, o + i * 0.28F), line + 0.30F, z + 0.10F, look.lash, 1);
			}
			// ---- brow: two ends that go up and down
			float raise = look.browGap + s.brows * 0.22F + (i > 0 ? f[ODD] : 0), in = raise + f[BROW_IN] * 1.25F, out = raise + f[BROW_OUT] * 1.25F, x0 = x - i * look.browWide * 0.46F, x1 = x + i * look.browWide * 0.56F, by = y + look.eyeHigh / 2;
			b.slant(x0, by + in, x1, by + out, look.browHigh, look.browHigh * 0.72F, z + 0.16F, look.brow);
			if (f[TEAR] > 0.05F) {
				float run = Mth.frac(s.ageInTicks / 46 + i * 0.23F), ty = bottom - 2.6F * run * run;
				b.plane(x - 0.12F, ty - 0.34F, x + 0.16F, ty + 0.12F, z + 0.12F, look.tear, 2);
				b.plane(x - w * 0.42F, bottom - 0.02F, x + w * 0.42F, bottom + 0.16F * f[TEAR], z + 0.12F, look.tear, 2);
			}
		}
		// ---- mouth: four columns whose ends follow the smile
		float open = Mth.clamp(Math.max(s.mouth * 1.05F, f[PART]), 0, 1), smile = f[SMILE] * (1 - 0.35F * s.mouth), mw = look.mouthWide * f[WIDE] * (1 - 0.16F * open * (1 - Math.max(0, smile))), my = look.mouthY + 0.25F * open;
		int n = 6;
		float[] x = new float[n + 1], up = new float[n + 1], down = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float k = i / (float) n * 2 - 1;
			x[i] = k * mw / 2;
			// somebody who is glad opens it below, somebody who suffers above: the corners stay down, and the upper lip is the arch
			float sad = Mth.clamp(-smile, 0, 1), curve = smile * (0.62F + 0.30F * sad) * (k * k - 0.35F), arch = open * look.mouthHigh;
			up[i] = my + curve + 0.07F - sad * arch * 0.45F * k * k;
			down[i] = Mth.lerp(sad, up[i] - 0.15F - arch * (1 - k * k * k * k * 0.85F) * (1 - 0.25F * Math.max(0, smile) * k * k), my - 0.35F * 0.62F * smile - 0.10F - arch * (0.94F - 0.10F * k * k));
		}
		for (int i = 0; i < n; i++) {
			b.strip(x[i], x[i + 1], down[i], down[i + 1], up[i], up[i + 1], z + 0.02F, look.inside);
			if (open > 0.12F) {
				// teeth above, tongue below
				float t0 = Math.min(0.36F, (up[i] - down[i]) * 0.42F), t1 = Math.min(0.36F, (up[i + 1] - down[i + 1]) * 0.42F);
				if (i > 0 && i < n - 1) b.strip(x[i], x[i + 1], up[i] - t0, up[i + 1] - t1, up[i], up[i + 1], z + 0.04F, look.teeth);
				if (i > 1 && i < n - 2 && open > 0.35F) b.strip(x[i], x[i + 1], down[i], down[i + 1], down[i] + 0.30F * open, down[i + 1] + 0.30F * open, z + 0.04F, look.tongue);
			}
			b.strip(x[i], x[i + 1], up[i], up[i + 1], up[i] + look.lips, up[i + 1] + look.lips, z + 0.05F, look.lip);
			b.strip(x[i], x[i + 1], down[i] - look.lips * 1.3F, down[i + 1] - look.lips * 1.3F, down[i], down[i + 1], z + 0.05F, look.lip);
		}
	}
}
