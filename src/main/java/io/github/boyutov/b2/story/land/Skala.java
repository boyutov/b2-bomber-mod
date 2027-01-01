package io.github.boyutov.b2.story.land;

import static net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
import static net.minecraft.world.level.block.Rotation.CLOCKWISE_90;
import static net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
import static net.minecraft.world.level.block.Rotation.NONE;

import io.github.boyutov.b2.world.Runway;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The airbase "Skala": the runway to the sea, hangars, the tower, the staff, the canteen and the quarters. */
public final class Skala {
	/** First free height on the ground of the base, and the ground itself. */
	public static final int F = Strait.BASE_Y, G = F - 1;
	/** The runway: middle, northern end, length, half its width. South of it is the sea. */
	public static final int RUNWAY_X = -4600, RUNWAY_NORTH = -2400, RUNWAY_LENGTH = 420, RUNWAY_HALF = 14;
	public static final Runway RUNWAY = new Runway(new BlockPos(RUNWAY_X, F, RUNWAY_NORTH), Direction.SOUTH, RUNWAY_LENGTH, 2 * RUNWAY_HALF + 1);
	/** The old taxiway beside it. */
	public static final int TAXI_X = -4520, TAXI_NORTH = -2415, TAXI_SOUTH = -1944, TAXI_HALF = 7;
	/** Front of the hangars, and the middle of each of them, counted from the south. */
	public static final int HANGAR_X = -4441;
	public static final int[] HANGAR_Z = {-2138, -2180, -2222, -2264, -2306};
	static final int DEEP = 34, WIDE = 16;

	private static final BlockState SLAB_TOP = Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
	private static final BlockState PALE = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), WHITE = Blocks.WHITE_CONCRETE.defaultBlockState(), GRAY = Blocks.GRAY_CONCRETE.defaultBlockState(), BLACK = Blocks.BLACK_CONCRETE.defaultBlockState(), YELLOW = Blocks.YELLOW_CONCRETE.defaultBlockState();
	private static final BlockState SMOOTH = Blocks.SMOOTH_STONE.defaultBlockState(), TILES = Blocks.DEEPSLATE_TILES.defaultBlockState(), IRON = Blocks.IRON_BLOCK.defaultBlockState(), GLASS = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), CLEAR = Blocks.GLASS.defaultBlockState();
	private static final BlockState LAMP = Blocks.SEA_LANTERN.defaultBlockState(), WARM = Blocks.OCHRE_FROGLIGHT.defaultBlockState(), COLD = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), GREEN = Blocks.VERDANT_FROGLIGHT.defaultBlockState();

	private Skala() {
	}

	/** Rooms that have a sound of their own. */
	public enum Room { HANGAR, CANTEEN, STAFF, TOWER }

	/** In which of them somebody is, or null. */
	public static @Nullable Room room(Vec3 at) {
		if (at.y > F + CAB - 1 && at.y < F + CAB + 5) return Math.abs(at.x + 4473.5) < 5.5 && Math.abs(at.z + 2089.5) < 5.5 ? Room.TOWER : null;
		if (at.y < F - 1 || at.y > F + 15) return null;
		if (at.x > HANGAR_X && at.x < HANGAR_X + DEEP) for (int z : HANGAR_Z) if (Math.abs(at.z - z) < WIDE) return Room.HANGAR;
		if (at.y > F + 8) return null;
		if (at.x > -4456 && at.x < -4423 && at.z > -2068 && at.z < -2043 && at.y < F + 5.2) return Room.CANTEEN;
		return at.x > -4394 && at.x < -4359 && at.z > -2148 && at.z < -2125 ? Room.STAFF : null;
	}

	/** Somebody is on the base, or not high above it. */
	public static boolean near(Vec3 at) {
		return at.x > -4880 && at.x < -4300 && at.z > -2600 && at.z < -1780 && at.y < F + 75;
	}

	static void sites(List<Site> all) {
		all.add(new Site(-4684, -2524, -4316, -1936, Skala::build));
		// the lights that lead down to the runway stand on poles, some of them in the bay
		all.add(new Site(RUNWAY_X - 10, -1935, RUNWAY_X + 10, -1790, Skala::lights));
		all.add(new Site(-4860, -2580, -4820, -2540, Skala::station));
	}

	private static void build(Draft d) {
		runway(d);
		taxiway(d);
		apron(d);
		for (int i = 0; i < HANGAR_Z.length; i++) hangar(d.at(HANGAR_X, F, HANGAR_Z[i]), i);
		roads(d);
		tower(d.at(-4474, F, -2090));
		staff(d.at(-4394, F, -2148));
		canteen(d.at(-4456, F, -2068));
		quarters(d.at(-4392, F, -2086));
		depot(d);
		bunkers(d);
		fence(d);
		greens(d);
		lamps(d);
		vehicles(d);
	}

	// ---- surfaces ---------------------------------------------------------------------------------------------------------

	private static BlockState asphalt(int x, int z) {
		double c = Noise.chance(x, z, 201);
		return c < 0.05 ? Blocks.CYAN_TERRACOTTA.defaultBlockState() : c < 0.07 ? BLACK : GRAY;
	}

	private static BlockState white(int x, int z) {
		return Noise.chance(x, z, 202) < 0.08 ? PALE : WHITE;
	}

	private static void runway(Draft d) {
		for (int i = -6; i < RUNWAY_LENGTH + 6; i++) {
			for (int j = -RUNWAY_HALF - 3; j <= RUNWAY_HALF + 3; j++) {
				int x = RUNWAY_X - j, z = RUNWAY_NORTH + i;
				boolean paved = i >= 0 && i < RUNWAY_LENGTH && Math.abs(j) <= RUNWAY_HALF;
				d.put(x, G, z, paved ? paint(i, j, x, z) : Noise.chance(x, z, 203) < 0.6 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
			}
		}
	}

	/** The surface at so many blocks from the northern end and to the right of the middle. */
	private static BlockState paint(int i, int j, int x, int z) {
		int a = Math.abs(j), end = Math.min(i, RUNWAY_LENGTH - 1 - i), h = RUNWAY_HALF;
		boolean far = i > RUNWAY_LENGTH / 2;
		if (end == 0 && a % 3 == 0) return GREEN;
		if (a == h) return (end + 6) % 12 == 0 ? end < 72 ? WARM : LAMP : asphalt(x, z);
		if (a == h - 1) return white(x, z);
		if (end >= 4 && end < 18) return a >= 2 && a <= h - 3 && a % 3 != 1 ? white(x, z) : asphalt(x, z);
		if (end >= 22 && end < 32) {
			// "18" for those who fly south, "36" for the others
			String number = far ? "36" : "18";
			int column = (far ? -j : j) + 3, row = 4 - (end - 22) / 2;
			if (column >= 0 && column < 7 && column != 3) {
				int digit = number.charAt(column < 3 ? 0 : 1) - '0', c = column < 3 ? column : column - 4;
				int[] shapes = {0, 0b010_110_010_010_111, 0, 0b111_001_111_001_111, 0, 0, 0b111_100_111_101_111, 0, 0b111_101_111_101_111};
				if ((shapes[digit] >> 14 - row * 3 - c & 1) != 0) return white(x, z);
			}
			return asphalt(x, z);
		}
		if (end >= 52 && end < 66 && (a == 5 || a == 6)) return white(x, z);
		if ((end >= 84 && end < 92 || end >= 108 && end < 116) && a == 5) return white(x, z);
		if (a == 0 && end > 38 && end % 14 < 8) return white(x, z);
		if (end > 38 && end < 120 && (a >= 4 && a <= 7 || a <= 1) && Noise.chance(x, z, 204) < 0.32 - Math.abs(end - 66) / 200.0) return BLACK;
		return asphalt(x, z);
	}

	private static void taxiway(Draft d) {
		for (int z = TAXI_NORTH; z <= TAXI_SOUTH; z++) {
			for (int x = TAXI_X - TAXI_HALF - 2; x <= TAXI_X + TAXI_HALF + 2; x++) {
				int a = Math.abs(x - TAXI_X);
				double c = Noise.chance(x, z, 205);
				// it is older than everything else here: patched, cracked and a little overgrown
				BlockState s = a > TAXI_HALF ? c < 0.5 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState() : a == TAXI_HALF && c < 0.3 ? Blocks.COARSE_DIRT.defaultBlockState() : c < 0.035 ? Blocks.GRAVEL.defaultBlockState() : c < 0.12 ? Blocks.CYAN_TERRACOTTA.defaultBlockState()
						: c < 0.17 ? Blocks.STONE.defaultBlockState() : Noise.waves(x, z, 21, 2, 206) > 0.3 ? PALE : GRAY;
				if (a == 0 && z % 4 != 0) s = c < 0.2 ? s : YELLOW;
				if (a == TAXI_HALF - 1 && Math.floorMod(z, 16) == 0) s = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
				d.put(x, G, z, s);
				if (a >= TAXI_HALF && c > 0.86) d.put(x, F, z, Blocks.SHORT_GRASS);
			}
		}
		for (int middle : new int[] {-2391, -2200, -1998}) {
			for (int z = middle - 7; z <= middle + 7; z++) {
				for (int x = RUNWAY_X + RUNWAY_HALF + 1; x < TAXI_X - TAXI_HALF; x++) {
					boolean stop = x >= RUNWAY_X + RUNWAY_HALF + 9 && x <= RUNWAY_X + RUNWAY_HALF + 10;
					d.put(x, G, z, stop && z % 2 == 0 ? YELLOW : z == middle && x % 4 != 0 ? YELLOW : asphalt(x, z));
				}
			}
		}
	}

	private static void apron(Draft d) {
		for (int x = TAXI_X + TAXI_HALF + 1; x <= HANGAR_X; x++) {
			for (int z = -2332; z <= -2106; z++) {
				boolean joint = Math.floorMod(x, 10) == 0 || Math.floorMod(z, 10) == 0;
				double c = Noise.chance(x, z, 207), oil = Noise.waves(x, z, 9, 2, 208);
				d.put(x, G, z, joint ? Blocks.ANDESITE.defaultBlockState() : oil > 0.6 ? Blocks.CYAN_TERRACOTTA.defaultBlockState() : c < 0.1 ? Blocks.STONE.defaultBlockState() : c < 0.13 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : PALE);
			}
		}
		// yellow lines from the taxiway into every hangar, and a box for the aircraft in front of it
		for (int z : HANGAR_Z) {
			for (int x = TAXI_X + 1; x <= HANGAR_X; x++) d.put(x, G, z, YELLOW);
			for (int x = HANGAR_X - 40; x <= HANGAR_X - 10; x++) {
				if (x % 3 == 0) continue;
				d.put(x, G, z - 12, Blocks.RED_CONCRETE);
				d.put(x, G, z + 12, Blocks.RED_CONCRETE);
			}
		}
	}

	private static void roads(Draft d) {
		// the street behind the hangars, and the way to the gate
		street(d, -4402, -2474, -4402, -1990);
		street(d, -4402, -2110, -4478, -2110);
		street(d, -4402, -2240, -4316, -2240);
		street(d, -4402, -2020, -4470, -2020);
	}

	private static void street(Draft d, int x0, int z0, int x1, int z1) {
		boolean along = x0 == x1;
		for (int x = Math.min(x0, x1) - 4; x <= Math.max(x0, x1) + 4; x++) {
			for (int z = Math.min(z0, z1) - 4; z <= Math.max(z0, z1) + 4; z++) {
				int a = along ? Math.abs(x - x0) : Math.abs(z - z0), l = along ? z : x;
				d.put(x, G, z, a == 4 ? SMOOTH : a == 0 && Math.floorMod(l, 7) < 3 ? white(x, z) : asphalt(x, z));
			}
		}
	}

	// ---- helpers ------------------------------------------------------------------------------------------------------------

	static BlockState stairs(Block block, Direction to) {
		return block.defaultBlockState().setValue(StairBlock.FACING, to);
	}

	static BlockState stairsUp(Block block, Direction to) {
		return stairs(block, to).setValue(StairBlock.HALF, Half.TOP);
	}

	static BlockState slab(Block block, boolean top) {
		return block.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	static BlockState flap(Block block, Direction to, boolean top, boolean open) {
		return block.defaultBlockState().setValue(TrapDoorBlock.FACING, to).setValue(TrapDoorBlock.HALF, top ? Half.TOP : Half.BOTTOM).setValue(TrapDoorBlock.OPEN, open);
	}

	/** Panes and bars that are joined to both sides along x, or along z. */
	static BlockState pane(Block block, boolean alongX) {
		BlockState s = block.defaultBlockState();
		return alongX ? s.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true) : s.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
	}

	private static BlockState facing(Block block, Direction to) {
		return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, to);
	}

	// ---- hangars ------------------------------------------------------------------------------------------------------------

	/** Seen from the middle of its front: x goes into the depth, z across. */
	private static void hangar(Draft d, int number) {
		boolean open = number < 3;
		for (int x = 0; x <= DEEP; x++) {
			boolean rib = x % 6 == 0 || x == DEEP;
			for (int z = -WIDE; z <= WIDE; z++) {
				int roof = 5 + (int) Math.round(9 * Math.sqrt(Math.max(0, 1 - z * z / (WIDE + 0.6) / (WIDE + 0.6)))), next = Math.abs(z) == WIDE ? 0 : 5 + (int) Math.round(9 * Math.sqrt(Math.max(0, 1 - (Math.abs(z) + 1.0) * (Math.abs(z) + 1.0) / (WIDE + 0.6) / (WIDE + 0.6))));
				d.put(x, -1, z, Math.abs(z) == 12 && x > 2 && x < DEEP - 3 ? x % 4 < 2 ? YELLOW : BLACK : (x + z) % 9 == 0 ? Blocks.ANDESITE.defaultBlockState() : SMOOTH);
				d.box(x, 0, z, x, roof - 1, z, Ground.AIR);
				// the shell is as thick as the step to the next column
				for (int y = Math.min(roof, next + 1); y <= roof; y++) d.put(x, y, z, rib ? GRAY : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState());
				if (Math.abs(z) == WIDE) for (int y = 0; y <= roof; y++) d.put(x, y, z, y < 2 ? GRAY : rib ? GRAY : PALE);
				if (rib && x > 0 && x < DEEP && Math.abs(z) < WIDE) d.put(x, roof - 1, z, Math.abs(z) == 5 || Math.abs(z) == 10 ? COLD : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
				if (x == DEEP) {
					for (int y = 0; y < roof; y++) d.put(x, y, z, y >= 6 && y <= 8 && Math.abs(z) < 11 && z % 4 != 0 ? GLASS : y < 2 ? GRAY : PALE);
				}
				if (x == 0) {
					for (int y = 0; y < roof; y++) if (y > 9 || Math.abs(z) > 13) d.put(x, y, z, y > 9 && y < 13 && Math.abs(z) < 9 && z % 3 != 0 ? GLASS : y < 2 ? GRAY : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState());
					// the doors run on rails; folded to the sides or shut
					if (Math.abs(z) <= 13 && (!open || Math.abs(z) > 10)) for (int y = 0; y <= 9; y++) d.put(x, y, z, y == 0 ? (z & 1) == 0 ? YELLOW : BLACK : z % 4 == 0 ? Blocks.WAXED_OXIDIZED_COPPER.defaultBlockState() : Blocks.WAXED_OXIDIZED_CUT_COPPER.defaultBlockState());
				}
			}
		}
		// its number above the door, in front of the windows
		d.box(-1, 10, -3, -1, 16, 3, GRAY);
		d.write(String.valueOf(number + 1), -2, 11, -1, 0, 1, 0, 1, 0, WHITE);
		for (int z = -1; z <= 1; z++) for (int y = 11; y < 16; y++) if (d.get(-2, y, z) != null) {
			d.put(-1, y, z, d.get(-2, y, z));
			d.put(-2, y, z, Ground.AIR);
		}
		// the lamps hang too high to light up the floor and the faces of the people on it
		for (int x = 3; x < DEEP; x += 5) for (int z = -12; z <= 12; z += 6) if (d.get(x, 2, z) == null || d.get(x, 2, z).isAir()) d.put(x, 2, z, Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, 14));
		d.box(-1, 9, -12, -1, 9, -12, WARM);
		d.box(-1, 9, 12, -1, 9, 12, WARM);
		// and in front of the door
		if (open) for (int x = -9; x < 0; x += 4) for (int z = -12; z <= 12; z += 6) d.put(x, 3, z, Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, x == -9 ? 11 : 13));
		// a small door at the back, to the street
		d.clear(DEEP, 0, -14, DEEP, 1, -13);
		if (open) workshop(d, number);
	}

	/** Benches, racks, boxes and ladders along the walls of a hangar. */
	private static void workshop(Draft d, int number) {
		int w = WIDE - 1, back = DEEP - 1;
		Direction in = Direction.NORTH;
		// a long bench on the right side
		for (int x = 8; x <= 20; x++) {
			d.put(x, 0, w, x % 4 == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : stairsUp(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
			d.put(x, 2, w, x % 3 == 0 ? Blocks.AIR.defaultBlockState() : flap(Blocks.SPRUCE_TRAPDOOR, in, true, false));
		}
		d.put(9, 1, w, facing(Blocks.ANVIL, Direction.EAST));
		d.put(12, 1, w, Blocks.LANTERN);
		d.put(14, 1, w, Blocks.LIGHTNING_ROD);
		d.put(15, 1, w, Blocks.FLOWER_POT);
		d.put(18, 1, w, facing(Blocks.GRINDSTONE, in));
		d.put(20, 1, w, facing(Blocks.STONECUTTER, in));
		// lockers
		for (int x = 23; x <= 29; x++) {
			d.box(x, 0, w, x, 1, w, x % 2 == 0 ? Blocks.LIGHT_BLUE_TERRACOTTA : Blocks.CYAN_TERRACOTTA);
			d.put(x, 2, w, slab(Blocks.SMOOTH_STONE_SLAB, false));
		}
		// boxes and spare parts on the left
		int[][] boxes = {{5, 0, 3}, {6, 0, 2}, {8, 0, 1}, {12, 0, 2}, {13, 0, 3}, {13, 1, 1}, {17, 0, 1}, {24, 0, 3}, {25, 0, 2}, {26, 0, 2}, {26, 1, 1}};
		for (int[] b : boxes) for (int y = 0; y < b[2]; y++) d.put(b[0], y, -w + b[1], (b[0] + y) % 3 == 0 ? Blocks.SPRUCE_PLANKS : (b[0] + y) % 3 == 1 ? Blocks.BARREL : Blocks.STRIPPED_SPRUCE_WOOD);
		for (int x = 28; x <= 31; x++) d.put(x, 0, -w, Blocks.CAULDRON);
		// wheels
		d.put(21, 0, -w, Blocks.COAL_BLOCK);
		d.put(21, 1, -w, Blocks.COAL_BLOCK);
		d.put(20, 0, -w, Blocks.COAL_BLOCK);
		// a ladder to a gallery at the back
		for (int z = -8; z <= 8; z++) for (int x = back - 2; x <= back; x++) d.put(x, 4, z, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP));
		for (int z = -8; z <= 8; z++) if (z != 7) d.put(back - 2, 5, z, pane(Blocks.IRON_BARS, false));
		for (int y = 0; y <= 4; y++) d.put(back - 2, y, 9, facing(Blocks.LADDER, Direction.WEST).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
		for (int y = 0; y <= 4; y++) d.put(back - 2, y, 8, GRAY);
		// a flag on the back wall
		if (number == 0) flag(d.at(back, 9, 4, CLOCKWISE_90), 0, 0);
		// a fire point
		d.put(1, 1, w, Blocks.RED_CONCRETE);
		d.put(1, 0, w, Blocks.RED_CONCRETE);
		d.put(1, 2, w, Blocks.IRON_TRAPDOOR.defaultBlockState());
	}

	/** Blue sky, white snow and a low sun between them: seven wide, five high. */
	static void flag(Draft d, int x, int y) {
		for (int i = 0; i < 7; i++) {
			for (int j = 0; j < 5; j++) {
				boolean sun = i >= 1 && i <= 2 && j >= 1 && j <= 3 || j == 2 && i == 3;
				d.put(-x - i, y + j, 0, sun ? Blocks.ORANGE_WOOL : j < 2 ? Blocks.WHITE_WOOL : Blocks.BLUE_WOOL);
			}
		}
	}

	// ---- the tower ------------------------------------------------------------------------------------------------------------

	/** Height of the floor of the glass room above the ground. */
	public static final int CAB = 27;

	private static void tower(Draft d) {
		// the house at its foot
		d.box(-6, -1, -6, 6, -1, 6, SMOOTH);
		d.box(-6, 0, -6, 6, 6, 6, WHITE);
		d.clear(-5, 0, -5, 5, 2, 5);
		d.clear(-5, 4, -5, 5, 5, 5);
		for (int s = -1; s <= 1; s += 2) {
			for (int a = -4; a <= 4; a++) {
				if (a % 3 == 0) continue;
				d.box(a, 1, 6 * s, a, 2, 6 * s, GLASS);
				d.box(a, 5, 6 * s, a, 5, 6 * s, GLASS);
				d.box(6 * s, 1, a, 6 * s, 2, a, GLASS);
				d.box(6 * s, 5, a, 6 * s, 5, a, GLASS);
			}
		}
		d.box(-7, 7, -7, 7, 7, 7, SLAB_TOP);
		d.box(-6, 7, -6, 6, 7, 6, GRAY);
		d.clear(-6, 0, 0, -6, 2, 1);
		// the shaft
		for (int y = 7; y < CAB; y++) {
			boolean band = y % 5 == 2;
			d.walls(-3, y, -3, 3, y, 3, band ? GRAY : WHITE);
			d.clear(-2, y, -2, 2, y, 2);
			if (!band) for (int s = -1; s <= 1; s += 2) {
				d.put(3 * s, y, 0, GLASS);
				d.put(0, y, 3 * s, GLASS);
			}
		}
		// a ladder all the way up
		for (int y = 0; y <= CAB; y++) {
			d.put(2, y, -2, facing(Blocks.LADDER, Direction.WEST));
			d.put(3, y, -2, y < 7 ? WHITE : WHITE);
			if (y % 6 == 5 && y < CAB - 1) d.box(-2, y, -2, 1, y, 2, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP));
			if (y % 6 == 4) d.put(-2, y, 2, LAMP);
		}
		// it grows wider towards the top
		for (int k = 0; k < 4; k++) eight(d, CAB - 4 + k, 3 + k, k == 3 ? GRAY : WHITE, true);
		eight(d, CAB - 1, 7, SMOOTH, true);
		eight(d, CAB - 1, 7, GRAY, false);
		d.put(2, CAB - 1, -2, facing(Blocks.LADDER, Direction.WEST));
		for (int y = CAB - 4; y < CAB - 1; y++) d.put(2, y, -2, facing(Blocks.LADDER, Direction.WEST));
		// a gallery around the glass
		ring(d, CAB, 7, pane(Blocks.IRON_BARS, true));
		ring(d, CAB, 5, WHITE);
		for (int y = CAB + 1; y <= CAB + 3; y++) ring(d, y, 5, CLEAR);
		for (int s = -1; s <= 1; s += 2) for (int t = -1; t <= 1; t += 2) for (int y = CAB + 1; y <= CAB + 3; y++) {
			d.put(5 * s, y, 2 * t, GRAY);
			d.put(2 * s, y, 5 * t, GRAY);
		}
		// a door to the gallery in the north
		d.clear(0, CAB, -5, 0, CAB + 1, -5);
		eight(d, CAB + 4, 6, GRAY, true);
		eight(d, CAB + 5, 5, WHITE, true);
		for (int a = -2; a <= 2; a += 2) d.put(a, CAB + 4, 0, WARM);
		d.box(0, CAB + 6, 0, 0, CAB + 11, 0, Blocks.IRON_BARS);
		d.put(0, CAB + 12, 0, Blocks.REDSTONE_BLOCK);
		d.box(-3, CAB + 6, 2, -3, CAB + 8, 2, Blocks.LIGHTNING_ROD);
		d.box(3, CAB + 6, 1, 3, CAB + 7, 1, Blocks.LIGHTNING_ROD);
		d.ball(2, CAB + 7, -2, 1.6, CAB + 6, WHITE);
		console(d);
	}

	/** An area with eight corners. */
	private static void eight(Draft d, int y, int r, BlockState state, boolean full) {
		for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
			int m = Math.max(Math.abs(a), Math.abs(b)), c = Math.abs(a) + Math.abs(b);
			if (c > r * 1.42 + 0.5) continue;
			if (full || m == r || c > r * 1.42 - 1) d.put(a, y, b, state);
		}
	}

	private static void ring(Draft d, int y, int r, BlockState state) {
		for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
			int m = Math.max(Math.abs(a), Math.abs(b)), c = Math.abs(a) + Math.abs(b);
			boolean in = c <= r * 1.42 + 0.5 && m <= r, inner = Math.abs(a) + Math.abs(b) + 1 <= r * 1.42 + 0.5 && m < r;
			if (in && !inner) d.put(a, y, b, state);
		}
	}

	/** The desk of the controller: she looks west, over the runway. */
	private static void console(Draft d) {
		int y = CAB;
		for (int z = -2; z <= 2; z++) {
			d.put(-4, y, z, stairsUp(Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.WEST));
			d.put(-4, y + 1, z, z % 2 == 0 ? flap(Blocks.IRON_TRAPDOOR, Direction.EAST, false, true) : Ground.AIR);
		}
		for (int z = -1; z <= 1; z += 2) d.put(-4, y + 1, z, slab(Blocks.POLISHED_BLACKSTONE_SLAB, false));
		d.put(-3, y, 3, Blocks.POLISHED_DEEPSLATE);
		d.put(-3, y + 1, 3, GREEN);
		d.put(-3, y, -3, Blocks.POLISHED_DEEPSLATE);
		d.put(-3, y + 1, -3, GREEN);
		d.put(-2, y, 0, stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
		d.put(1, y, 3, Blocks.SPRUCE_PLANKS);
		d.put(1, y + 1, 3, Blocks.FLOWER_POT);
		d.put(0, y, 3, stairsUp(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
		d.put(0, y + 1, 3, Blocks.LANTERN);
	}

	// ---- the staff ------------------------------------------------------------------------------------------------------------

	/** Two floors, 36 deep and 24 wide; 0, 0 is the south-western corner, x goes east and z south. */
	private static void staff(Draft d) {
		int w = 34, h = 22;
		house(d, w, h, 2, WHITE, GRAY, TILES);
		// the way in, under a roof on two pillars
		d.clear(0, 0, 10, 0, 2, 12);
		d.box(-3, 3, 8, -1, 3, 14, slab(Blocks.SMOOTH_STONE_SLAB, false));
		d.box(-3, 0, 8, -3, 2, 8, Blocks.POLISHED_ANDESITE);
		d.box(-3, 0, 14, -3, 2, 14, Blocks.POLISHED_ANDESITE);
		for (int x = 1; x < w; x++) for (int z = 1; z < h; z++) d.put(x, -1, z, (x + z) % 2 == 0 ? Blocks.POLISHED_DIORITE : Blocks.POLISHED_ANDESITE);
		// a corridor, the room with the map on the right, offices on the left
		d.walls(6, 0, 1, 24, 2, 14, Blocks.LIGHT_GRAY_TERRACOTTA);
		d.clear(6, 0, 10, 6, 1, 11);
		map(d.at(17, 0, 4));
		for (int z = 4; z <= 11; z += 1) if (z != 7) d.put(22, 0, z, stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
		d.box(24, 1, 5, 24, 2, 11, Blocks.GREEN_TERRACOTTA);
		for (int z = 5; z <= 11; z += 3) d.put(23, 2, z, WARM);
		d.box(10, 3, 5, 20, 3, 5, COLD);
		d.box(10, 3, 11, 20, 3, 11, COLD);
		// the office of the colonel
		d.walls(26, 0, 1, 33, 2, 10, Blocks.STRIPPED_DARK_OAK_WOOD);
		d.clear(26, 0, 8, 26, 1, 8);
		d.box(30, 0, 3, 30, 0, 7, stairsUp(Blocks.DARK_OAK_STAIRS, Direction.WEST));
		d.put(30, 1, 3, Blocks.LANTERN);
		d.put(31, 0, 5, stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
		d.box(33, 0, 2, 33, 2, 3, Blocks.BOOKSHELF);
		d.box(33, 0, 7, 33, 2, 8, Blocks.BOOKSHELF);
		d.put(29, 3, 5, WARM);
		flag(d.at(24, 1, 4, CLOCKWISE_90), -7, 20);
	}

	/** The map on the table: the two shores, and the strait with its islands between them. */
	private static void map(Draft d) {
		String[] rows = {"nnn", "nsn", "wnw", "wiw", "wwi", "dwd", "ddd"};
		for (int z = 0; z < rows.length; z++) {
			for (int x = 0; x < 3; x++) {
				char c = rows[z].charAt(x);
				d.put(x, 0, z, x != 1 && (z == 0 || z == rows.length - 1) ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : slab(Blocks.DARK_OAK_SLAB, true));
				d.put(x, 1, z, c == 's' ? Blocks.WHITE_CARPET : c == 'w' ? Blocks.BLUE_CARPET : c == 'd' ? Blocks.BROWN_CARPET : Blocks.GREEN_CARPET);
			}
		}
		d.put(2, 1, 0, Blocks.WHITE_CANDLE);
	}

	/** Walls, floors, windows and a flat roof. @param floors each of them is four blocks high */
	private static void house(Draft d, int w, int h, int floors, BlockState wall, BlockState frame, BlockState roof) {
		d.box(0, -1, 0, w, -1, h, SMOOTH);
		for (int f = 0; f < floors; f++) {
			int y = f * 4;
			d.walls(0, y, 0, w, y + 3, h, wall);
			d.clear(1, y, 1, w - 1, y + 2, h - 1);
			d.box(1, y + 3, 1, w - 1, y + 3, h - 1, f == floors - 1 ? PALE : Blocks.SPRUCE_PLANKS.defaultBlockState());
			d.walls(0, y + 3, 0, w, y + 3, h, frame);
			for (int x = 2; x < w - 1; x++) {
				if (x % 4 == 0) continue;
				for (int k = 0; k < 2; k++) {
					d.put(x, y + 1 + k, 0, GLASS);
					d.put(x, y + 1 + k, h, GLASS);
				}
			}
			for (int z = 2; z < h - 1; z++) {
				if (z % 4 == 0) continue;
				for (int k = 0; k < 2; k++) {
					d.put(0, y + 1 + k, z, GLASS);
					d.put(w, y + 1 + k, z, GLASS);
				}
			}
			for (int x = 5; x < w - 2; x += 7) for (int z = 5; z < h - 2; z += 6) d.put(x, y + 3, z, f == floors - 1 ? LAMP : WARM);
		}
		int top = floors * 4;
		d.box(-1, top, -1, w + 1, top, h + 1, roof);
		d.walls(-1, top + 1, -1, w + 1, top + 1, h + 1, slab(Blocks.SMOOTH_STONE_SLAB, false));
		// what stands on roofs: boxes for the air, a mast
		d.box(4, top + 1, 4, 7, top + 2, 6, PALE);
		d.box(4, top + 2, 4, 7, top + 2, 4, Blocks.IRON_TRAPDOOR);
		d.box(w - 6, top + 1, h - 6, w - 4, top + 1, h - 4, PALE);
		d.box(w - 5, top + 2, h - 5, w - 5, top + 5, h - 5, Blocks.IRON_BARS);
	}

	// ---- the canteen ------------------------------------------------------------------------------------------------------------

	/** Where the television hangs in the canteen: middle of the screen, looking south. */
	public static final double TV_X = -4440.5, TV_Y = F + 2.5, TV_Z = -2066.94;

	/** 32 wide and 24 deep, with large windows to the runway in the west and to the sea in the south; 0, 0 is the north-western corner. */
	private static void canteen(Draft d) {
		int w = 32, h = 24;
		BlockState wood = Blocks.SPRUCE_PLANKS.defaultBlockState(), steel = Blocks.POLISHED_DEEPSLATE.defaultBlockState(), light = Blocks.BIRCH_PLANKS.defaultBlockState(), plaster = Blocks.WHITE_TERRACOTTA.defaultBlockState();
		for (int x = 0; x <= w; x++) for (int z = 0; z <= h; z++) d.put(x, -1, z, x > 21 && z < 10 ? (x + z) % 2 == 0 ? WHITE : PALE : (x + z * 3) % 7 == 0 ? Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState() : wood);
		d.walls(0, 0, 0, w, 4, h, WHITE);
		d.walls(0, 0, 0, w, 0, h, GRAY);
		d.clear(1, 0, 1, w - 1, 4, h - 1);
		// glass between steel posts
		for (int z = 2; z <= h - 2; z++) for (int y = 0; y <= 3; y++) d.put(0, y, z, z % 5 == 2 ? steel : y == 0 ? GRAY : CLEAR);
		for (int x = 2; x <= w - 2; x++) for (int y = 0; y <= 3; y++) d.put(x, y, h, x % 5 == 2 ? steel : y == 0 ? GRAY : CLEAR);
		// the roof hangs over the terrace
		d.box(-6, 5, -1, w + 1, 5, h + 5, light);
		d.box(-7, 6, -2, w + 2, 6, h + 6, slab(Blocks.DEEPSLATE_TILE_SLAB, false));
		d.box(-7, 5, -2, w + 2, 5, -2, slab(Blocks.DEEPSLATE_TILE_SLAB, true));
		for (int x = 4; x < w; x += 6) d.box(x, 4, 1, x, 4, h - 1, slab(Blocks.POLISHED_DEEPSLATE_SLAB, true));
		// lamps hang over the tables, two bright rows over the counter
		for (int[] l : new int[][] {{6, 5}, {6, 11}, {6, 18}, {14, 11}, {14, 18}, {22, 14}, {22, 20}, {15, 4}}) d.put(l[0], 4, l[1], Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
		for (int x = 24; x <= 30; x += 3) d.put(x, 5, 5, LAMP);
		// and a little light for the faces between them
		for (int x = 3; x < w; x += 7) for (int z = 4; z < h; z += 5) if (d.get(x, 2, z) == null || d.get(x, 2, z).isAir()) d.put(x, 2, z, Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, 11));
		// doors: to the street in the north, to the terrace in the west
		d.clear(9, 0, 0, 10, 2, 0);
		d.clear(0, 0, 13, 0, 2, 14);
		// the terrace
		d.box(-6, -1, -1, -1, -1, h + 5, Blocks.SPRUCE_PLANKS);
		d.box(-1, -1, h + 1, w, -1, h + 5, Blocks.SPRUCE_PLANKS);
		for (int z = 0; z <= h + 4; z++) if (z != 13 && z != 14) d.put(-6, 0, z, pane(Blocks.SPRUCE_FENCE, false));
		for (int x = -5; x <= w; x++) d.put(x, 0, h + 5, pane(Blocks.SPRUCE_FENCE, true));
		for (int z = 0; z <= h + 5; z += 7) d.box(-6, 0, z, -6, 4, z, steel);
		for (int x = 1; x <= w; x += 10) d.box(x, 0, h + 5, x, 4, h + 5, steel);
		for (int z = 4; z <= h; z += 8) d.put(-3, 4, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
		table(d.at(-4, 0, 6), false);
		table(d.at(-4, 0, 20), false);
		// the counter and the kitchen behind it
		d.box(22, 0, 1, 22, 0, 9, Blocks.STRIPPED_SPRUCE_WOOD);
		d.box(22, 0, 9, 28, 0, 9, Blocks.STRIPPED_SPRUCE_WOOD);
		d.box(23, 1, 9, 28, 1, 9, slab(Blocks.SPRUCE_SLAB, false));
		d.box(23, 0, 0, 31, 4, 0, plaster);
		for (int x = 24; x <= 30; x++) d.put(x, 0, 1, x % 2 == 0 ? Blocks.SMOKER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.LIT, x == 26) : Blocks.SMOOTH_QUARTZ.defaultBlockState());
		d.box(24, 3, 1, 30, 3, 1, slab(Blocks.SMOOTH_STONE_SLAB, true));
		d.box(w - 1, 0, 3, w - 1, 1, 4, Blocks.IRON_BLOCK);
		d.put(w - 1, 0, 6, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
		d.put(22, 1, 2, Blocks.CAKE);
		d.put(22, 1, 8, Blocks.LANTERN);
		d.put(22, 1, 9, Blocks.POTTED_FERN);
		// tables
		table(d.at(5, 0, 5), true);
		table(d.at(5, 0, 11), true);
		d.put(6, 1, 11, Blocks.AIR);
		table(d.at(5, 0, 18), true);
		table(d.at(13, 0, 11), true);
		table(d.at(13, 0, 18), true);
		table(d.at(21, 0, 14), true);
		table(d.at(21, 0, 20), true);
		// a bench along the windows to the runway, next to the door to the terrace
		d.box(1, 0, 9, 1, 0, 12, slab(Blocks.SPRUCE_SLAB, false));
		// a sofa in front of the television
		for (int x = 13; x <= 18; x++) d.put(x, 0, 6, stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
		d.put(12, 0, 6, Blocks.DARK_OAK_PLANKS);
		d.put(19, 0, 6, Blocks.DARK_OAK_PLANKS);
		d.box(13, 0, 1, 18, 0, 1, stairsUp(Blocks.DARK_OAK_STAIRS, Direction.NORTH));
		d.put(12, 0, 1, Blocks.POTTED_FERN);
		d.put(19, 0, 1, Blocks.POTTED_SPRUCE_SAPLING);
		d.box(13, 1, 0, 18, 3, 0, BLACK);
		// a board with papers, a stand for coats, plants
		d.box(w, 1, 12, w, 2, 17, Blocks.SPRUCE_PLANKS);
		d.box(w - 1, 0, 20, w - 1, 1, 21, Blocks.IRON_BLOCK);
		d.put(2, 0, 1, Blocks.SPRUCE_FENCE);
		d.put(2, 1, 1, Blocks.SPRUCE_FENCE);
		for (int z = 11; z <= 19; z += 8) d.put(w - 1, 0, z, Blocks.POTTED_FERN);
		// a carpet in the colours of the squadron
		d.box(13, 0, 3, 18, 0, 4, Blocks.BLUE_CARPET);
		d.box(13, 0, 5, 18, 0, 5, Blocks.WHITE_CARPET);
	}

	/** A table for four. @param inside with chairs along x */
	private static void table(Draft d, boolean inside) {
		for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) d.put(x, 0, z, slab(Blocks.SPRUCE_SLAB, true));
		for (int x = 0; x < 3; x += 2) {
			d.put(x, 0, -1, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
			d.put(x, 0, 2, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
		}
		d.put(1, 1, inside ? 0 : 1, Noise.chance(d.hashCode(), 1, 9) < 0.5 ? Blocks.WHITE_CANDLE : Blocks.FLOWER_POT);
	}

	// ---- the quarters ----------------------------------------------------------------------------------------------------------

	/** Two floors with small rooms; the one of the player is the north-western one upstairs. 0, 0 is the north-western corner. */
	private static void quarters(Draft d) {
		int w = 44, h = 14;
		house(d, w, h, 2, Blocks.WHITE_TERRACOTTA.defaultBlockState(), Blocks.DARK_OAK_PLANKS.defaultBlockState(), TILES);
		for (int f = 0; f < 2; f++) {
			int y = f * 4;
			// a corridor in the middle, rooms on both sides
			d.box(1, y, 6, w - 1, y + 2, 6, WHITE);
			d.box(1, y, 8, w - 1, y + 2, 8, WHITE);
			for (int x = 9; x < w; x += 9) {
				d.box(x, y, 1, x, y + 2, 5, WHITE);
				d.box(x, y, 9, x, y + 2, h - 1, WHITE);
			}
			for (int x = 4; x < w; x += 9) {
				d.clear(x, y, 6, x, y + 1, 6);
				d.clear(x, y, 8, x, y + 1, 8);
				room(d.at(x - 3, y, 1), x == 4 && f == 1);
				room(d.at(x + 4, y, h - 1, CLOCKWISE_180), false);
			}
			for (int x = 6; x < w; x += 9) d.put(x, y + 3, 7, WARM);
		}
		// the way in from the west, and the stairs at the eastern end of the corridor
		d.clear(0, 0, 7, 0, 1, 7);
		d.clear(w, 0, 7, w, 1, 7);
		for (int i = 0; i < 4; i++) {
			d.put(36 + i, i, 7, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
			if (i > 0) d.box(36 + i, 0, 7, 36 + i, i - 1, 7, Blocks.SPRUCE_PLANKS);
		}
		d.clear(36, 3, 7, 39, 3, 7);
		d.put(39, 3, 7, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
	}

	/** Bed, desk, wardrobe. @param own that of the player, with a few things of his */
	private static void room(Draft d, boolean own) {
		// no real bed: this one never asks whether it is night
		for (int x = 0; x < 3; x++) {
			d.put(x, 0, 0, slab(Blocks.SPRUCE_SLAB, false));
			d.put(x, 0, 0, x == 0 ? Blocks.WHITE_WOOL.defaultBlockState() : slab(Blocks.SPRUCE_SLAB, true));
			if (x > 0) d.put(x, 1, 0, own ? Blocks.BLUE_CARPET : Blocks.GRAY_CARPET);
		}
		d.put(0, 1, 0, Blocks.WHITE_CARPET);
		d.put(5, 0, 0, stairsUp(Blocks.SPRUCE_STAIRS, Direction.NORTH));
		d.put(6, 0, 0, stairsUp(Blocks.SPRUCE_STAIRS, Direction.NORTH));
		d.put(6, 1, 0, Blocks.LANTERN);
		d.put(5, 0, 1, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
		d.box(7, 0, 3, 7, 1, 4, Blocks.STRIPPED_SPRUCE_WOOD);
		if (!own) return;
		d.put(5, 1, 0, Blocks.POTTED_FERN);
		d.put(0, 0, 4, Blocks.BARREL);
		d.put(0, 1, 4, Blocks.LIGHTNING_ROD);
		d.box(2, -1, 2, 5, -1, 3, Blocks.BLUE_WOOL);
	}

	// ---- stores ------------------------------------------------------------------------------------------------------------------

	private static void depot(Draft d) {
		d.box(-4384, G, -2474, -4326, G, -2414, SMOOTH);
		int[][] tanks = {{-4370, -2458}, {-4345, -2458}, {-4370, -2432}, {-4345, -2432}};
		for (int[] t : tanks) {
			d.pipe(t[0], t[1], 11, F, F, Blocks.POLISHED_ANDESITE.defaultBlockState());
			d.round(t[0], t[1], 8.3, F, F + 8, Ground.AIR);
			d.pipe(t[0], t[1], 8.3, F, F + 8, WHITE);
			d.pipe(t[0], t[1], 8.3, F + 6, F + 6, Blocks.BLUE_CONCRETE.defaultBlockState());
			d.round(t[0], t[1], 8.3, F + 9, F + 9, PALE);
			d.pipe(t[0], t[1], 8.3, F + 10, F + 10, pane(Blocks.IRON_BARS, true));
			d.round(t[0], t[1], 2.2, F + 10, F + 10, SMOOTH);
			for (int y = F; y <= F + 9; y++) d.put(t[0], y, t[1] + 9, facing(Blocks.LADDER, Direction.SOUTH));
		}
		// pipes between them and the pump house
		for (int z = -2458; z <= -2432; z++) d.put(-4357, F, z, Blocks.WAXED_CUT_COPPER);
		for (int x = -4362; x <= -4352; x++) for (int z : new int[] {-2458, -2432}) d.put(x, F, z, Blocks.WAXED_CUT_COPPER);
		d.box(-4362, F, -2422, -4352, F + 3, -2416, Blocks.BRICKS);
		d.clear(-4361, F, -2421, -4353, F + 2, -2417);
		d.box(-4363, F + 4, -2423, -4351, F + 4, -2415, slab(Blocks.DEEPSLATE_TILE_SLAB, false));
		d.clear(-4357, F, -2416, -4356, F + 1, -2416);
	}

	private static void bunkers(Draft d) {
		for (int i = 0; i < 3; i++) {
			int cx = -4486 + i * 32, cz = -2468;
			for (int x = -12; x <= 12; x++) {
				for (int z = -13; z <= 10; z++) {
					double r = Math.hypot(x, Math.max(0, -z - 4) * 1.4) / 12;
					int high = (int) Math.round(6.5 * Math.sqrt(Math.max(0, 1 - r * r)));
					for (int y = 0; y < high; y++) d.put(cx + x, F + y, cz + z, y == high - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT);
				}
			}
			d.box(cx - 6, F, cz - 4, cx + 6, F + 4, cz + 11, PALE);
			d.box(cx - 8, F, cz + 10, cx + 8, F + 6, cz + 11, GRAY);
			d.clear(cx - 5, F, cz - 3, cx + 5, F + 3, cz + 9);
			d.box(cx - 3, F, cz + 10, cx + 3, F + 3, cz + 10, Blocks.IRON_BLOCK);
			d.clear(cx - 3, F, cz + 11, cx + 3, F + 3, cz + 11);
			d.box(cx - 4, F + 4, cz + 12, cx + 4, F + 4, cz + 12, slab(Blocks.SMOOTH_STONE_SLAB, false));
			d.put(cx, F + 5, cz + 12, WARM);
			d.box(cx - 5, G, cz + 12, cx + 5, G, cz + 32, GRAY);
		}
		street(d, -4486, -2432, -4402, -2432);
	}

	/** Wire between posts, open where aircraft and cars go through. */
	private static void fence(Draft d) {
		int x0 = -4680, x1 = -4320, z0 = -2520, z1 = -1940;
		for (int x = x0; x <= x1; x++) for (int z : new int[] {z0, z1}) {
			// nothing stands in the way of what takes off and lands
			if ((Math.abs(x - RUNWAY_X) < 22 || Math.abs(x - TAXI_X) < 20) && z == z1) continue;
			post(d, x, z, x % 6 == 0, true);
		}
		for (int z = z0 + 1; z < z1; z++) for (int x : new int[] {x0, x1}) {
			if (x == x1 && Math.abs(z + 2240) < 5) continue;
			post(d, x, z, z % 6 == 0, false);
		}
		// the gate
		for (int s = -1; s <= 1; s += 2) d.box(x1 - 1, F, -2240 + s * 6, x1 + 1, F + 4, -2240 + s * 6 + s, WHITE);
		d.box(x1 - 1, F + 5, -2248, x1 + 1, F + 5, -2232, GRAY);
		for (int z = -2243; z <= -2236; z++) d.put(x1, F + 1, z, (z & 1) == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
		d.box(x1 - 9, F, -2234, x1 - 5, F + 3, -2230, WHITE);
		d.clear(x1 - 8, F, -2233, x1 - 6, F + 2, -2231);
		d.box(x1 - 9, F + 1, -2233, x1 - 9, F + 2, -2231, GLASS);
		d.box(x1 - 8, F + 1, -2234, x1 - 6, F + 2, -2234, GLASS);
	}

	private static void post(Draft d, int x, int z, boolean pole, boolean alongX) {
		if (pole) {
			d.box(x, F, z, x, F + 3, z, Blocks.POLISHED_ANDESITE);
			return;
		}
		for (int y = F; y < F + 3; y++) d.put(x, y, z, pane(Blocks.IRON_BARS, alongX));
	}

	// ---- green and light ----------------------------------------------------------------------------------------------------------

	private static void greens(Draft d) {
		int[][] trees = {{-4415, -2082, 1}, {-4412, -2060, 0}, {-4417, -2038, 1}, {-4462, -2030, 0}, {-4446, -2028, 1}, {-4350, -2170, 0}, {-4346, -2150, 1}, {-4352, -2128, 0}, {-4344, -2098, 1}, {-4338, -2060, 0}, {-4360, -2040, 1}, {-4380, -2036, 0}, {-4340, -2280, 0}, {-4350, -2300, 1}, {-4362, -2330, 0}, {-4340, -2360, 1}, {-4380, -2384, 0},
				{-4660, -2300, 0}, {-4655, -2260, 1}, {-4664, -2120, 0}, {-4650, -2040, 0}, {-4640, -2500, 0}, {-4560, -2505, 1}, {-4420, -2400, 0}};
		for (int[] t : trees) Flora.spruce(d, t[0], F, t[1], Math.floorMod(t[0] * 31 + t[1] * 7, 997), t[2] == 0 ? 8 : 6);
		for (int i = 0; i < 260; i++) {
			int x = -4676 + (int) (Noise.chance(i, 1, 211) * 352), z = -2516 + (int) (Noise.chance(i, 2, 212) * 572);
			if (d.get(x, G, z) != null || d.get(x, F, z) != null) continue;
			double c = Noise.chance(i, 3, 213);
			d.put(x, F, z, c < 0.5 ? Blocks.SHORT_GRASS : c < 0.62 ? Blocks.FIREFLY_BUSH : c < 0.75 ? Blocks.OXEYE_DAISY : c < 0.88 ? Blocks.CORNFLOWER : Blocks.BUSH);
		}
		// the flag in front of the staff, in a bed of flowers
		for (int x = -4401; x <= -4397; x++) for (int z = -2162; z <= -2158; z++) d.put(x, G, z, Blocks.GRASS_BLOCK);
		d.box(-4412, F, -2160, -4412, F + 13, -2160, Blocks.POLISHED_DEEPSLATE_WALL);
		flag(d.at(-4412, F + 9, -2160, NONE), 1, 0);
	}

	private static void lamps(Draft d) {
		for (int z = -2460; z <= -1990; z += 34) lamp(d, -4396, z, Direction.WEST);
		for (int x = -4470; x <= -4410; x += 30) lamp(d, x, -2104, Direction.SOUTH);
		for (int x = -4384; x <= -4324; x += 30) lamp(d, x, -2234, Direction.NORTH);
		// floodlights over the apron
		for (int z = -2327; z <= -2110; z += 42) {
			int x = HANGAR_X + 3;
			d.box(x, F, z, x, F + 15, z, Blocks.POLISHED_DEEPSLATE_WALL);
			d.box(x - 1, F + 16, z - 2, x - 1, F + 17, z + 2, LAMP);
			d.box(x, F + 16, z - 2, x, F + 17, z + 2, GRAY);
		}
	}

	private static void lamp(Draft d, int x, int z, Direction to) {
		d.box(x, F, z, x, F + 5, z, Blocks.POLISHED_DEEPSLATE_WALL);
		d.put(x, F + 6, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
		d.put(x + to.getStepX(), F + 6, z + to.getStepZ(), slab(Blocks.SMOOTH_STONE_SLAB, false));
		d.put(x + to.getStepX(), F + 5, z + to.getStepZ(), WARM);
	}

	private static void vehicles(Draft d) {
		truck(d.at(-4452, F, -2116, COUNTERCLOCKWISE_90), Blocks.GREEN_TERRACOTTA, true);
		truck(d.at(-4408, F, -2290, NONE), Blocks.YELLOW_TERRACOTTA, false);
		truck(d.at(-4396, F, -2206, CLOCKWISE_180), Blocks.GREEN_TERRACOTTA, false);
	}

	/** A lorry of eight blocks. @param tank with a tank instead of a cargo bed */
	private static void truck(Draft d, Block colour, boolean tank) {
		BlockState wheel = Blocks.COAL_BLOCK.defaultBlockState();
		for (int z : new int[] {0, 4, 6}) {
			d.put(-1, 0, z, wheel);
			d.put(1, 0, z, wheel);
		}
		for (int z = 0; z <= 7; z++) d.put(0, 0, z, slab(Blocks.POLISHED_BLACKSTONE_SLAB, true));
		d.box(-1, 1, 0, 1, 1, 1, colour);
		d.box(-1, 2, 1, 1, 2, 1, colour);
		d.box(-1, 2, 0, 1, 2, 0, pane(Blocks.BLACK_STAINED_GLASS_PANE, true));
		d.box(-1, 3, 0, 1, 3, 1, slab(Blocks.SMOOTH_STONE_SLAB, false));
		if (tank) d.box(-1, 1, 3, 1, 2, 7, Blocks.WHITE_CONCRETE);
		else {
			d.box(-1, 1, 3, 1, 1, 7, Blocks.SPRUCE_PLANKS);
			d.box(-1, 2, 4, 0, 2, 5, Blocks.BARREL);
		}
		d.put(-1, 0, -1, slab(Blocks.POLISHED_BLACKSTONE_SLAB, true));
		d.put(1, 0, -1, slab(Blocks.POLISHED_BLACKSTONE_SLAB, true));
	}

	/** Rows of lamps on poles that lead to the runway from the sea. */
	private static void lights(Draft d) {
		for (int i = 0; i < 6; i++) {
			int z = -1932 + i * 27;
			for (int x = -4; x <= 4; x++) {
				if (Math.abs(x) == 4) for (int y = Math.min(F - 1, (int) Strait.height(RUNWAY_X + x, z) - 3); y < F; y++) d.put(RUNWAY_X + x, y, z, Blocks.POLISHED_DEEPSLATE_WALL);
				d.put(RUNWAY_X + x, F, z, x % 2 == 0 ? LAMP : slab(Blocks.SMOOTH_STONE_SLAB, false));
			}
		}
	}

	/** The radar on the rock: a white ball on a house. */
	private static void station(Draft d) {
		int x = -4840, z = -2560, y = (int) Strait.height(x, z) - 1;
		d.box(x - 9, y - 6, z - 8, x + 9, y, z + 8, SMOOTH);
		d.box(x - 6, y + 1, z - 5, x + 6, y + 4, z + 5, WHITE);
		d.box(x - 5, y + 2, z + 5, x + 5, y + 3, z + 5, GLASS);
		d.box(x - 7, y + 5, z - 6, x + 7, y + 5, z + 6, GRAY);
		d.ball(x, y + 11, z, 6.4, y + 6, WHITE);
		d.box(x + 8, y + 1, z + 7, x + 8, y + 14, z + 7, Blocks.IRON_BARS);
		d.put(x + 8, y + 15, z + 7, Blocks.REDSTONE_BLOCK);
		d.box(x - 8, y + 1, z + 7, x - 8, y + 6, z + 7, Blocks.IRON_BARS);
	}
}
