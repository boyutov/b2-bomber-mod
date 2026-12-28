package io.github.boyutov.b2.client.hud;

import java.util.function.DoubleUnaryOperator;
import net.minecraft.util.Mth;

/** Paints thin lines and filled shapes with smooth edges, by the distance of every pixel from them. */
final class Pen {
	/** Pixels from the left to the right and from the top to the bottom of the picture. */
	final int size;
	final float[] cover;
	/** Pixels for one unit of the drawing, whose middle is 0, 0, and half the width of a line, pixels. */
	private final float scale, half;

	Pen(int size, float scale, float line) {
		this.size = size;
		this.scale = scale;
		half = line / 2;
		cover = new float[size * size];
	}

	private interface Distance {
		/** @return pixels outside the shape, negative inside */
		float at(float x, float y);
	}

	/** Paints whatever lies within a box, given in units. */
	private void paint(float x0, float y0, float x1, float y1, Distance distance) {
		float middle = size / 2F, more = half + 1;
		int a = Math.max(0, Mth.floor(middle + x0 * scale - more)), b = Math.min(size, Mth.ceil(middle + x1 * scale + more)), c = Math.max(0, Mth.floor(middle + y0 * scale - more)), d = Math.min(size, Mth.ceil(middle + y1 * scale + more));
		for (int j = c; j < d; j++) {
			for (int i = a; i < b; i++) {
				float k = Mth.clamp(0.5F - distance.at(i + 0.5F - middle, j + 0.5F - middle), 0, 1);
				if (k > cover[j * size + i]) cover[j * size + i] = k;
			}
		}
	}

	private static float toLine(float x, float y, float x0, float y0, float x1, float y1) {
		float dx = x1 - x0, dy = y1 - y0, l = dx * dx + dy * dy, k = l == 0 ? 0 : Mth.clamp(((x - x0) * dx + (y - y0) * dy) / l, 0, 1);
		return (float) Math.hypot(x - x0 - dx * k, y - y0 - dy * k);
	}

	Pen line(float x0, float y0, float x1, float y1) {
		paint(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1), (x, y) -> toLine(x, y, x0 * scale, y0 * scale, x1 * scale, y1 * scale) - half);
		return this;
	}

	/** Lines from point to point. */
	Pen path(float... p) {
		for (int i = 0; i + 3 < p.length; i += 2) line(p[i], p[i + 1], p[i + 2], p[i + 3]);
		return this;
	}

	/** The same and back to the beginning. */
	Pen loop(float... p) {
		return path(p).line(p[p.length - 2], p[p.length - 1], p[0], p[1]);
	}

	Pen circle(float cx, float cy, float r) {
		paint(cx - r, cy - r, cx + r, cy + r, (x, y) -> Math.abs((float) Math.hypot(x - cx * scale, y - cy * scale) - r * scale) - half);
		return this;
	}

	/** Part of a circle around the middle; degrees, 0 at the right, clockwise. */
	Pen arc(float r, float from, float to) {
		int n = Math.max(2, Mth.ceil((to - from) / 6));
		float[] p = new float[n * 2 + 2];
		for (int i = 0; i <= n; i++) {
			double w = Math.toRadians(from + (to - from) * i / n);
			p[i * 2] = r * (float) Math.cos(w);
			p[i * 2 + 1] = r * (float) Math.sin(w);
		}
		return path(p);
	}

	Pen disc(float cx, float cy, float r) {
		paint(cx - r, cy - r, cx + r, cy + r, (x, y) -> (float) Math.hypot(x - cx * scale, y - cy * scale) - r * scale);
		return this;
	}

	/** A filled shape. */
	Pen fill(float... p) {
		float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
		for (int i = 0; i < p.length; i += 2) {
			x0 = Math.min(x0, p[i]);
			x1 = Math.max(x1, p[i]);
			y0 = Math.min(y0, p[i + 1]);
			y1 = Math.max(y1, p[i + 1]);
		}
		paint(x0, y0, x1, y1, (x, y) -> {
			float least = Float.MAX_VALUE;
			boolean inside = false;
			for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
				float ax = p[i] * scale, ay = p[i + 1] * scale, bx = p[j] * scale, by = p[j + 1] * scale;
				least = Math.min(least, toLine(x, y, ax, ay, bx, by));
				if (ay > y != by > y && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside;
			}
			return inside ? -least : least;
		});
		return this;
	}

	/** A soft copy of a picture that lies under it as a shadow. @param margin pixels by which it is larger on every side */
	static float[] soften(float[] cover, int w, int h, float blur, int margin, float strength) {
		int n = Mth.ceil(blur * 2.6F), width = w + margin * 2, height = h + margin * 2;
		float[] bell = new float[n * 2 + 1], across = new float[width * height], out = new float[width * height];
		float sum = 0;
		for (int i = -n; i <= n; i++) sum += bell[i + n] = (float) Math.exp(-i * i / (2 * blur * blur));
		for (int i = 0; i < bell.length; i++) bell[i] /= sum;
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				float c = cover[j * w + i];
				if (c > 0) for (int k = -n; k <= n; k++) if (i + margin + k >= 0 && i + margin + k < width) across[(j + margin) * width + i + margin + k] += c * bell[k + n];
			}
		}
		for (int j = 0; j < height; j++) {
			for (int i = 0; i < width; i++) {
				float c = across[j * width + i];
				if (c > 0) for (int k = -n; k <= n; k++) if (j + k >= 0 && j + k < height) out[(j + k) * width + i] += c * bell[k + n];
			}
		}
		for (int i = 0; i < out.length; i++) out[i] = Math.min(1, out[i] * strength);
		return out;
	}

	/** Fades the picture. @param by how much is left at a distance from the middle, 1 at the edge */
	void fade(DoubleUnaryOperator by) {
		for (int j = 0; j < size; j++) for (int i = 0; i < size; i++) cover[j * size + i] *= (float) by.applyAsDouble(Math.hypot(i + 0.5 - size / 2.0, j + 0.5 - size / 2.0) / (size / 2.0));
	}
}
