package io.github.boyutov.b2.client.land;

import io.github.boyutov.b2.story.land.Patch;
import io.github.boyutov.b2.story.land.Strait;
import java.util.Arrays;
import java.util.function.Function;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

/** A piece of land ready to be drawn: height and colours of every cell, with one more row on every side. */
final class Cells {
	static final int CELLS = Patch.CELLS, COUNT = Patch.COUNT;
	/** The height of a cell nobody knows anything about. */
	static final short UNKNOWN = Short.MAX_VALUE;
	/** A cell may be water, ground with rock below it, or the crown of a tree. */
	static final byte WATER = 1, SOIL = 2, TREE = 4;

	final int level;
	final short[] height = new short[COUNT];
	final int[] top = new int[COUNT], side = new int[COUNT];
	final byte[] kind = new byte[COUNT];
	/** See {@link Palette#paint}. */
	int paint;

	Cells(int level) {
		this.level = level;
		Arrays.fill(height, UNKNOWN);
	}

	static boolean soil(BlockState state) { return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.SNOW); }

	/** Gives a calculated patch its colours. */
	static Cells of(Patch patch, Palette palette, Function<Strait.Kind, Biome> climate) {
		Cells cells = new Cells(patch.level);
		cells.paint = Palette.paint();
		for (int at = 0; at < COUNT; at++) {
			if (patch.ground[at] == Patch.NOTHING) {
				cells.height[at] = Patch.NOTHING;
				continue;
			}
			Biome biome = climate.apply(patch.kinds[at]);
			long colors = palette.colors(patch.states.get(patch.top[at]), biome);
			int top = Palette.top(colors), side = Palette.side(colors), height = patch.ground[at];
			if (patch.cover[at] > 0 && (patch.flags[at] & Patch.WATER) != 0) top = Tint.add(top, Palette.top(palette.colors(patch.states.get(patch.leaves[at]), biome)), patch.cover[at] / 100F);
			else if (patch.cover[at] > 0) {
				long leaves = palette.colors(patch.states.get(patch.leaves[at]), biome);
				float share = patch.cover[at] / 100F;
				int above = Palette.top(leaves);
				top = Tint.mix(top, above, share);
				side = Tint.mix(side, Palette.side(leaves), share);
				height += patch.tall[at];
			}
			cells.height[at] = (short) height;
			cells.top[at] = top;
			cells.side[at] = side;
			if ((patch.flags[at] & Patch.WATER) != 0) cells.kind[at] = WATER;
			else if (patch.cover[at] >= 50) cells.kind[at] = TREE;
			else if (soil(patch.states.get(patch.top[at]))) cells.kind[at] = SOIL;
		}
		return cells;
	}
}
