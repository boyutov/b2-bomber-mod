package io.github.boyutov.b2.story.land;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;

/** A square piece of land seen from above, as a grid of cells. There is one more row of cells on every side, so that the neighbours are known. */
public final class Patch {
	public static final int CELLS = 32, ROW = CELLS + 2, COUNT = ROW * ROW;
	/** Height of a cell where there is no land at all. */
	public static final short NOTHING = Short.MIN_VALUE;
	public static final int WATER = 1;

	/** The cells of a level are twice as wide as those of the level before. */
	public final int level, x, z;
	/** First free height above the ground or the water, without trees. */
	public final short[] ground = new short[COUNT];
	/** Height of the trees and the share of the cell under them in percent; for water the share of the ground that shines through. */
	public final byte[] tall = new byte[COUNT], cover = new byte[COUNT];
	/** What lies on top, and what grows there or lies under the water: places in {@link #states}. */
	public final byte[] top = new byte[COUNT], leaves = new byte[COUNT];
	public final byte[] flags = new byte[COUNT];
	/** Which land it is: this gives the colours of water, grass and leaves. */
	public final Strait.Kind[] kinds = new Strait.Kind[COUNT];
	public final List<BlockState> states = new ArrayList<>();

	public Patch(int level, int x, int z) {
		this.level = level;
		this.x = x;
		this.z = z;
	}

	/** The coarsest pieces: cells of 64 blocks, two kilometres wide. */
	public static final int COARSEST = 5;

	/**
	 * How much of the colour of the ground is added to that of the water above it, from 0 to 1. The game lets three tenths of it through,
	 * and every block of water takes one of the 15 steps of the light.
	 */
	public static float clear(int depth) {
		if (depth < 1 || depth > 14) return 0;
		float step = (15 - depth) / 15F, light = step / (4 - 3 * step), dark = 1 - light;
		return 0.294F * (light + 1 - dark * dark * dark * dark) / 2;
	}

	/** Width of a cell in blocks. */
	public static int cell(int level) { return 2 << level; }

	/** Width of a patch in blocks. */
	public static int width(int level) { return cell(level) * CELLS; }

	/** The block in the middle of a column of cells, from -1 to CELLS. */
	public int middleX(int i) { return x * width(level) + i * cell(level) + cell(level) / 2; }

	public int middleZ(int k) { return z * width(level) + k * cell(level) + cell(level) / 2; }

	public static int index(int i, int k) { return (k + 1) * ROW + i + 1; }

	/** Place of a value in a list that stays short; the last one stands for all that do not fit. */
	static <T> byte place(List<T> list, T value) {
		int at = list.indexOf(value);
		if (at < 0) {
			if (list.size() == 127) return 126;
			at = list.size();
			list.add(value);
		}
		return (byte) at;
	}

	public byte state(BlockState state) { return place(states, state); }

	/** Looks at the map: ground, water, woods and buildings. */
	public void fill() {
		Strait.Spot s = new Strait.Spot();
		int size = cell(level);
		double[] heights = new double[COUNT];
		Strait.Kind[] k = kinds;
		for (int j = -1; j <= CELLS; j++) {
			for (int i = -1; i <= CELLS; i++) {
				int at = index(i, j), px = middleX(i), pz = middleZ(j);
				Strait.look(px, pz, s);
				k[at] = s.kind;
				heights[at] = s.height;
				int y = (int) Math.floor(s.height);
				if (y < Strait.SEA) {
					ground[at] = Strait.SEA;
					flags[at] = WATER;
					top[at] = state(Ground.WATER);
					cover[at] = (byte) Math.round(clear(Strait.SEA - y) * 100);
					if (cover[at] > 0) leaves[at] = state(Ground.at(s, px, y - 1, pz, 0, 0));
				} else {
					ground[at] = (short) y;
					top[at] = state(Ground.at(s, px, y - 1, pz, 0, size > 16 ? 0.2 : Strait.steepness(px, pz)));
					double wood = Sites.near(px, pz, 3) ? 0 : Flora.wood(s, px, pz) * 0.9;
					if (wood > 0.01) {
						leaves[at] = state(Flora.crown(s));
						if (size > 4) {
							cover[at] = (byte) Math.round(100 * Math.min(1, wood * 1.15));
							tall[at] = (byte) Math.round(Flora.tall(s) * Math.min(1, 0.25 + wood));
						} else if (Noise.chance(Math.floorDiv(px, 4), Math.floorDiv(pz, 4), 97) < wood * 0.9) {
							cover[at] = 100;
							tall[at] = (byte) (Flora.tall(s) - 3 + (int) (Noise.chance(Math.floorDiv(px, 4), Math.floorDiv(pz, 4), 98) * 6));
						}
					}
				}
				for (Site site : Sites.around(px, pz)) {
					if (!site.contains(px, pz, 0)) continue;
					int roof = site.top(px, pz);
					if (roof < 0) continue;
					ground[at] = (short) roof;
					top[at] = state(site.roof(px, pz));
					cover[at] = tall[at] = 0;
					flags[at] = 0;
				}
			}
		}
	}
}
