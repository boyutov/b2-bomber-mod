package io.github.boyutov.b2.story.land;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Woods, single trees and what grows between them. */
final class Flora {
	/** Every square of this width has room for one tree, and no part of a tree is farther from its trunk than the other number. */
	static final int ROOM = 5, REACH = 4;
	private static final BlockState SPRUCE = leaves(Blocks.SPRUCE_LEAVES), BIRCH = leaves(Blocks.BIRCH_LEAVES), OAK = leaves(Blocks.OAK_LEAVES), ACACIA = leaves(Blocks.ACACIA_LEAVES);
	private static final BlockState SPRUCE_LOG = Blocks.SPRUCE_LOG.defaultBlockState(), BIRCH_LOG = Blocks.BIRCH_LOG.defaultBlockState(), OAK_LOG = Blocks.OAK_LOG.defaultBlockState(), ACACIA_LOG = Blocks.ACACIA_LOG.defaultBlockState();
	private static final BlockState[] MEADOW = plants(Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.AZURE_BLUET, Blocks.BUSH);
	private static final BlockState[] FLOOR = plants(Blocks.FERN, Blocks.FERN, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.BROWN_MUSHROOM, Blocks.LEAF_LITTER, Blocks.LEAF_LITTER, Blocks.BUSH);
	private static final BlockState[] STEPPE = plants(Blocks.SHORT_DRY_GRASS, Blocks.SHORT_DRY_GRASS, Blocks.TALL_DRY_GRASS, Blocks.DEAD_BUSH, Blocks.SHORT_GRASS);

	/** Takes blocks for places in the world; what lies outside of its own chunk it leaves out. */
	interface Canvas {
		void put(int x, int y, int z, BlockState state);
	}

	private Flora() {
	}

	private static BlockState leaves(Block block) {
		return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	}

	private static BlockState[] plants(Block... blocks) {
		BlockState[] states = new BlockState[blocks.length];
		for (int i = 0; i < states.length; i++) states[i] = blocks[i].defaultBlockState();
		return states;
	}

	/** Share of the squares with a tree, 0..1. */
	static double wood(Strait.Spot s, int x, int z) {
		if (s.levelled || s.inland < 12) return 0;
		return switch (s.kind) {
			case NORTH -> 0.02 + 0.85 * Noise.smooth(-0.02, 0.3, Noise.waves(x, z, 360, 4, 91));
			case MOUNTAIN -> (0.04 + 0.7 * Noise.smooth(-0.1, 0.26, Noise.waves(x, z, 360, 4, 91))) * Noise.smooth(158, 118, s.height);
			case ISLE -> s.height > Strait.SEA + 5 ? 0.02 + 0.5 * Noise.smooth(0.05, 0.4, Noise.waves(x, z, 110, 3, 92)) : 0;
			case SOUTH -> 0.012 + 0.09 * Noise.smooth(0.1, 0.5, Noise.waves(x, z, 260, 3, 93));
			default -> 0;
		};
	}

	/** About how high the trees of a place are, blocks. */
	static int tall(Strait.Spot s) {
		return s.kind == Strait.Kind.SOUTH ? 6 : s.kind == Strait.Kind.ISLE ? 8 : 12;
	}

	static BlockState crown(Strait.Spot s) {
		return s.kind == Strait.Kind.SOUTH ? ACACIA : SPRUCE;
	}

	/** A small plant for a free place on the ground, or null. */
	static BlockState plant(Strait.Spot s, int x, int z, BlockState ground) {
		double c = Noise.chance(x, z, 94);
		int pick = (int) (Noise.chance(x, z, 95) * 1000);
		boolean soil = ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.PODZOL) || ground.is(Blocks.COARSE_DIRT);
		if (s.kind == Strait.Kind.SOUTH) return c < (soil ? 0.10 : 0.02) ? soil ? STEPPE[pick % STEPPE.length] : STEPPE[pick % 4] : null;
		if (s.kind == Strait.Kind.CANYON) return c < 0.02 && ground.is(Blocks.RED_SAND) ? STEPPE[pick % 4] : null;
		if (!soil || s.kind == Strait.Kind.SEA) return null;
		if (s.levelled) return c < 0.05 ? MEADOW[pick % 5] : null;
		if (wood(s, x, z) > 0.4) return c < 0.12 ? FLOOR[pick % FLOOR.length] : null;
		double lush = 0.06 + 0.2 * Noise.smooth(-0.1, 0.5, Noise.waves(x, z, 34, 2, 96));
		return c < lush ? MEADOW[pick % MEADOW.length] : null;
	}

	/** The tree of a square, if it has one. @param i, k number of the square */
	static void tree(int i, int k, Canvas out, Strait.Spot s) {
		double c = Noise.chance(i, k, 97);
		if (c > 0.9) return;
		int x = i * ROOM + (int) (Noise.chance(i, k, 98) * ROOM), z = k * ROOM + (int) (Noise.chance(i, k, 99) * ROOM);
		if (Sites.near(x, z, 3)) return;
		Strait.look(x, z, s);
		if (s.kind == Strait.Kind.SEA || c >= wood(s, x, z)) return;
		int y = (int) Math.floor(s.height);
		if (Math.abs(Strait.height(x + 2, z) - s.height) > 2.4 || Math.abs(Strait.height(x, z + 2) - s.height) > 2.4) return;
		int grown = (int) (Noise.chance(i, k, 100) * 1000);
		if (s.kind == Strait.Kind.SOUTH) acacia(out, x, y, z, grown);
		else if (Noise.waves(x, z, 150, 2, 101) > 0.3) birch(out, x, y, z, grown);
		else if (s.kind == Strait.Kind.ISLE && grown % 5 == 0) bush(out, x, y, z, grown);
		else spruce(out, x, y, z, grown, s.kind == Strait.Kind.ISLE ? 6 : 8);
	}

	/** A trunk with a pointed crown of branches that hang in steps. */
	static void spruce(Canvas out, int x, int y, int z, int grown, int least) {
		int high = least + grown % 9, bare = 1 + grown / 9 % 3;
		boolean slim = grown % 3 == 0;
		for (int h = 0; h < high - 1; h++) out.put(x, y + h, z, SPRUCE_LOG);
		out.put(x, y + high, z, SPRUCE);
		out.put(x, y + high - 1, z, SPRUCE);
		double wide = slim ? 1.7 : 2.4 + (grown % 7) * 0.13;
		for (int h = bare; h < high; h++) {
			double k = (high - h) / (double) (high - bare), r = 0.5 + wide * k - ((high - h) % 2 == 0 ? 0.75 * Math.min(1, k * 2) : 0);
			ring(out, x, y + h, z, r, SPRUCE, grown + h);
		}
	}

	private static void ring(Canvas out, int x, int y, int z, double r, BlockState leaves, int seed) {
		int n = (int) Math.ceil(r);
		for (int a = -n; a <= n; a++) {
			for (int b = -n; b <= n; b++) {
				if (a == 0 && b == 0) continue;
				double d = Math.sqrt(a * a + b * b);
				if (d > r + 0.35 || d > r - 0.35 && Noise.chance(x + a, z + b, seed) < 0.3) continue;
				out.put(x + a, y, z + b, leaves);
			}
		}
	}

	private static void birch(Canvas out, int x, int y, int z, int grown) {
		int high = 6 + grown % 4;
		for (int h = 0; h < high; h++) out.put(x, y + h, z, BIRCH_LOG);
		for (int h = high - 3; h <= high + 1; h++) {
			double r = h == high + 1 ? 0.8 : h == high ? 1.5 : h == high - 3 ? 1.6 : 2.2;
			ring(out, x, y + h, z, r, BIRCH, grown + h);
			if (h >= high) out.put(x, y + h, z, BIRCH);
		}
	}

	private static void bush(Canvas out, int x, int y, int z, int grown) {
		out.put(x, y, z, OAK_LOG);
		ring(out, x, y, z, 1.6, OAK, grown);
		ring(out, x, y + 1, z, 1.1, OAK, grown + 1);
		out.put(x, y + 1, z, OAK);
	}

	/** Leans to one side and spreads a flat roof. */
	private static void acacia(Canvas out, int x, int y, int z, int grown) {
		Direction to = Direction.from2DDataValue(grown % 4);
		int high = 4 + grown % 3, bend = 2 + grown % 2;
		for (int h = 0; h < high; h++) {
			if (h >= bend && h < bend + 2) {
				x += to.getStepX();
				z += to.getStepZ();
				out.put(x, y + h - 1, z, ACACIA_LOG.setValue(RotatedPillarBlock.AXIS, to.getAxis()));
			}
			out.put(x, y + h, z, ACACIA_LOG);
		}
		ring(out, x, y + high, z, 2.6, ACACIA, grown);
		out.put(x, y + high, z, ACACIA);
		ring(out, x, y + high + 1, z, 1.3, ACACIA, grown + 1);
		out.put(x, y + high + 1, z, ACACIA);
	}
}
