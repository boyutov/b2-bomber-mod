package io.github.boyutov.b2.story.land;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The sandbank on which the pilots of the base practise: an old barge, circles in the sand, empty boxes and a few wrecks. */
public final class Range {
	/** Middle of the barge. */
	public static final Vec3 BARGE = new Vec3(-4478, Strait.SEA + 2, -318);

	private Range() {
	}

	private static BlockState b(Block block) {
		return block.defaultBlockState();
	}

	private static int ground(int x, int z) {
		return (int) Math.floor(Strait.height(x, z));
	}

	static void sites(List<Site> all) {
		all.add(new Site(-4500, -338, -4456, -298, Range::barge));
		all.add(new Site(-4360, -380, -4290, -310, Range::circles));
		all.add(new Site(-4270, -350, -4215, -290, Range::boxes));
		all.add(new Site(-4400, -292, -4376, -268, Range::tower));
	}

	/** Rusty, and with a hole in its side. */
	private static void barge(Draft d) {
		int cx = (int) BARGE.x, cz = (int) BARGE.z;
		Block[] rust = {Blocks.BROWN_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.GRAY_TERRACOTTA, Blocks.EXPOSED_CUT_COPPER};
		for (int x = -18; x <= 18; x++) for (int z = -6; z <= 6; z++) {
			if (Math.abs(x) > 15 && Math.abs(z) > 21 - Math.abs(x)) continue;
			int low = Math.min(ground(cx + x, cz + z), Strait.SEA - 1);
			boolean side = Math.abs(z) == 6 || Math.abs(x) == 18 || Math.abs(x) > 15 && Math.abs(z) == 21 - Math.abs(x);
			for (int y = low; y <= Strait.SEA + 3; y++) {
				boolean skin = side || y == low || y == Strait.SEA + 1 && x > -10;
				if (side && z == 6 && x > 2 && x < 8 && y > Strait.SEA) continue;
				d.put(cx + x, y, cz + z, skin ? b(rust[(int) (Noise.chance(x * 3 + y, z, 95) * rust.length)]) : Ground.AIR);
			}
		}
		d.box(cx - 16, Strait.SEA + 4, cz - 3, cx - 11, Strait.SEA + 7, cz + 3, b(Blocks.WHITE_TERRACOTTA));
		d.box(cx - 11, Strait.SEA + 6, cz - 2, cx - 11, Strait.SEA + 6, cz + 2, b(Blocks.BLACK_STAINED_GLASS));
		d.box(cx - 13, Strait.SEA + 8, cz, cx - 13, Strait.SEA + 12, cz, b(Blocks.IRON_BARS));
		// a large cross for those who look from above
		for (int i = -4; i <= 4; i++) for (int s = -1; s <= 1; s += 2) d.put(cx + 5 + i, Strait.SEA + 1, cz + i * s, b(Blocks.WHITE_CONCRETE));
	}

	private static void circles(Draft d) {
		int cx = -4325, cz = -345;
		for (int x = -33; x <= 33; x++) for (int z = -33; z <= 33; z++) {
			double r = Math.hypot(x, z);
			if (r > 32) continue;
			int y = ground(cx + x, cz + z) - 1;
			if (y >= Strait.SEA - 1 && ((int) r / 5) % 2 == 0) d.put(cx + x, y, cz + z, b(r < 5 ? Blocks.RED_CONCRETE : (int) r / 5 % 4 == 0 ? Blocks.RED_CONCRETE_POWDER : Blocks.WHITE_CONCRETE_POWDER));
		}
	}

	private static void boxes(Draft d) {
		Block[] paint = {Blocks.ORANGE_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.GREEN_TERRACOTTA, Blocks.BROWN_TERRACOTTA};
		for (int i = 0; i < 9; i++) {
			int x = -4266 + (int) (Noise.chance(i, 1, 96) * 42), z = -346 + (int) (Noise.chance(i, 2, 96) * 48), y = ground(x, z);
			if (y < Strait.SEA) continue;
			boolean turned = i % 2 == 0;
			d.box(x, y, z, x + (turned ? 6 : 2), y + 2, z + (turned ? 2 : 6), b(paint[i % paint.length]));
			if (i % 3 == 0) d.box(x, y + 3, z, x + (turned ? 6 : 2), y + 5, z + (turned ? 2 : 6), b(paint[(i + 1) % paint.length]));
		}
	}

	/** From here somebody counts the hits. */
	private static void tower(Draft d) {
		int x = -4388, z = -280, y = ground(x, z);
		for (int a = -3; a <= 3; a += 6) for (int c = -3; c <= 3; c += 6) d.box(x + a, y - 2, z + c, x + a, y + 9, z + c, b(Blocks.STRIPPED_SPRUCE_LOG));
		d.box(x - 4, y + 10, z - 4, x + 4, y + 10, z + 4, b(Blocks.SPRUCE_PLANKS));
		for (int a = -4; a <= 4; a++) for (int c = -4; c <= 4; c++) if (Math.abs(a) == 4 || Math.abs(c) == 4) d.put(x + a, y + 11, z + c, b((a + c & 1) == 0 ? Blocks.ORANGE_CONCRETE : Blocks.WHITE_CONCRETE));
		for (int a = -4; a <= 4; a += 8) for (int c = -4; c <= 4; c += 8) d.box(x + a, y + 12, z + c, x + a, y + 13, z + c, b(Blocks.SPRUCE_FENCE));
		d.box(x - 5, y + 14, z - 5, x + 5, y + 14, z + 5, b(Blocks.ORANGE_CONCRETE));
		d.box(x, y + 15, z, x, y + 20, z, b(Blocks.IRON_BARS));
	}
}
