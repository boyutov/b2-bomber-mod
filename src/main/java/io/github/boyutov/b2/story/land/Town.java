package io.github.boyutov.b2.story.land;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Streets and houses. Every block between two streets is drawn for itself, and always the same way. */
final class Town {
	/** From one street to the next, and how wide a street is with its pavements. */
	private static final int PITCH = 48, STREET = 9;

	/** How people build: walls, roofs, and whether the roofs are flat. */
	private record Style(BlockState[] walls, Block[] roofs, BlockState foot, BlockState pave, BlockState plaza, boolean flat, Block leaves, Block log) {
	}

	private static BlockState b(Block block) {
		return block.defaultBlockState();
	}

	private static final Style NORTH = new Style(new BlockState[] {b(Blocks.WHITE_CONCRETE), b(Blocks.LIGHT_GRAY_CONCRETE), b(Blocks.BRICKS), b(Blocks.WHITE_TERRACOTTA), b(Blocks.RED_TERRACOTTA), b(Blocks.LIGHT_BLUE_TERRACOTTA), b(Blocks.YELLOW_TERRACOTTA), b(Blocks.SMOOTH_SANDSTONE)},
			new Block[] {Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS}, b(Blocks.STONE_BRICKS), b(Blocks.ANDESITE), b(Blocks.POLISHED_ANDESITE), false, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_LOG);
	private static final Style SOUTH = new Style(new BlockState[] {b(Blocks.SMOOTH_SANDSTONE), b(Blocks.WHITE_TERRACOTTA), b(Blocks.CUT_SANDSTONE), b(Blocks.ORANGE_TERRACOTTA), b(Blocks.SMOOTH_RED_SANDSTONE), b(Blocks.WHITE_CONCRETE), b(Blocks.YELLOW_TERRACOTTA)},
			new Block[] {Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.CUT_COPPER_STAIRS, Blocks.SMOOTH_RED_SANDSTONE_STAIRS}, b(Blocks.SANDSTONE), b(Blocks.SMOOTH_STONE), b(Blocks.CUT_RED_SANDSTONE), true, Blocks.ACACIA_LEAVES, Blocks.ACACIA_LOG);

	private final Style style;
	private final int x0, z0, y, seed;
	/** Middle of the town: the higher the houses, the nearer they stand to it. */
	private final int cx, cz;
	private final double reach, high;

	private Town(Style style, int x0, int z0, int x1, int z1, int y, int seed, int cx, int cz, double high) {
		this.style = style;
		this.x0 = x0;
		this.z0 = z0;
		this.y = y;
		this.seed = seed;
		this.cx = cx;
		this.cz = cz;
		this.high = high;
		reach = Math.hypot(x1 - x0, z1 - z0) / 2;
	}

	/** @param high floors of the highest houses, @param south built the way the south builds, @param free a block that stays empty, column * 100 + row, or -1 */
	static void sites(List<Site> all, boolean south, int x0, int z0, int x1, int z1, int y, int seed, int cx, int cz, double high, int free) {
		Town t = new Town(south ? SOUTH : NORTH, x0, z0, x1, z1, y, seed, cx, cz, high);
		for (int i = 0; x0 + (i + 1) * PITCH - 1 <= x1; i++) {
			for (int j = 0; z0 + (j + 1) * PITCH - 1 <= z1; j++) {
				if (i * 100 + j == free) continue;
				int bx = i, bz = j, x = x0 + i * PITCH, z = z0 + j * PITCH;
				// the edge of a town is ragged
				double off = Math.hypot((x + PITCH / 2 - cx) / (double) (x1 - x0), (z + PITCH / 2 - cz) / (double) (z1 - z0)) * 2;
				if (off > 0.86 + 0.34 * Noise.chance(i, j, seed + 1)) continue;
				all.add(new Site(x, z, x + PITCH - 1, z + PITCH - 1, d -> t.block(d, bx, bz)));
			}
		}
	}

	private double chance(int a, int b, int n) {
		return Noise.chance(a * 31 + b, n, seed + 17);
	}

	private void block(Draft d, int i, int j) {
		int x = x0 + i * PITCH, z = z0 + j * PITCH, w = PITCH - STREET;
		street(d, x, z);
		int k = i * 100 + j;
		double near = 1 - Math.min(1, Math.hypot(x + PITCH / 2 - cx, z + PITCH / 2 - cz) / reach), luck = chance(k, 0, 1);
		if (near > 0.88) plaza(d.at(x + STREET, y, z + STREET), w);
		else if (luck < 0.10) park(d.at(x + STREET, y, z + STREET), w, k);
		else if (near * high + luck * 3 > high * 0.72 && high > 5) towers(d.at(x + STREET, y, z + STREET), w, k, near);
		else lots(d.at(x + STREET, y, z + STREET), w, k, near);
	}

	/** The street in the west and the one in the north of a block. */
	private void street(Draft d, int x, int z) {
		for (int a = 0; a < PITCH; a++) for (int c = 0; c < PITCH; c++) {
			boolean west = a < STREET, north = c < STREET;
			if (!west && !north) continue;
			int across = west && !north ? a : c, along = west && !north ? c : a;
			boolean crossing = west && north, walk = !crossing && (across < 2 || across >= STREET - 2) || crossing && (a < 2 || a >= STREET - 2) && (c < 2 || c >= STREET - 2);
			BlockState s = walk ? style.pave : Noise.chance(x + a, z + c, 5) < 0.06 ? b(Blocks.CYAN_TERRACOTTA) : b(Blocks.GRAY_CONCRETE);
			if (!walk && !crossing && across == STREET / 2 && along % 6 < 3) s = b(Blocks.WHITE_CONCRETE);
			d.put(x + a, y - 1, z + c, s);
			d.put(x + a, y - 2, z + c, b(Blocks.STONE));
		}
		for (int a = STREET + 5; a < PITCH; a += 13) {
			lamp(d, x + 1, z + a, Direction.EAST);
			lamp(d, x + a, z + STREET - 2, Direction.NORTH);
		}
		for (int n = 0; n < 5; n++) {
			if (Noise.chance(x + n, z, 61) > 0.55) continue;
			int at = STREET + 3 + n * 8;
			if (n % 2 == 0) car(d, x + 2, z + at, false, x + n);
			else car(d, x + at, z + STREET - 3, true, z + n);
		}
	}

	private void lamp(Draft d, int x, int z, Direction out) {
		for (int h = 0; h < 5; h++) d.put(x, y + h, z, b(Blocks.POLISHED_DEEPSLATE_WALL));
		d.put(x, y + 5, z, b(Blocks.DEEPSLATE_TILE_SLAB));
		d.put(x + out.getStepX(), y + 5, z + out.getStepZ(), b(Blocks.DEEPSLATE_TILE_SLAB));
		d.put(x + out.getStepX(), y + 4, z + out.getStepZ(), b(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
	}

	private void car(Draft d, int x, int z, boolean along, int n) {
		Block[] paint = {Blocks.RED_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.BLACK_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE, Blocks.GREEN_CONCRETE};
		BlockState body = b(paint[Math.floorMod(n * 7, paint.length)]);
		for (int i = 0; i < 4; i++) {
			int a = along ? x + i : x, c = along ? z : z + i;
			d.put(a, y, c, i == 0 || i == 3 ? b(Blocks.POLISHED_BLACKSTONE_SLAB) : body);
			if (i == 1 || i == 2) d.put(a, y + 1, c, b(Blocks.BLACK_STAINED_GLASS));
		}
	}

	private void ground(Draft d, int w, BlockState s) {
		d.box(0, -1, 0, w - 1, -1, w - 1, s);
		d.box(0, -2, 0, w - 1, -2, w - 1, b(Blocks.DIRT));
	}

	private void tree(Draft d, int x, int z, int n) {
		int h = 4 + Math.floorMod(n, 3);
		BlockState leaves = b(style.leaves).setValue(LeavesBlock.PERSISTENT, true);
		d.ball(x, h, z, 2.3, h - 2, leaves);
		if (!style.flat) for (int i = 0; i < 2; i++) d.put(x, h + 3 + i, z, leaves);
		d.box(x, 0, z, x, h, z, b(style.log));
	}

	private void park(Draft d, int w, int k) {
		ground(d, w, b(style.flat ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK));
		for (int i = 0; i < w; i++) for (int o = -1; o <= 1; o++) {
			d.put(i, -1, w / 2 + o, b(Blocks.DIRT_PATH));
			d.put(w / 2 + o, -1, i, b(Blocks.DIRT_PATH));
		}
		d.round(w / 2, w / 2, 5, -1, -1, style.plaza);
		d.pipe(w / 2, w / 2, 3, 0, 0, b(Blocks.STONE_BRICKS));
		d.round(w / 2, w / 2, 2, 0, 0, b(Blocks.WATER));
		for (int n = 0; n < 16; n++) {
			int x = 3 + (int) (chance(k, n, 3) * (w - 6)), z = 3 + (int) (chance(k, n, 4) * (w - 6));
			if (Math.abs(x - w / 2) > 5 && Math.abs(z - w / 2) > 5) tree(d, x, z, n + k);
		}
	}

	/** The middle of the town: a hall with a clock tower, and a square with a fountain. */
	private void plaza(Draft d, int w) {
		ground(d, w, style.plaza);
		for (int i = 0; i < w; i += 6) for (int j = 0; j < w; j++) {
			d.put(i, -1, j, style.pave);
			d.put(j, -1, i, style.pave);
		}
		int c = w / 2;
		d.pipe(c, w - 11, 5, 0, 0, b(Blocks.SMOOTH_STONE));
		d.round(c, w - 11, 4, 0, 0, b(Blocks.WATER));
		d.box(c, 0, w - 11, c, 3, w - 11, b(Blocks.POLISHED_ANDESITE));
		d.put(c, 4, w - 11, b(Blocks.WATER));
		BlockState wall = style.walls[0], edge = style.foot;
		house(d.at(3, 0, 2), w - 6, 12, 3, wall, style.roofs[0], 7);
		// the tower
		d.box(c - 3, 0, 1, c + 3, 24, 7, wall);
		d.clear(c - 2, 0, 2, c + 2, 23, 6);
		for (int h = 4; h <= 24; h += 5) d.walls(c - 3, h, 1, c + 3, h, 7, edge);
		for (int side = 0; side < 2; side++) {
			int z = side == 0 ? 0 : 8;
			for (int a = -2; a <= 2; a++) for (int h = -2; h <= 2; h++) if (a * a + h * h < 7) d.put(c + a, 19 + h, z, b(a == 0 && h >= 0 || h == 0 && a >= 0 ? Blocks.BLACK_CONCRETE : Blocks.OCHRE_FROGLIGHT));
		}
		for (int h = 0; h < 7; h++) d.walls(c - 3 + h / 2, 25 + h, 1 + h / 2, c + 3 - h / 2, 25 + h, 7 - h / 2, b(style.flat ? Blocks.OXIDIZED_CUT_COPPER : Blocks.DEEPSLATE_TILES));
		d.box(c, 32, 4, c, 36, 4, b(Blocks.LIGHTNING_ROD));
		for (int i = 0; i < 4; i++) tree(d, i < 2 ? 5 : w - 6, i % 2 == 0 ? w - 7 : w - 16, i);
	}

	/** Small houses with gardens. */
	private void lots(Draft d, int w, int k, double near) {
		ground(d, w, b(style.flat ? Blocks.PACKED_MUD : Blocks.GRASS_BLOCK));
		int floors = 1 + (int) (near * Math.min(high, 5) * 0.8);
		int half = w / 2;
		for (int n = 0; n < 4; n++) {
			if (chance(k, n, 5) < 0.09) {
				for (int t = 0; t < 4; t++) tree(d, (n % 2) * half + 4 + (int) (chance(k, n * 5 + t, 6) * 11), (n / 2) * half + 4 + (int) (chance(k, n * 5 + t, 7) * 11), t + n);
				continue;
			}
			int a = 11 + (int) (chance(k, n, 8) * 6), c = 9 + (int) (chance(k, n, 9) * 6), x = n % 2 == 0 ? 1 : w - 1 - a, z = n < 2 ? 1 : w - 1 - c;
			int up = Math.max(1, Math.min(6, floors + (chance(k, n, 10) < 0.4 ? 1 : 0) - (chance(k, n, 11) < 0.25 ? 1 : 0)));
			house(d.at(x, 0, z), a, c, up, style.walls[(int) (chance(k, n, 12) * style.walls.length)], style.roofs[(int) (chance(k, n, 13) * style.roofs.length)], k * 4 + n);
			tree(d, n % 2 == 0 ? half - 2 : half + 2, n < 2 ? 5 + n : w - 6 - n, n + k);
		}
	}

	/** High houses of concrete and glass. */
	private void towers(Draft d, int w, int k, double near) {
		ground(d, w, style.plaza);
		int n = chance(k, 1, 20) < 0.45 ? 1 : 2;
		BlockState[] glass = {b(Blocks.LIGHT_BLUE_STAINED_GLASS), b(Blocks.CYAN_STAINED_GLASS), b(Blocks.GRAY_STAINED_GLASS), b(Blocks.BLUE_STAINED_GLASS)};
		for (int t = 0; t < n; t++) {
			int a = n == 1 ? 25 : 16, c = n == 1 ? 22 : 30, x = n == 1 ? 7 : 1 + t * 20, z = n == 1 ? 8 : 4, floors = Math.max(5, (int) (high * (0.55 + 0.5 * near) * (0.72 + 0.4 * chance(k, t, 21))));
			BlockState wall = b(chance(k, t, 22) < 0.5 ? Blocks.WHITE_CONCRETE : chance(k, t, 23) < 0.5 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.GRAY_CONCRETE), pane = glass[(int) (chance(k, t, 24) * glass.length)];
			boolean curtain = chance(k, t, 25) < 0.55;
			Draft h = d.at(x, 0, z);
			for (int f = 0; f < floors; f++) {
				int low = f * 4;
				h.walls(0, low, 0, a, low + 3, c, f == 0 ? b(Blocks.POLISHED_ANDESITE) : wall);
				h.box(1, low + 3, 1, a - 1, low + 3, c - 1, b(Blocks.SMOOTH_STONE));
				for (int i = 1; i < a; i++) for (int y = 0; y < (curtain ? 3 : 2); y++) if (curtain || i % 3 != 0) {
					h.put(i, low + y + (curtain ? 0 : 1), 0, pane);
					h.put(i, low + y + (curtain ? 0 : 1), c, pane);
				}
				for (int i = 1; i < c; i++) for (int y = 0; y < (curtain ? 3 : 2); y++) if (curtain || i % 3 != 0) {
					h.put(0, low + y + (curtain ? 0 : 1), i, pane);
					h.put(a, low + y + (curtain ? 0 : 1), i, pane);
				}
				// somebody is still working
				for (int l = 0; l < 6; l++) if (chance(k * 7 + f, l, 26) < 0.62) h.put(2 + (int) (chance(k + f, l, 27) * (a - 4)), low + 2, l % 2 == 0 ? 2 : c - 2, b(l % 3 == 0 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.OCHRE_FROGLIGHT));
			}
			int top = floors * 4;
			h.walls(0, top, 0, a, top, c, wall);
			h.box(3, top, 3, 9, top + 2, 8, b(Blocks.LIGHT_GRAY_CONCRETE));
			h.box(a - 4, top, c - 4, a - 4, top + 7, c - 4, b(Blocks.IRON_BARS));
			h.put(a - 4, top + 8, c - 4, b(Blocks.REDSTONE_BLOCK));
			h.clear(a / 2 - 1, 0, c, a / 2 + 1, 2, c);
		}
	}

	/** A house with windows, a door, light in some rooms, and a roof. 0, 0, 0 is a corner of the ground floor. */
	private void house(Draft d, int a, int c, int floors, BlockState wall, Block roof, int n) {
		int top = floors * 4;
		d.box(0, -1, 0, a, -1, c, style.foot);
		d.walls(0, 0, 0, a, top - 1, c, wall);
		d.walls(0, 0, 0, a, 0, c, style.foot);
		d.clear(1, 0, 1, a - 1, top - 1, c - 1);
		for (int f = 0; f < floors; f++) {
			int low = f * 4;
			if (f > 0) d.box(1, low - 1, 1, a - 1, low - 1, c - 1, b(Blocks.SPRUCE_PLANKS));
			for (int i = 2; i < a - 1; i++) if (i % 4 < 2) for (int y = 1; y < 3; y++) {
				d.put(i, low + y, 0, b(Blocks.GLASS));
				d.put(i, low + y, c, b(Blocks.GLASS));
			}
			for (int i = 2; i < c - 1; i++) if (i % 4 < 2) for (int y = 1; y < 3; y++) {
				d.put(0, low + y, i, b(Blocks.GLASS));
				d.put(a, low + y, i, b(Blocks.GLASS));
			}
			if (chance(n, f, 30) < 0.66) d.put(a / 2, low + 2, c / 2, b(Blocks.OCHRE_FROGLIGHT));
			if (chance(n, f, 31) < 0.4) d.put(2, low + 2, 2, b(Blocks.OCHRE_FROGLIGHT));
		}
		d.put(a / 2, 0, c, b(Blocks.DARK_OAK_PLANKS));
		d.put(a / 2, 1, c, b(Blocks.DARK_OAK_PLANKS));
		d.put(a / 2, 2, c, wall);
		if (style.flat) {
			d.box(0, top, 0, a, top, c, wall);
			d.walls(0, top + 1, 0, a, top + 1, c, b(roof).setValue(StairBlock.FACING, Direction.NORTH));
			d.walls(0, top + 1, 0, a, top + 1, c, wall);
			if (n % 3 == 0) d.box(2, top + 1, 2, 4, top + 2, 4, b(Blocks.WHITE_CONCRETE));
			if (n % 4 == 1) for (int i = 3; i < a - 2; i++) d.box(i, top + 3, 2, i, top + 3, c - 2, b(i % 2 == 0 ? Blocks.ORANGE_WOOL : Blocks.WHITE_WOOL));
			return;
		}
		// the ridge runs along x
		for (int i = 0; i * 2 <= c + 2; i++) {
			int h = top + i, z0 = i - 1, z1 = c + 1 - i;
			for (int x = -1; x <= a + 1; x++) {
				if (z0 < z1) {
					d.put(x, h, z0, b(roof).setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, Half.BOTTOM));
					d.put(x, h, z1, b(roof).setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM));
				} else if (z0 == z1) d.put(x, h, z0, b(Blocks.DEEPSLATE_TILE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM));
			}
			for (int z = z0 + 1; z < z1; z++) {
				d.put(0, h, z, wall);
				d.put(a, h, z, wall);
			}
		}
		if (n % 2 == 0) d.box(a - 3, top, c / 2 + 2, a - 3, top + c / 2 + 2, c / 2 + 2, b(Blocks.BRICKS));
	}
}
