package io.github.boyutov.b2.story.land;

import java.lang.ref.SoftReference;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.world.level.block.state.BlockState;

/** A built-up place: a rectangle of the map and the drawing of what stands in it. The drawing is made when somebody comes near, and may be made again. */
final class Site {
	final int x0, z0, x1, z1;
	private final Consumer<Draft> builder;
	private SoftReference<Draft> draft = new SoftReference<>(null);
	/** What is seen from above: height and block of every column, or null until somebody asks. */
	private volatile short[] tops;
	private BlockState[] roofs;

	Site(int x0, int z0, int x1, int z1, Consumer<Draft> builder) {
		this.x0 = x0;
		this.z0 = z0;
		this.x1 = x1;
		this.z1 = z1;
		this.builder = builder;
	}

	boolean contains(int x, int z, int margin) {
		return x >= x0 - margin && x <= x1 + margin && z >= z0 - margin && z <= z1 + margin;
	}

	synchronized Draft draft() {
		Draft d = draft.get();
		if (d == null) {
			d = new Draft();
			builder.accept(d);
			draft = new SoftReference<>(d);
		}
		return d;
	}

	/** A drawing that nobody keeps. */
	Draft fresh() {
		Draft d = draft.get();
		if (d != null) return d;
		d = new Draft();
		builder.accept(d);
		return d;
	}

	/** First free height above what is built at a place, or -1 where there is only the ground. */
	int top(int x, int z) {
		short[] t = tops;
		if (t == null) t = look();
		return t[(z - z0) * (x1 - x0 + 1) + x - x0];
	}

	BlockState roof(int x, int z) {
		return roofs[(z - z0) * (x1 - x0 + 1) + x - x0];
	}

	private synchronized short[] look() {
		if (tops != null) return tops;
		int w = x1 - x0 + 1, h = z1 - z0 + 1;
		short[] t = new short[w * h];
		BlockState[] r = new BlockState[w * h];
		Arrays.fill(t, (short) -1);
		draft().each((x, y, z, s) -> {
			if (y <= 40 || !contains(x, z, 0) || s.isAir() || !s.isSolidRender() && s.getFluidState().isEmpty()) return;
			int at = (z - z0) * w + x - x0;
			if (y < t[at]) return;
			t[at] = (short) (y + 1);
			r[at] = s;
		});
		roofs = r;
		return tops = t;
	}
}
