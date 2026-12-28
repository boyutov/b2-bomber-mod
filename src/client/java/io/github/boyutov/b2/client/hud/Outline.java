package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.SukhoiEntity;
import java.util.function.Consumer;

/** The aircraft from above: the right half from the nose to the tail, in metres from the middle, divided into the parts that can be damaged. */
enum Outline {
	BOMBER(26.3F, new float[] {0, -10.5F, 5, -7}, new float[] {5, -7, 26.2F, 7.7F, 22.1F, 10.5F, 13.4F, 4.5F, 8.6F, 7.8F}, new float[] {8.6F, 7.8F, 6.8F, 9, 3.9F, 7.1F}, new float[] {3.9F, 7.1F, 0, 9.8F}),
	FIGHTER(11.2F, new float[] {0, -11.2F, 0.8F, -6.9F, 1, -3.8F}, new float[] {1, -3.8F, 2.05F, -2.6F, 2.1F, -1.6F, 3.3F, 1.4F, 7.1F, 5.4F, 7.4F, 6.1F, 7, 7.2F, 2.8F, 7.7F}, new float[] {2.8F, 7.7F, 2.8F, 9.4F, 1.7F, 8.9F, 1.4F, 10.7F, 0.2F, 10.7F}, new float[] {0.2F, 10.7F, 0, 11.2F}),
	SUKHOI(10.1F, new float[] {0, -10, 0.7F, -8, 1, -4}, new float[] {1, -4, 2.5F, -2.2F, 3.2F, 0.1F, 7.1F, 4.6F, 7.1F, 5.5F, 3.8F, 6.5F, 5.1F, 8, 4.8F, 8.8F, 2.5F, 9.3F, 2.2F, 7.6F}, new float[] {2.2F, 7.6F, 1.9F, 8.7F, 1, 8.7F, 0.8F, 7.6F}, new float[] {0.8F, 7.6F, 0, 10});

	static final int HULL = 0, WING = 1, ENGINE = 2;
	/** Metres from the middle to the farthest point. */
	private final float reach;
	private final float[] nose, wing, engine, tail;

	Outline(float reach, float[] nose, float[] wing, float[] engine, float[] tail) {
		this.reach = reach;
		this.nose = nose;
		this.wing = wing;
		this.engine = engine;
		this.tail = tail;
	}

	static Outline of(B2Entity a) {
		return a instanceof SukhoiEntity ? SUKHOI : a instanceof JetEntity ? FIGHTER : BOMBER;
	}

	/** The mark on the radar. */
	Mark mark() {
		return Mark.values()[Mark.BOMBER.ordinal() + ordinal()];
	}

	/** The edge of one part. @param size units from the middle to the farthest point, @param side -1 left, 1 right; the hull has both */
	Consumer<Pen> part(int part, int side, float size) {
		return p -> {
			switch (part) {
				case WING -> p.path(turned(wing, side, size));
				case ENGINE -> p.path(turned(engine, side, size));
				default -> {
					for (int s = -1; s <= 1; s += 2) p.path(turned(nose, s, size)).path(turned(tail, s, size));
				}
			}
		};
	}

	private float[] turned(float[] q, int side, float size) {
		float[] p = q.clone();
		for (int i = 0; i < p.length; i++) p[i] *= size / reach * (i % 2 == 0 ? side : 1);
		return p;
	}

	/** All the way around. */
	float[] whole(float size) {
		float[][] parts = {nose, wing, engine, tail};
		int n = 0;
		for (float[] q : parts) n += q.length - 2;
		float[] p = new float[n * 2];
		int k = 0;
		for (float[] q : parts) {
			for (int i = 0; i < q.length - 2; i += 2, k += 2) {
				p[k] = q[i] * size / reach;
				p[k + 1] = q[i + 1] * size / reach;
			}
		}
		// back on the left side
		p[k++] = tail[tail.length - 2] * size / reach;
		p[k++] = tail[tail.length - 1] * size / reach;
		for (int i = n - 2; i > 0; i -= 2, k += 2) {
			p[k] = -p[i];
			p[k + 1] = p[i + 1];
		}
		return p;
	}
}
