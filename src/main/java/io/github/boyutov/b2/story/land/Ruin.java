package io.github.boyutov.b2.story.land;

import io.github.boyutov.b2.story.Story;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/** What bombs leave of the buildings in which people have been sitting the evening before. */
public final class Ruin {
	/** The north-western corner of the canteen, and where the bomb comes down: in the kitchen. */
	private static final int X = -4456, Z = -2068, HIT_X = 27, HIT_Z = 4;

	private Ruin() {
	}

	private static BlockState one(int x, int y, int z, Block... of) {
		return of[(int) (Noise.chance(x * 7 + y * 131, z * 5 - y * 17, 911) * of.length) % of.length].defaultBlockState();
	}

	/** How far something is from the bomb, blocks; walls and furniture make it uneven. */
	private static double near(int x, int z) {
		return Math.hypot(x - HIT_X, (z - HIT_Z) * 1.08) + Noise.waves(x + 900, z + 300, 7, 3, 77) * 5;
	}

	/** The canteen: no kitchen, no glass, half a roof, and fire where the tables have been. */
	public static void canteen(ServerLevel level) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = -7; x <= 38; x++) for (int z = -8; z <= 30; z++) {
			double near = near(x, z);
			for (int y = -3; y <= 7; y++) {
				p.set(X + x, Skala.F + y, Z + z);
				BlockState was = level.getBlockState(p);
				if (was.isAir()) continue;
				BlockState now = then(was, x, y, z, near);
				if (now != was) set(level, p, now);
			}
		}
		// what has come down lies where it has fallen
		for (int x = -3; x <= 38; x++) for (int z = -8; z <= 29; z++) {
			double near = near(x, z), c = Noise.chance(x, z, 31);
			if (near < 4 || near > 17) continue;
			int ground = -4;
			for (int y = 3; y > -4; y--) {
				p.set(X + x, Skala.F + y, Z + z);
				if (!level.getBlockState(p).isAir()) {
					ground = y;
					break;
				}
			}
			if (ground == -4 || ground > 1) continue;
			double heap = (1 - Math.abs(near - 8.5) / 9) * 2.1 + Noise.at(x * 0.31, z * 0.31, 17) * 1.3;
			int high = (int) Math.floor(heap);
			for (int i = 1; i <= high; i++) set(level, p.set(X + x, Skala.F + ground + i, Z + z), one(x, i, z, Blocks.COBBLED_DEEPSLATE, Blocks.GRAY_CONCRETE, Blocks.BLACKSTONE, Blocks.DEEPSLATE_TILES, Blocks.GRAVEL, Blocks.LIGHT_GRAY_CONCRETE_POWDER));
			ground += Math.max(0, high);
			p.set(X + x, Skala.F + ground + 1, Z + z);
			if (heap - high > 0.5 && heap > 0.2) {
				BlockState slab = one(x, 9, z, Blocks.COBBLED_DEEPSLATE_SLAB, Blocks.BLACKSTONE_SLAB, Blocks.SPRUCE_SLAB, Blocks.DEEPSLATE_TILE_SLAB);
				set(level, p, slab.setValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM));
				continue;
			}
			if (c < 0.10 && near > 5 && near < 15) set(level, p, Blocks.FIRE.defaultBlockState());
			else if (c < 0.135 && near > 5) set(level, p, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true).setValue(BlockStateProperties.SIGNAL_FIRE, true));
			else if (c < 0.17) set(level, p, one(x, 3, z, Blocks.IRON_BARS, Blocks.SPRUCE_TRAPDOOR, Blocks.COBBLED_DEEPSLATE_WALL));
		}
		// two beams that have come down at one end
		beam(level, 19, 2, 12, 15, 0, 17);
		beam(level, 23, 3, 9, 29, 0, 14);
	}

	private static BlockState then(BlockState was, int x, int y, int z, double near) {
		double c = Noise.chance(x * 31 + y, z * 17 - y, 5);
		boolean glass = was.is(Blocks.GLASS) || was.is(Blocks.GLASS_PANE) || was.is(BlockTags.IMPERMEABLE) || was.getBlock().getDescriptionId().contains("glass");
		if (was.is(Blocks.LIGHT)) return near < 15 ? Ground.AIR : was;
		if (y < 0) {
			if (-y <= (6.2 - near) * 0.55) return Ground.AIR;
			if (near > 12 || c > 1.15 - near / 14) return was;
			return y == -1 ? one(x, y, z, Blocks.BLACKSTONE, Blocks.COAL_BLOCK, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.BASALT) : Blocks.COARSE_DIRT.defaultBlockState();
		}
		if (near < 8 + y * 0.7) return Ground.AIR;
		if (glass) return c < (near < 18 ? 0.96 : 0.70) ? Ground.AIR : was;
		double gone = y >= 4 ? (18 - near) / 11 : (14 - near) / 9;
		if (c < gone) return Ground.AIR;
		if (near > 20 || c > 0.55 + (20 - near) / 20) return was;
		if (!was.isSolidRender()) return was;
		// soot
		return one(x, y, z, Blocks.GRAY_CONCRETE, Blocks.BLACKSTONE, Blocks.GRAY_CONCRETE, Blocks.BLACK_CONCRETE, Blocks.DEEPSLATE);
	}

	private static void beam(ServerLevel level, double x0, double y0, double z0, double x1, double y1, double z1) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (double t = 0; t <= 1; t += 0.06) set(level, p.set(X + Math.round(x0 + (x1 - x0) * t), Skala.F + Math.round(y0 + (y1 - y0) * t), Z + Math.round(z0 + (z1 - z0) * t)), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
	}

	/** The windows of the quarters, on the side from which the wave comes. */
	public static void panes(ServerLevel level) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = -4393; x <= -4346; x++) for (int z = -2087; z <= -2070; z++) for (int y = 0; y < 9; y++) {
			p.set(x, Skala.F + y, z);
			BlockState was = level.getBlockState(p);
			if (!was.isAir() && was.getBlock().getDescriptionId().contains("glass") && Noise.chance(x * 3 + y, z, 7) < (x < -4380 ? 0.9 : 0.5)) set(level, p, Ground.AIR);
		}
	}

	private static void set(ServerLevel level, BlockPos p, BlockState state) {
		level.setBlock(p, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		Story.scarred(level, ChunkPos.asLong(p));
	}
}
