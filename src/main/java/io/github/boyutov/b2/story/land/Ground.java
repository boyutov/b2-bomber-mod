package io.github.boyutov.b2.story.land;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What the land of the story is made of: turf and soil, rock on the slopes, snow on the heights, coloured layers in the canyons. */
final class Ground {
	static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), BEDROCK = Blocks.BEDROCK.defaultBlockState();
	private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), COARSE = Blocks.COARSE_DIRT.defaultBlockState(), PODZOL = Blocks.PODZOL.defaultBlockState();
	private static final BlockState SAND = Blocks.SAND.defaultBlockState(), SANDSTONE = Blocks.SANDSTONE.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState();
	private static final BlockState ANDESITE = Blocks.ANDESITE.defaultBlockState(), TUFF = Blocks.TUFF.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(), SNOW = Blocks.SNOW_BLOCK.defaultBlockState();
	private static final BlockState RED_SAND = Blocks.RED_SAND.defaultBlockState();
	/** The layers of the canyons, from the bottom to the top and again. */
	private static final BlockState[] LAYERS = {
			Blocks.TERRACOTTA.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.ORANGE_TERRACOTTA.defaultBlockState(),
			Blocks.TERRACOTTA.defaultBlockState(), Blocks.YELLOW_TERRACOTTA.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.RED_TERRACOTTA.defaultBlockState(),
			Blocks.RED_TERRACOTTA.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.BROWN_TERRACOTTA.defaultBlockState()
	};

	private Ground() {
	}

	private static BlockState layer(int x, int y, int z) {
		return LAYERS[Math.floorMod(y + (int) Math.round(Noise.at(x / 120.0, z / 120.0, 81) * 3), LAYERS.length)];
	}

	/** Bare rock, a mixture that changes from place to place. */
	private static BlockState rock(int x, int y, int z) {
		double n = Noise.waves(x + y * 3, z - y * 3, 17, 2, 82), c = Noise.chance(x, z + y * 31, 83);
		return n > 0.28 ? ANDESITE : n < -0.34 ? TUFF : c < 0.05 ? COBBLE : STONE;
	}

	/**
	 * The block at a height below the first free one.
	 *
	 * @param deep  0 for the uppermost block of the ground
	 * @param slope how much the ground rises beside it, blocks for one block
	 */
	static BlockState at(Strait.Spot s, int x, int y, int z, int deep, double slope) {
		if (y == 0) return BEDROCK;
		boolean sheer = slope > 1.15;
		switch (s.kind) {
			case SEA -> {
				if (deep > 3) return STONE;
				if (y > Strait.SEA - 9) return SAND;
				double n = Noise.waves(x, z, 44, 2, 84);
				return n > 0.3 ? CLAY : n < -0.12 ? SAND : GRAVEL;
			}
			case NORTH, ISLE -> {
				if (y < Strait.SEA + 3 && s.inland < 60 && !s.levelled) return deep > 4 ? STONE : slope > 0.85 ? rock(x, y, z) : deep > 2 ? SANDSTONE : Noise.waves(x, z, 26, 2, 85) > 0.2 ? GRAVEL : SAND;
				if (sheer || s.kind == Strait.Kind.ISLE && slope > 0.8) return deep > 5 ? STONE : rock(x, y, z);
				if (deep > 3) return STONE;
				if (deep > 0) return DIRT;
				double n = Noise.waves(x, z, 19, 2, 86);
				double wood = Flora.wood(s, x, z);
				return wood > 0.35 && n > 0.12 ? PODZOL : n > 0.42 && !s.levelled ? COARSE : GRASS;
			}
			case MOUNTAIN -> {
				if (deep > 5) return STONE;
				double line = 158 + 15 * Noise.waves(x, z, 130, 3, 87);
				if (y > line && slope < 1.7) return deep < 2 ? SNOW : STONE;
				if (slope > 0.95 || y > line - 22 && Noise.waves(x, z, 24, 2, 88) > -0.1) return rock(x, y, z);
				return deep > 2 ? STONE : deep > 0 ? DIRT : GRASS;
			}
			case SOUTH -> {
				if (y < Strait.SEA + 3 && s.inland < 60) return deep > 4 ? STONE : deep > 2 ? SANDSTONE : SAND;
				if (sheer) return deep > 5 ? STONE : layer(x, y, z);
				if (deep > 3) return deep > 7 ? STONE : SANDSTONE;
				double n = Noise.waves(x, z, 60, 3, 89);
				if (deep > 0) return n > 0.16 ? SAND : DIRT;
				return n > 0.2 ? SAND : n < -0.24 ? COARSE : GRASS;
			}
			default -> {
				if (deep > 34) return STONE;
				if (deep == 0 && slope < 0.9 && Noise.waves(x, z, 40, 2, 90) > -0.12) return RED_SAND;
				return layer(x, y, z);
			}
		}
	}
}
