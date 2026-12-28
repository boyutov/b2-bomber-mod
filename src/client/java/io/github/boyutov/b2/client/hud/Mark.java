package io.github.boyutov.b2.client.hud;

import java.util.function.Consumer;

/** The symbols of the instruments: thin drawings, 64 units wide. */
enum Mark {
	/** Where the aircraft really flies. */
	PATH(p -> p.circle(0, 0, 9).line(-9, 0, -26, 0).line(9, 0, 26, 0).line(0, -9, 0, -18)),
	/** Where the pilot wants to fly. */
	AIM(p -> {
		for (int i = 0; i < 4; i++) p.arc(20, i * 90 + 22, i * 90 + 68);
		p.disc(0, 0, 2.2F);
	}),
	NOSE(p -> p.path(-26, 0, -11, 0, 0, 10, 11, 0, 26, 0)),
	DIAMOND(p -> p.loop(0, -22, 22, 0, 0, 22, -22, 0)),
	/** Where the bombs would fall. */
	PIP(p -> p.circle(0, 0, 23).disc(0, 0, 2.6F).line(-23, 0, -15, 0).line(23, 0, 15, 0).line(0, -23, 0, -15).line(0, 23, 0, 15)),
	TRIANGLE(p -> p.loop(0, -18, 17, 13, -17, 13)),
	SQUARE(p -> p.loop(-13, -13, 13, -13, 13, 13, -13, 13)),
	DOT(p -> p.disc(0, 0, 12)),
	RUNWAY(p -> p.loop(-8, -27, 8, -27, 8, 27, -8, 27).line(0, -18, 0, -10).line(0, -4, 0, 4).line(0, 10, 0, 18)),
	ARROW(p -> p.path(-13, 9, 0, -10, 13, 9)),
	/** Points at the middle of the scale above it. */
	CARET(p -> p.path(-9, 7, 0, -6, 9, 7)),
	EJECT(p -> p.loop(0, -22, 19, 7, -19, 7).line(-19, 18, 19, 18)),
	CROSS(p -> p.line(-28, 0, -7, 0).line(7, 0, 28, 0).line(0, -28, 0, -7).line(0, 7, 0, 28)),
	STAR(p -> p.fill(star()).loop(star())),
	NO_STAR(p -> p.loop(star())),
	CHECK(p -> p.path(-18, 1, -6, 14, 19, -14)),
	HOME(p -> p.path(-24, 1, 0, -21, 24, 1).path(-16, 0, -16, 20, 16, 20, 16, 0)),
	/** Where the rounds of the cannon go. */
	GUN(p -> p.line(-27, 0, -13, 0).line(13, 0, 27, 0).line(0, 13, 0, 27).disc(0, 0, 1.8F)),
	LEAD(p -> p.circle(0, 0, 25)),
	HIT(p -> p.line(-14, -14, -25, -25).line(14, -14, 25, -25).line(14, 14, 25, 25).line(-14, 14, -25, 25)),
	BOMBER(p -> p.fill(Outline.BOMBER.whole(27))),
	FIGHTER(p -> p.fill(Outline.FIGHTER.whole(27))),
	SUKHOI(p -> p.fill(Outline.SUKHOI.whole(27)));

	final Consumer<Pen> drawing;

	Mark(Consumer<Pen> drawing) {
		this.drawing = drawing;
	}

	private static float[] star() {
		float[] p = new float[20];
		for (int i = 0; i < 10; i++) {
			double r = i % 2 == 0 ? 24 : 10, w = i * Math.PI / 5;
			p[i * 2] = (float) (r * Math.sin(w));
			p[i * 2 + 1] = (float) (2 - r * Math.cos(w));
		}
		return p;
	}
}
