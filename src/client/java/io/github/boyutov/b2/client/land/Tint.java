package io.github.boyutov.b2.client.land;

/** Colours are mixed as light, not as numbers: the average of black and white is a light grey, as in the small pictures of the game's own textures. */
final class Tint {
	private static final float[] LIGHT = new float[256];
	private static final byte[] NUMBER = new byte[4097];

	static {
		for (int i = 0; i < 256; i++) LIGHT[i] = (float) Math.pow(i / 255.0, 2.2);
		for (int i = 0; i <= 4096; i++) NUMBER[i] = (byte) Math.round(Math.pow(i / 4096.0, 1 / 2.2) * 255);
	}

	private Tint() {
	}

	/** The light of one part of a colour; the part is 16 for red, 8 for green, 0 for blue. */
	static float light(int rgb, int part) { return LIGHT[rgb >> part & 255]; }

	static int color(float red, float green, float blue) { return number(red) << 16 | number(green) << 8 | number(blue); }

	private static int number(float light) { return NUMBER[Math.max(0, Math.min(4096, Math.round(light * 4096)))] & 255; }

	static int mix(int a, int b, float share) {
		if (share <= 0) return a;
		if (share >= 1) return b;
		return color(between(a, b, 16, share), between(a, b, 8, share), between(a, b, 0, share));
	}

	private static float between(int a, int b, int part, float share) { return light(a, part) + (light(b, part) - light(a, part)) * share; }

	/** A part of the second colour shines through the first one. */
	static int add(int a, int b, float share) {
		return Math.min(255, (a >> 16 & 255) + Math.round((b >> 16 & 255) * share)) << 16 | Math.min(255, (a >> 8 & 255) + Math.round((b >> 8 & 255) * share)) << 8 | Math.min(255, (a & 255) + Math.round((b & 255) * share));
	}

	/** The numbers themselves are made smaller, as the game does with its shades. */
	static int shade(int rgb, float by) {
		return Math.min(255, Math.round((rgb >> 16 & 255) * by)) << 16 | Math.min(255, Math.round((rgb >> 8 & 255) * by)) << 8 | Math.min(255, Math.round((rgb & 255) * by));
	}
}
