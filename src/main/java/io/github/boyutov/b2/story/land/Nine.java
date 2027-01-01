package io.github.boyutov.b2.story.land;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The ninth island: a runway that belongs to nobody, a hangar in the rock, and masts that listen. */
public final class Nine {
	/** First free height above the runway, its western end, its middle line, and its length and half its width. */
	public static final int F = Strait.SEA + 11, WEST = 4772, EAST = 5108, Z = -40, HALF = 13;
	/** Where the aircraft of the delegation stands, and the shed for guests. */
	public static final int STAND_X = 4860, STAND_Z = -84, SHED_X = 4925, SHED_Z = -98;

	private Nine() {
	}

	private static BlockState b(Block block) {
		return block.defaultBlockState();
	}

	static void sites(List<Site> all) {
		all.add(new Site(WEST - 12, -112, EAST + 12, Z + HALF + 14, Nine::build));
	}

	private static void build(Draft d) {
		for (int x = WEST; x <= EAST; x++) for (int z = Z - HALF; z <= Z + HALF; z++) {
			int a = Math.abs(z - Z), end = Math.min(x - WEST, EAST - x);
			BlockState s = Noise.chance(x, z, 141) < 0.06 ? b(Blocks.BLACK_CONCRETE) : b(Blocks.GRAY_CONCRETE);
			if (a == 0 && x % 14 < 7 && end > 24) s = b(Blocks.LIGHT_GRAY_CONCRETE);
			if (end > 3 && end < 16 && a % 4 > 1) s = b(Blocks.LIGHT_GRAY_CONCRETE);
			d.put(x, F - 1, z, s);
			d.box(x, F - 5, z, x, F - 2, z, b(Blocks.STONE));
			d.box(x, F, z, x, F + 6, z, Ground.AIR);
			// cold lights along both edges, sunk into the ground
			if (a == HALF && x % 16 == 4) d.put(x, F - 1, z, b(Blocks.PEARLESCENT_FROGLIGHT));
			if (end < 2 && a % 3 == 0) d.put(x, F - 1, z, b(Blocks.VERDANT_FROGLIGHT));
		}
		// the place in front of the hangar
		for (int x = 4822; x <= 4980; x++) for (int z = -106; z < Z - HALF; z++) {
			d.box(x, F - 6, z, x, F - 2, z, b(Blocks.STONE));
			d.put(x, F - 1, z, Noise.chance(x, z, 142) < 0.05 ? b(Blocks.SMOOTH_STONE) : b(Blocks.LIGHT_GRAY_CONCRETE));
			d.box(x, F, z, x, F + 12, z, Ground.AIR);
		}
		for (int x = 4822; x <= 4980; x += 26) {
			for (int h = 0; h < 7; h++) d.put(x, F + h, Z - HALF - 4, b(Blocks.POLISHED_DEEPSLATE_WALL));
			d.put(x, F + 7, Z - HALF - 4, b(Blocks.PEARLESCENT_FROGLIGHT));
		}
		// the hangar: black, low, without a single window
		int x0 = 4994, z0 = -108;
		BlockState skin = b(Blocks.POLISHED_BLACKSTONE), edge = b(Blocks.BLACKSTONE);
		for (int x = 0; x <= 46; x++) for (int z = 0; z <= 40; z++) {
			d.box(x0 + x, F - 6, z0 + z, x0 + x, F - 2, z0 + z, b(Blocks.STONE));
			d.put(x0 + x, F - 1, z0 + z, b(Blocks.SMOOTH_STONE));
			d.box(x0 + x, F, z0 + z, x0 + x, F + 13, z0 + z, Ground.AIR);
			int roof = 11 - Math.abs(x - 23) / 6;
			d.put(x0 + x, F + roof, z0 + z, skin);
			if (x == 0 || x == 46 || z == 0) d.box(x0 + x, F, z0 + z, x0 + x, F + roof, z0 + z, x % 6 == 0 || z % 6 == 0 ? edge : skin);
			if (z == 40 && (x < 8 || x > 38)) d.box(x0 + x, F, z0 + z, x0 + x, F + roof, z0 + z, skin);
			if (z == 40) d.box(x0 + x, F + 8, z0 + z, x0 + x, F + roof, z0 + z, skin);
			if (z % 8 == 4 && (x == 12 || x == 34)) d.put(x0 + x, F + roof - 1, z0 + z, b(Blocks.SEA_LANTERN));
		}
		d.box(x0 + 8, F + 8, z0 + 41, x0 + 38, F + 8, z0 + 41, b(Blocks.YELLOW_CONCRETE));
		// the shed for guests
		d.walls(SHED_X, F, SHED_Z, SHED_X + 14, F + 3, SHED_Z + 8, b(Blocks.WEATHERED_CUT_COPPER));
		d.box(SHED_X, F + 4, SHED_Z, SHED_X + 14, F + 4, SHED_Z + 8, b(Blocks.POLISHED_BLACKSTONE));
		d.clear(SHED_X + 1, F, SHED_Z + 1, SHED_X + 13, F + 3, SHED_Z + 7);
		d.clear(SHED_X + 6, F, SHED_Z + 8, SHED_X + 7, F + 2, SHED_Z + 8);
		d.put(SHED_X + 7, F + 3, SHED_Z + 4, b(Blocks.OCHRE_FROGLIGHT));
		// a lamp over its door, and one on a pole in front of it
		d.put(SHED_X + 8, F + 3, SHED_Z + 9, b(Blocks.OCHRE_FROGLIGHT));
		for (int h = 0; h < 4; h++) d.put(SHED_X + 5, F + h, SHED_Z + 25, b(Blocks.POLISHED_DEEPSLATE_WALL));
		d.put(SHED_X + 5, F + 4, SHED_Z + 25, b(Blocks.OCHRE_FROGLIGHT));
		for (int z = 15; z <= 27; z += 6) for (int x = 5; x <= 15; x += 5) if (d.get(SHED_X + x, F + 3, SHED_Z + z) == null || d.get(SHED_X + x, F + 3, SHED_Z + z).isAir()) d.put(SHED_X + x, F + 3, SHED_Z + z, b(Blocks.LIGHT).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL, 12));
		// masts that listen
		for (int i = 0; i < 3; i++) {
			int x = 4838 + i * 9, z = -104;
			for (int h = 0; h < 22 + i * 4; h++) d.put(x, F + h, z, b(Blocks.IRON_BARS));
			d.put(x, F + 22 + i * 4, z, b(Blocks.REDSTONE_BLOCK));
			d.box(x - 2, F + 14 + i * 3, z, x + 2, F + 14 + i * 3, z, b(Blocks.IRON_BARS));
		}
		d.at(4880, F, -104).box(0, 0, 0, 12, 3, 4, b(Blocks.POLISHED_BLACKSTONE_BRICKS));
		for (int x = 1; x < 12; x += 2) d.put(4880 + x, F + 2, -99, b(Blocks.IRON_TRAPDOOR).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
	}
}
