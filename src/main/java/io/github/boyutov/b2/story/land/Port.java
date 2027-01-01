package io.github.boyutov.b2.story.land;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Port Lane: the town in the north-east with its harbour, cranes and ships, and the lighthouse that shows them the way. */
public final class Port {
	/** The harbour wall in front of the town, and the first free height above it. */
	public static final int X = 4040, Z = -1762, Y = Strait.SEA + 4;
	/** The lamp of the lighthouse. */
	public static final int LIGHT_X = 4392, LIGHT_Z = -1490, LIGHT_Y = Strait.SEA + 41;
	private static final int WEST = 3800, EAST = 4290;

	/** The tower of the corporation: its middle, and the floor of the office under its roof. */
	public static final int TOWER_X = 3999, TOWER_Z = -1889, OFFICE_Y = Y + 164;

	private Port() {
	}

	private static BlockState b(Block block) {
		return block.defaultBlockState();
	}

	static void sites(List<Site> all) {
		Town.sites(all, false, 3780, -2200, 4308, -1784, Y, 401, X, -1985, 13, 406);
		all.add(new Site(3972, -1912, 4019, -1865, d -> veil(d.at(3972, Y, -1912))));
		for (int x = WEST; x < EAST; x += 70) {
			int from = x;
			all.add(new Site(x, -1783, x + 69, Z + 6, d -> quay(d, from)));
		}
		all.add(new Site(3870, Z + 7, 3886, Z + 150, d -> pier(d, 3870, Z + 7, 143)));
		all.add(new Site(4090, Z + 7, 4106, Z + 170, d -> pier(d, 4090, Z + 7, 163)));
		all.add(new Site(3892, Z + 14, 3922, Z + 140, d -> freighter(d.at(3907, Strait.SEA, Z + 20))));
		all.add(new Site(4060, Z + 18, 4086, Z + 120, d -> ferry(d.at(4073, Strait.SEA, Z + 24))));
		for (int i = 0; i < 7; i++) {
			int x = 4128 + i * 19, n = i;
			all.add(new Site(x, Z + 9, x + 8, Z + 32, d -> boat(d.at(x + 4, Strait.SEA, Z + 12), n)));
		}
		all.add(new Site(LIGHT_X - 14, LIGHT_Z - 14, LIGHT_X + 14, LIGHT_Z + 14, Port::lighthouse));
	}

	/** Forty-two floors of black glass. 0, 0, 0 is the corner of its square. */
	private static void veil(Draft d) {
		BlockState frame = b(Blocks.POLISHED_BLACKSTONE), glass = b(Blocks.GRAY_STAINED_GLASS), floor = b(Blocks.POLISHED_DEEPSLATE);
		d.box(0, -1, 0, 47, -1, 47, b(Blocks.POLISHED_ANDESITE));
		d.box(0, -2, 0, 47, -2, 47, b(Blocks.STONE));
		for (int i = 0; i < 48; i++) for (int c : new int[] {0, 24, 47}) {
			d.put(i, -1, c, floor);
			d.put(c, -1, i, floor);
		}
		int x0 = 16, z0 = 12, x1 = 38, z1 = 34;
		for (int f = 0; f < 42; f++) {
			int y = f * 4;
			d.box(x0, y - 1, z0, x1, y - 1, z1, f == 41 ? b(Blocks.DARK_OAK_PLANKS) : floor);
			for (int i = 0; i <= 22; i++) for (int h = 0; h < 4; h++) {
				// nothing stands in front of the view from the top floor
				BlockState s = h == 3 || i % (f == 41 ? 22 : 11) == 0 ? frame : f == 41 ? b(Blocks.GLASS) : glass;
				d.put(x0 + i, y + h, z0, s);
				d.put(x0 + i, y + h, z1, s);
				d.put(x0, y + h, z0 + i, s);
				d.put(x1, y + h, z0 + i, s);
			}
			if (f < 41) for (int l = 0; l < 7; l++) if (Noise.chance(f, l, 151) < 0.5) d.put(x0 + 2 + (int) (Noise.chance(f, l, 152) * 19), y + 2, l % 2 == 0 ? z0 + 2 : z1 - 2, b(l % 3 == 0 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.OCHRE_FROGLIGHT));
		}
		int top = 42 * 4;
		d.box(x0 - 1, top, z0 - 1, x1 + 1, top, z1 + 1, frame);
		d.box(x0 + 4, top + 1, z0 + 4, x1 - 4, top + 5, z1 - 4, frame);
		// the sign of the corporation: two lines that meet at the bottom
		for (int side = 0; side < 2; side++) for (int i = 0; i < 9; i++) for (int t = 0; t < 2; t++) {
			int z = side == 0 ? z1 + 1 : z0 - 1;
			d.put(27 - 9 + i + t, top - 6 - i, z, b(Blocks.PURPLE_CONCRETE));
			d.put(27 + 9 - i - t, top - 6 - i, z, b(Blocks.PURPLE_CONCRETE));
			if (i % 2 == 0) d.put(27 - 9 + i + t, top - 6 - i, z, b(Blocks.SEA_LANTERN));
			if (i % 2 == 0) d.put(27 + 9 - i - t, top - 6 - i, z, b(Blocks.SEA_LANTERN));
		}
		for (int h = 0; h < 14; h++) d.put(27, top + 6 + h, 23, b(Blocks.IRON_BARS));
		d.put(27, top + 20, 23, b(Blocks.REDSTONE_BLOCK));
		// the office: a long table, one chair, one lamp, and a box that listens
		int y = 41 * 4;
		d.box(x0 + 1, y, z0 + 1, x0 + 1, y + 2, z0 + 9, b(Blocks.STRIPPED_DARK_OAK_WOOD));
		for (int i = 0; i < 9; i += 2) d.box(x0 + 1, y + 1, z0 + 1 + i, x0 + 1, y + 1, z0 + 1 + i, b(Blocks.CHISELED_BOOKSHELF));
		d.box(22, y, 25, 30, y, 26, b(Blocks.DARK_OAK_SLAB).setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
		d.put(26, y + 1, 25, b(Blocks.SEA_LANTERN));
		d.put(30, y + 1, 25, b(Blocks.LANTERN));
		d.put(26, y, 23, b(Blocks.DARK_OAK_STAIRS).setValue(StairBlock.FACING, Direction.NORTH));
		d.box(20, y, 28, 34, y, 32, b(Blocks.PURPLE_CARPET));
		d.put(x1 - 2, y, z1 - 2, b(Blocks.POTTED_WITHER_ROSE));
		d.put(x0 + 3, y + 2, z1 - 3, b(Blocks.END_ROD));
	}

	/** The edge of the harbour with its road, sheds, containers and cranes. */
	private static void quay(Draft d, int from) {
		for (int x = from; x < from + 70; x++) for (int z = -1783; z <= Z + 6; z++) {
			int low = Math.min(Y - 2, (int) Strait.height(x, z) - 1);
			d.box(x, low, z, x, Y - 2, z, b(Blocks.STONE_BRICKS));
			boolean edge = z >= Z + 5;
			d.put(x, Y - 1, z, edge ? b(Blocks.SMOOTH_STONE) : Noise.chance(x, z, 71) < 0.07 ? b(Blocks.STONE) : b(Blocks.LIGHT_GRAY_CONCRETE));
			if (z == Z - 6 || z == Z + 1) d.put(x, Y - 1, z, b(Blocks.POLISHED_DEEPSLATE));
			if (z == Z + 6 && x % 9 == 4) d.put(x, Y, z, b(Blocks.POLISHED_BLACKSTONE_WALL));
		}
		int k = (from - WEST) / 70;
		if (k % 3 == 0) crane(d.at(from + 22, Y, Z - 3));
		if (k % 3 == 2) crane(d.at(from + 48, Y, Z - 3));
		if (k % 2 == 1) {
			// a warehouse with a round roof
			int a = 34, c = 11;
			Draft h = d.at(from + 6, Y, -1782);
			h.walls(0, 0, 0, a, 6, c, b(k == 3 ? Blocks.CYAN_TERRACOTTA : Blocks.BRICKS));
			for (int x = 0; x <= a; x++) for (int z = -1; z <= c + 1; z++) h.put(x, 7 + (int) Math.round(3 * Math.sin(Math.PI * (z + 1) / (c + 2.0))), z, b(Blocks.POLISHED_DEEPSLATE));
			for (int x = 4; x < a; x += 10) h.box(x, 0, c, x + 4, 3, c, b(Blocks.WEATHERED_CUT_COPPER));
			for (int x = 3; x < a; x += 6) h.put(x, 5, c + 1, b(Blocks.LANTERN));
		}
		Block[] paint = {Blocks.RED_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.BROWN_CONCRETE};
		for (int i = 0; i < 8; i++) {
			int x = from + 44 + i % 3 * 8, z = -1781 + i / 3 * 4, high = 1 + (int) (Noise.chance(from + i, 3, 72) * 3);
			for (int h = 0; h < high; h++) {
				BlockState s = b(paint[(int) (Noise.chance(from + i, h, 73) * paint.length)]);
				d.box(x, Y + h * 3, z, x + 6, Y + h * 3 + 2, z + 2, s);
				for (int y = 0; y < 3; y++) d.put(x, Y + h * 3 + y, z + 1, b(Blocks.IRON_BLOCK));
			}
		}
		for (int x = from + 8; x < from + 70; x += 20) {
			for (int h = 0; h < 7; h++) d.put(x, Y + h, Z - 8, b(Blocks.POLISHED_DEEPSLATE_WALL));
			d.put(x, Y + 7, Z - 8, b(Blocks.PEARLESCENT_FROGLIGHT));
		}
	}

	/** A crane on rails; its arm reaches over the water. */
	private static void crane(Draft d) {
		BlockState red = b(Blocks.ORANGE_CONCRETE), grey = b(Blocks.GRAY_CONCRETE);
		for (int x = 0; x <= 8; x += 8) for (int z = -3; z <= 4; z += 7) d.box(x, 0, z, x, 21, z, red);
		for (int y = 6; y <= 21; y += 5) {
			d.box(0, y, -3, 8, y, -3, red);
			d.box(0, y, 4, 8, y, 4, red);
			d.box(0, y, -3, 0, y, 4, red);
			d.box(8, y, -3, 8, y, 4, red);
		}
		d.box(3, 22, -14, 5, 23, 34, red);
		for (int z = -13; z < 34; z += 3) d.put(4, 24, z, b(Blocks.IRON_BARS));
		d.box(2, 20, -13, 6, 23, -9, grey);
		d.box(6, 18, 2, 8, 20, 4, b(Blocks.LIGHT_BLUE_STAINED_GLASS));
		d.box(4, 25, 0, 4, 33, 0, red);
		for (int i = 0; i < 30; i++) d.put(4, 33 - i * 9 / 30, i + 1, b(Blocks.IRON_BARS));
		d.box(4, 9, 22, 4, 21, 22, b(Blocks.IRON_BARS));
		d.box(1, 6, 21, 7, 8, 23, b(Blocks.BLUE_CONCRETE));
		d.put(4, 34, 0, b(Blocks.REDSTONE_BLOCK));
	}

	private static void pier(Draft d, int x0, int z0, int length) {
		for (int x = x0; x <= x0 + 16; x++) for (int z = z0; z <= z0 + length; z++) {
			d.put(x, Y - 1, z, b(x == x0 || x == x0 + 16 ? Blocks.SMOOTH_STONE : (x + z) % 7 == 0 ? Blocks.STONE : Blocks.LIGHT_GRAY_CONCRETE));
			if ((x - x0) % 8 == 0 && (z - z0) % 9 == 0) for (int y = (int) Strait.height(x, z) - 1; y < Y - 1; y++) d.put(x, y, z, b(Blocks.POLISHED_ANDESITE));
		}
		for (int z = z0 + 6; z < z0 + length; z += 22) {
			for (int h = 0; h < 5; h++) d.put(x0 + 8, Y + h, z, b(Blocks.POLISHED_DEEPSLATE_WALL));
			d.put(x0 + 8, Y + 5, z, b(Blocks.PEARLESCENT_FROGLIGHT));
		}
		d.put(x0 + 8, Y, z0 + length - 1, b(Blocks.POLISHED_DEEPSLATE_WALL));
		d.put(x0 + 8, Y + 1, z0 + length - 1, b(Blocks.REDSTONE_BLOCK));
	}

	/** Half the width of a hull at a place between bow (0) and stern (1). */
	private static double wide(double t, double most) {
		return most * Math.min(1, Math.pow(Math.max(0, t), 0.55) * 1.9) * (t > 0.92 ? 1 - (t - 0.92) * 3 : 1);
	}

	private static void hull(Draft d, int length, double most, int deck, BlockState side, BlockState low) {
		for (int z = 0; z <= length; z++) {
			double w = wide((double) z / length, most);
			for (int y = -4; y <= deck; y++) {
				int r = (int) Math.round(w * (y < 0 ? 1 + y * 0.12 : 1));
				for (int x = -r; x <= r; x++) {
					if (y == deck || Math.abs(x) == r || y == -4) d.put(x, y, z, y < 1 ? low : side);
					else d.put(x, y, z, Ground.AIR);
				}
			}
			int r = (int) Math.round(w);
			if (z % 2 == 0 && r > 1) for (int s = -1; s <= 1; s += 2) d.put(s * r, deck + 1, z, b(Blocks.IRON_BARS));
		}
	}

	/** A container ship. 0, 0, 0 is its bow at the water line. */
	private static void freighter(Draft d) {
		int length = 112;
		hull(d, length, 12, 8, b(Blocks.BLUE_CONCRETE), b(Blocks.RED_TERRACOTTA));
		Block[] paint = {Blocks.RED_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.BROWN_CONCRETE, Blocks.GRAY_CONCRETE};
		for (int z = 18; z < 82; z += 8) for (int x = -9; x < 9; x += 4) {
			int high = 1 + (int) (Noise.chance(x, z, 81) * 4);
			for (int h = 0; h < high; h++) d.box(x, 9 + h * 3, z, x + 2, 11 + h * 3, z + 6, b(paint[(int) (Noise.chance(x + h * 9, z, 82) * paint.length)]));
		}
		d.box(-9, 9, 88, 9, 22, 100, b(Blocks.WHITE_CONCRETE));
		for (int y = 11; y < 23; y += 4) for (int x = -8; x <= 8; x++) if (x % 3 != 0) {
			d.put(x, y, 88, b(Blocks.OCHRE_FROGLIGHT));
			d.put(x, y, 100, b(Blocks.OCHRE_FROGLIGHT));
		}
		d.box(-11, 23, 87, 11, 25, 94, b(Blocks.WHITE_CONCRETE));
		d.box(-11, 24, 87, 11, 24, 87, b(Blocks.BLACK_STAINED_GLASS));
		d.box(-3, 23, 97, 3, 30, 101, b(Blocks.BLUE_CONCRETE));
		d.box(-3, 28, 97, 3, 28, 101, b(Blocks.WHITE_CONCRETE));
		d.box(0, 26, 90, 0, 34, 90, b(Blocks.IRON_BARS));
		d.put(0, 35, 90, b(Blocks.PEARLESCENT_FROGLIGHT));
	}

	/** The ferry that will be the last one some day. */
	private static void ferry(Draft d) {
		int length = 84;
		hull(d, length, 10, 5, b(Blocks.WHITE_CONCRETE), b(Blocks.BLUE_CONCRETE));
		for (int z = 14; z < 72; z++) {
			for (int f = 0; f < 3; f++) {
				if (z < 14 + f * 5 || z > 71 - f * 4) continue;
				int r = 8 - f;
				for (int y = 6 + f * 4; y < 10 + f * 4; y++) for (int s = -1; s <= 1; s += 2) d.put(s * r, y, z, b(y % 4 == 3 && z % 3 != 0 ? z % 4 == 0 ? Blocks.OCHRE_FROGLIGHT : Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.WHITE_CONCRETE));
				d.box(-r, 9 + f * 4, z, r, 9 + f * 4, z, b(Blocks.LIGHT_GRAY_CONCRETE));
			}
		}
		for (int f = 0; f < 3; f++) for (int end = 0; end < 2; end++) d.box(-8 + f, 6 + f * 4, end == 0 ? 14 + f * 5 : 71 - f * 4, 8 - f, 9 + f * 4, end == 0 ? 14 + f * 5 : 71 - f * 4, b(Blocks.WHITE_CONCRETE));
		d.box(-7, 18, 25, 7, 20, 32, b(Blocks.WHITE_CONCRETE));
		d.box(-7, 19, 25, 7, 19, 25, b(Blocks.BLACK_STAINED_GLASS));
		d.box(-2, 18, 46, 2, 25, 52, b(Blocks.ORANGE_CONCRETE));
		d.box(-2, 24, 46, 2, 25, 52, b(Blocks.BLACK_CONCRETE));
		for (int z = 30; z < 66; z += 9) for (int s = -1; s <= 1; s += 2) d.box(s * 7, 18, z, s * 7, 19, z + 5, b(Blocks.ORANGE_CONCRETE));
	}

	private static void boat(Draft d, int n) {
		Block[] paint = {Blocks.BLUE_CONCRETE, Blocks.RED_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.ORANGE_CONCRETE};
		hull(d, 16, 3, 1, b(paint[n % paint.length]), b(Blocks.BROWN_CONCRETE));
		d.box(-1, 2, 9, 1, 4, 12, b(Blocks.WHITE_CONCRETE));
		d.box(-1, 3, 9, 1, 3, 9, b(Blocks.LIGHT_BLUE_STAINED_GLASS));
		d.box(0, 2, 6, 0, 8, 6, b(Blocks.SPRUCE_FENCE));
		d.put(0, 5, 11, b(Blocks.LANTERN).setValue(LanternBlock.HANGING, false));
	}

	/** White and red, on rocks at the end of the harbour. */
	private static void lighthouse(Draft d) {
		int x = LIGHT_X, z = LIGHT_Z, foot = Strait.SEA + 3;
		for (int a = -13; a <= 13; a++) for (int c = -13; c <= 13; c++) {
			double r = Math.hypot(a, c) + 3 * Noise.waves(x + a, z + c, 12, 2, 91);
			int top = (int) (foot + 2 - r * 0.42), low = (int) Strait.height(x + a, z + c) - 1;
			if (r < 13) for (int y = low; y < top; y++) d.put(x + a, y, z + c, b(Noise.chance(x + a, z + c + y, 92) < 0.4 ? Blocks.ANDESITE : Blocks.STONE));
		}
		for (int y = foot; y < LIGHT_Y - 2; y++) {
			double r = 4.6 - 1.7 * (y - foot) / (LIGHT_Y - foot);
			d.round(x, z, r, y, y, Ground.AIR);
			d.pipe(x, z, r, y, y, b((y - foot) / 7 % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE));
		}
		// from far away only what lies on top is seen, so the balcony is as white as the tower
		d.round(x, z, 4.6, LIGHT_Y - 2, LIGHT_Y - 2, b(Blocks.WHITE_CONCRETE));
		d.pipe(x, z, 4.6, LIGHT_Y - 1, LIGHT_Y - 1, b(Blocks.IRON_BARS));
		d.pipe(x, z, 2.4, LIGHT_Y - 1, LIGHT_Y + 1, b(Blocks.GLASS));
		d.box(x, LIGHT_Y - 1, z, x, LIGHT_Y + 1, z, b(Blocks.SEA_LANTERN));
		d.round(x, z, 3, LIGHT_Y + 2, LIGHT_Y + 2, b(Blocks.RED_CONCRETE));
		d.round(x, z, 1.6, LIGHT_Y + 3, LIGHT_Y + 3, b(Blocks.RED_CONCRETE));
		d.put(x, LIGHT_Y + 4, z, b(Blocks.LIGHTNING_ROD));
		// the keeper's house
		d.box(x - 10, foot - 1, z + 2, x - 5, foot - 1, z + 8, b(Blocks.STONE_BRICKS));
		d.walls(x - 10, foot, z + 2, x - 5, foot + 3, z + 8, b(Blocks.WHITE_CONCRETE));
		d.clear(x - 9, foot, z + 3, x - 6, foot + 3, z + 7);
		for (int i = 0; i < 4; i++) for (int c = z + 1; c <= z + 9; c++) {
			d.put(x - 11 + i, foot + 4 + i, c, b(Blocks.BRICK_STAIRS).setValue(StairBlock.FACING, Direction.EAST));
			d.put(x - 4 - i, foot + 4 + i, c, b(Blocks.BRICK_STAIRS).setValue(StairBlock.FACING, Direction.WEST));
		}
		d.put(x - 8, foot + 1, z + 8, b(Blocks.OCHRE_FROGLIGHT));
		d.put(x - 5, foot, z + 5, b(Blocks.SPRUCE_DOOR).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
	}
}
