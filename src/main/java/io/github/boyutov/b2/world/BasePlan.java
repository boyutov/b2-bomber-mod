package io.github.boyutov.b2.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The drawing of the enemy base: where every block goes, which of them belong to a target, where fighters and guns stand.
 * Everything is measured from the middle of the runway: {@code a} along it, {@code b} across it to the right, {@code y} above the surface.
 */
public final class BasePlan {
	/** Half length of the levelled ground, and its two sides. */
	public static final int HALF = 83, FRONT = -17, BACK = 67;
	/** Middle of the base, across the runway. */
	public static final int MIDDLE = 26;

	public enum Kind {
		TANK(1, 14), RADAR(1, 14), DEPOT(1, 28), HANGAR(2, 45), STAFF(2, 45), GUN(1, 10);

		/** Bombs it takes, or rounds of a cannon. */
		final int tough, thick;

		Kind(int tough, int thick) {
			this.tough = tough;
			this.thick = thick;
		}
	}

	/** One building of the base. */
	static final class Part {
		final Kind kind;
		final List<BlockPos> cells = new ArrayList<>();
		int a0 = 999, b0 = 999, a1 = -999, b1 = -999, top;

		Part(Kind kind) {
			this.kind = kind;
		}
	}

	record Piece(int a, int b, int y, BlockState state) {
	}

	/** One block of the outline that is drawn from far away. @param part number of the building it belongs to, or -1 */
	public record Cell(int a, int b, int y, BlockState state, int part) {
	}

	private final Map<BlockPos, BlockState> blocks = new HashMap<>();
	final List<Part> parts = new ArrayList<>();
	private final Random random;
	/** Without the blocks of another kind that are strewn in between. */
	private final boolean plain;
	private Part current;

	BasePlan(long seed) {
		this(seed, false);
	}

	private BasePlan(long seed, boolean plain) {
		random = new Random(seed);
		this.plain = plain;
		runway();
		roads();
		hangar(-55, 21, 22);
		tank(-23, 33);
		tank(-5, 33);
		radar(21, 34);
		depot(45, 27);
		staff(5, 49);
		hut(-37, 50);
		hut(-19, 50);
		gun(-73, 26);
		gun(77, 23);
		gun(-50, 60);
		gun(48, 60);
		tower(-79, 45);
		tower(79, 45);
		yard();
		fence();
	}

	/** What can be made out of the base from far away. Every base has the same drawing, only the strewn blocks differ. */
	public static List<Cell> outline() {
		BasePlan plan = new BasePlan(0, true);
		Map<BlockPos, Integer> owners = new HashMap<>();
		for (int i = 0; i < plan.parts.size(); i++) for (BlockPos p : plan.parts.get(i).cells) owners.put(p, i);
		List<Cell> list = new ArrayList<>();
		plan.blocks.forEach((p, state) -> list.add(new Cell(p.getX(), p.getZ(), p.getY(), state, owners.getOrDefault(p, -1))));
		return list;
	}

	/** Whether nothing is built on a place of the levelled ground. */
	boolean free(int a, int b) {
		return !blocks.containsKey(new BlockPos(a, 0, b));
	}

	/** Bottom up, so that nothing hangs in the air while it is built. */
	List<Piece> pieces() {
		List<Piece> list = new ArrayList<>();
		blocks.forEach((p, state) -> list.add(new Piece(p.getX(), p.getZ(), p.getY(), state)));
		list.sort(Comparator.comparingInt((Piece p) -> p.y).thenComparingInt(p -> p.a >> 4).thenComparingInt(p -> p.b));
		return list;
	}

	// ---- from the drawing to the world ------------------------------------------------------------------------------------

	/** @param origin the surface in the middle of the runway */
	public static BlockPos place(BlockPos origin, Direction along, int a, int b, int y) {
		Direction right = along.getClockWise();
		return origin.offset(along.getStepX() * a + right.getStepX() * b, y, along.getStepZ() * a + right.getStepZ() * b);
	}

	static Vec3 place(BlockPos origin, Direction along, double a, double b, double y) {
		Direction right = along.getClockWise();
		return new Vec3(origin.getX() + 0.5 + along.getStepX() * a + right.getStepX() * b, origin.getY() + y, origin.getZ() + 0.5 + along.getStepZ() * a + right.getStepZ() * b);
	}

	/** The drawing has the runway pointing east. */
	static Rotation turn(Direction along) {
		return switch (along) {
			case SOUTH -> Rotation.CLOCKWISE_90;
			case WEST -> Rotation.CLOCKWISE_180;
			case NORTH -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	// ---- pencil ---------------------------------------------------------------------------------------------------------------

	private void put(int a, int b, int y, Block block) {
		put(a, b, y, block.defaultBlockState());
	}

	private void put(int a, int b, int y, BlockState state) {
		BlockPos p = new BlockPos(a, y, b);
		if (blocks.put(p, state) == null && current != null && y > 0) {
			current.cells.add(p);
			current.a0 = Math.min(current.a0, a);
			current.a1 = Math.max(current.a1, a);
			current.b0 = Math.min(current.b0, b);
			current.b1 = Math.max(current.b1, b);
			current.top = Math.max(current.top, y);
		}
	}

	private void fill(int a0, int b0, int y0, int a1, int b1, int y1, Block block) {
		for (int y = y0; y <= y1; y++) for (int a = a0; a <= a1; a++) for (int b = b0; b <= b1; b++) put(a, b, y, block);
	}

	/** Four walls without floor and roof. */
	private void walls(int a0, int b0, int y0, int a1, int b1, int y1, Block block) {
		for (int y = y0; y <= y1; y++) {
			for (int a = a0; a <= a1; a++) {
				put(a, b0, y, block);
				put(a, b1, y, block);
			}
			for (int b = b0; b <= b1; b++) {
				put(a0, b, y, block);
				put(a1, b, y, block);
			}
		}
	}

	private Block mixed(Block often, Block sometimes, int percent) {
		return random.nextInt(100) < percent && !plain ? sometimes : often;
	}

	private void begin(Kind kind) {
		current = new Part(kind);
		parts.add(current);
	}

	private void end() {
		current = null;
	}

	// ---- buildings ---------------------------------------------------------------------------------------------------------------

	private void runway() {
		for (int a = -80; a <= 80; a++) {
			for (int b = -8; b <= 8; b++) {
				int end = 80 - Math.abs(a), side = Math.abs(b);
				boolean white = side == 8 || end >= 3 && end < 13 && side >= 1 && side <= 6 && side % 3 != 0 || side == 0 && end > 18 && Math.floorMod(a, 11) < 6;
				put(a, b, 0, white ? mixed(Blocks.WHITE_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE, 12) : mixed(Blocks.GRAY_CONCRETE, random.nextBoolean() ? Blocks.CYAN_TERRACOTTA : Blocks.BLACK_CONCRETE, 10));
			}
			if (Math.floorMod(a, 10) == 0) for (int s = -1; s <= 1; s += 2) put(a, 9 * s, 0, Blocks.OCHRE_FROGLIGHT);
		}
	}

	private void road(int a0, int b0, int a1, int b1) {
		for (int a = a0; a <= a1; a++) for (int b = b0; b <= b1; b++) put(a, b, 0, mixed(Blocks.CYAN_TERRACOTTA, Blocks.GRAY_CONCRETE, 22));
	}

	private void roads() {
		// apron in front of the hangar, with the joints of its slabs
		for (int a = -68; a <= -42; a++) for (int b = 9; b <= 20; b++) if (b > 9 || Math.floorMod(a, 10) != 0) put(a, b, 0, Math.floorMod(a, 6) == 0 || b % 6 == 0 ? Blocks.POLISHED_ANDESITE : mixed(Blocks.SMOOTH_STONE, Blocks.ANDESITE, 9));
		road(-41, 15, 74, 18);
		road(7, 19, 10, 48);
		road(-41, 45, 44, 47);
		road(33, 19, 36, 44);
		for (int a = -38; a <= 72; a += 7) for (int i = 0; i < 3; i++) put(a + i, 16, 0, Blocks.YELLOW_TERRACOTTA);
		for (int a = -34; a <= 70; a += 17) lamp(a, 20);
		for (int a = -36; a <= 40; a += 19) lamp(a, 44);
	}

	private void lamp(int a, int b) {
		if (blocks.containsKey(new BlockPos(a, 0, b))) return;
		for (int y = 1; y <= 4; y++) put(a, b, y, Blocks.POLISHED_BLACKSTONE_WALL);
		put(a, b, 5, Blocks.SEA_LANTERN);
	}

	/** A round roof over half a cylinder, open to the runway. */
	private void hangar(int middle, int b0, int length) {
		begin(Kind.HANGAR);
		int b1 = b0 + length - 1;
		for (int b = b0; b <= b1; b++) {
			for (int d = -13; d <= 13; d++) {
				put(middle + d, b, 0, Math.abs(d) == 9 ? Blocks.YELLOW_TERRACOTTA : Blocks.SMOOTH_STONE);
				for (int y = 1; y <= 12; y++) {
					double out = d * d / (13.5 * 13.5) + (y - 0.5) * (y - 0.5) / (11.8 * 11.8), in = d * d / (12.4 * 12.4) + (y - 0.5) * (y - 0.5) / (10.7 * 10.7);
					if (out > 1) continue;
					boolean shell = in > 1, front = b == b0 && (Math.abs(d) > 9 || y > 8), back = b == b1;
					if (shell) put(middle + d, b, y, (b - b0) % 5 == 0 || back ? Blocks.GRAY_CONCRETE : camouflage(middle + d, b, y));
					else if (back) put(middle + d, b, y, badge(d, y - 6) == null ? Blocks.LIGHT_GRAY_CONCRETE : badge(d, y - 6));
					else if (front) put(middle + d, b, y, y > 8 ? Blocks.LIGHT_GRAY_CONCRETE : (y + Math.abs(d)) % 4 < 2 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
				}
			}
			if ((b - b0) % 5 == 2) for (int d = -6; d <= 6; d += 6) put(middle + d, b, d == 0 ? 11 : 9, Blocks.SEA_LANTERN);
		}
		for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++) crates(middle + s * 11, b1 - 3 - i * 3, 1 + i % 2);
		end();
	}

	/** Patches of green and grey. */
	private static Block camouflage(int a, int b, int y) {
		double n = Math.sin(a * 0.42 + y * 0.35) + Math.sin(b * 0.55 - y * 0.5 + 1.3) + Math.sin((a + b) * 0.31);
		return n > 0.9 ? Blocks.GREEN_TERRACOTTA : n < -0.9 ? Blocks.CYAN_TERRACOTTA : Blocks.LIGHT_GRAY_CONCRETE;
	}

	/** The red kite with its bar, as on the wings of the fighters. */
	private static Block badge(int across, int up) {
		int d = Math.abs(across) + Math.abs(up);
		return d > 4 ? null : d == 4 ? Blocks.WHITE_CONCRETE : up == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE;
	}

	private void crates(int a, int b, int high) {
		for (int y = 1; y <= high; y++) for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) put(a + i, b + j, y, mixed(Blocks.BARREL, Blocks.SPRUCE_PLANKS, 45));
	}

	private void tank(int a, int b) {
		begin(Kind.TANK);
		for (int i = -7; i <= 7; i++) {
			for (int j = -7; j <= 7; j++) {
				double r = Math.sqrt(i * i + j * j);
				if (r < 7.4) put(a + i, b + j, 0, Blocks.SMOOTH_STONE);
				if (r > 6.45) continue;
				if (r > 5.35) for (int y = 1; y <= 8; y++) put(a + i, b + j, y, y == 6 || y == 5 ? Blocks.RED_CONCRETE : mixed(Blocks.WHITE_CONCRETE, Blocks.WHITE_TERRACOTTA, 8));
				put(a + i, b + j, 9, r > 5.35 ? Blocks.LIGHT_GRAY_CONCRETE : mixed(Blocks.WHITE_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE, 10));
				if (r < 3.3) put(a + i, b + j, 10, Blocks.LIGHT_GRAY_CONCRETE);
			}
		}
		for (int y = 1; y <= 9; y++) put(a, b - 7, y, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
		put(a, b, 11, Blocks.OCHRE_FROGLIGHT);
		end();
		// the pipe to the road, and a low wall around it all
		for (int j = 8; j <= 11; j++) put(a + 3, b - j, 1, Blocks.WAXED_COPPER_BLOCK);
		for (int i = -9; i <= 9; i++) {
			for (int j = -9; j <= 9; j++) if ((Math.abs(i) == 9 || Math.abs(j) == 9) && !(i == 3 && j == -9)) put(a + i, b + j, 1, Blocks.SMOOTH_STONE_SLAB);
		}
	}

	private void radar(int a, int b) {
		begin(Kind.RADAR);
		walls(a - 6, b - 5, 1, a + 6, b + 5, 5, Blocks.LIGHT_GRAY_CONCRETE);
		for (int i : new int[] {-6, 6}) for (int j : new int[] {-5, 5}) fill(a + i, b + j, 1, a + i, b + j, 5, Blocks.GRAY_CONCRETE);
		for (int i = -4; i <= 4; i++) if (i % 3 != 0) put(a + i, b - 5, 3, Blocks.LIGHT_BLUE_STAINED_GLASS);
		put(a, b - 5, 1, Blocks.IRON_BLOCK);
		put(a, b - 5, 2, Blocks.IRON_BLOCK);
		fill(a - 6, b - 5, 0, a + 6, b + 5, 0, Blocks.SMOOTH_STONE);
		fill(a - 6, b - 5, 6, a + 6, b + 5, 6, Blocks.GRAY_CONCRETE);
		put(a - 3, b, 5, Blocks.SEA_LANTERN);
		put(a + 3, b, 5, Blocks.SEA_LANTERN);
		// the dish looks over the runway
		fill(a - 1, b + 2, 7, a + 1, b + 3, 10, Blocks.IRON_BLOCK);
		fill(a, b + 2, 11, a, b + 2, 15, Blocks.IRON_BLOCK);
		for (int i = -6; i <= 6; i++) {
			for (int k = -6; k <= 6; k++) {
				double r = Math.sqrt(i * i + k * k);
				if (r < 6.45) put(a + i, b + 1 - (int) Math.round(r * r / 13), 14 + k, r > 5.4 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
			}
		}
		for (int j = 0; j < 3; j++) put(a, b - j, 14, Blocks.IRON_BLOCK);
		put(a, b - 3, 14, Blocks.OCHRE_FROGLIGHT);
		end();
	}

	/** Two bunkers under earth, with boxes between them. */
	private void depot(int a0, int b0) {
		begin(Kind.DEPOT);
		for (int n = 0; n < 2; n++) {
			int m = a0 + 5 + n * 15;
			for (int b = b0; b <= b0 + 15; b++) {
				for (int d = -6; d <= 6; d++) {
					put(m + d, b, 0, Blocks.SMOOTH_STONE);
					for (int y = 1; y <= 6; y++) {
						double r = d * d / (6.4 * 6.4) + (y - 0.5) * (y - 0.5) / (5.7 * 5.7);
						if (r > 1) continue;
						if (b == b0) put(m + d, b, y, Math.abs(d) <= 2 && y <= 4 ? Blocks.IRON_BLOCK : Math.abs(d) == 3 && y <= 5 || y == 5 && Math.abs(d) <= 3 ? (y + d & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
						else if (r > 0.62 || b == b0 + 15) put(m + d, b, y, r > 0.8 ? mixed(Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT, 15) : Blocks.LIGHT_GRAY_CONCRETE);
						else if (Math.abs(d) > 1 && Math.abs(d) < 4 && y < 3 && b % 3 != 0) put(m + d, b, y, Blocks.BARREL);
					}
				}
			}
		}
		for (int b = b0 + 1; b < b0 + 13; b += 4) crates(a0 + 12, b, 1 + b % 3);
		end();
	}

	private void staff(int a0, int b0) {
		begin(Kind.STAFF);
		int a1 = a0 + 24, b1 = b0 + 11;
		fill(a0, b0, 0, a1, b1, 0, Blocks.SMOOTH_STONE);
		walls(a0, b0, 1, a1, b1, 9, Blocks.LIGHT_GRAY_CONCRETE);
		for (int y : new int[] {2, 3, 7, 8}) {
			for (int a = a0 + 1; a < a1; a++) if ((a - a0) % 4 != 0) for (int b : new int[] {b0, b1}) put(a, b, y, Blocks.LIGHT_BLUE_STAINED_GLASS);
			for (int b = b0 + 1; b < b1; b++) if ((b - b0) % 4 != 0) for (int a : new int[] {a0, a1}) put(a, b, y, Blocks.LIGHT_BLUE_STAINED_GLASS);
		}
		fill(a0 + 1, b0 + 1, 5, a1 - 1, b1 - 1, 5, Blocks.SPRUCE_PLANKS);
		fill(a0 + 11, b0, 1, a0 + 13, b0, 3, Blocks.IRON_BLOCK);
		fill(a0, b0, 10, a1, b1, 10, Blocks.GRAY_CONCRETE);
		walls(a0, b0, 11, a1, b1, 11, Blocks.LIGHT_GRAY_CONCRETE);
		for (int a = a0 + 4; a < a1; a += 8) for (int y : new int[] {4, 9}) put(a, b0 + 5, y, Blocks.SEA_LANTERN);
		// a mast with a red and white pattern
		for (int y = 11; y <= 24; y++) put(a0 + 4, b0 + 6, y, y / 3 % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
		put(a0 + 4, b0 + 6, 25, Blocks.SHROOMLIGHT);
		fill(a0 + 16, b0 + 4, 11, a0 + 19, b0 + 7, 12, Blocks.LIGHT_GRAY_CONCRETE);
		end();
		// the flag
		for (int y = 1; y <= 13; y++) put(a0 + 12, b0 - 5, y, Blocks.POLISHED_BLACKSTONE_WALL);
		for (int i = 1; i <= 7; i++) {
			for (int k = 0; k <= 4; k++) {
				int d = Math.abs(i - 4) + Math.abs(k - 2);
				put(a0 + 12 + i, b0 - 5, 9 + k, d == 2 || d == 0 ? Blocks.WHITE_WOOL : Blocks.RED_WOOL);
			}
		}
	}

	private void hut(int a0, int b0) {
		int a1 = a0 + 13, b1 = b0 + 8;
		fill(a0, b0, 0, a1, b1, 0, Blocks.SPRUCE_PLANKS);
		walls(a0, b0, 1, a1, b1, 3, Blocks.SPRUCE_PLANKS);
		for (int a : new int[] {a0, a1}) for (int b : new int[] {b0, b1}) fill(a, b, 1, a, b, 3, Blocks.STRIPPED_SPRUCE_LOG);
		for (int a = a0 + 2; a < a1; a += 3) for (int b : new int[] {b0, b1}) put(a, b, 2, Blocks.GLASS);
		fill(a0 + 6, b0, 1, a0 + 6, b0, 2, Blocks.DARK_OAK_PLANKS);
		put(a0 + 6, b0 + 4, 3, Blocks.SEA_LANTERN);
		for (int k = 0; k <= 5; k++) {
			for (int a = a0 - 1; a <= a1 + 1; a++) {
				put(a, b0 - 1 + k, 4 + k / 2, camouflage(a, k, 0));
				put(a, b1 + 1 - k, 4 + k / 2, camouflage(a, k + 7, 0));
			}
		}
		for (int a : new int[] {a0, a1}) for (int k = 2; k <= 5; k++) for (int y = 4; y < 4 + k / 2; y++) {
			put(a, b0 - 1 + k, y, Blocks.SPRUCE_PLANKS);
			put(a, b1 + 1 - k, y, Blocks.SPRUCE_PLANKS);
		}
	}

	/** Sandbags in a ring around two barrels. */
	private void gun(int a, int b) {
		begin(Kind.GUN);
		for (int i = -4; i <= 4; i++) {
			for (int j = -4; j <= 4; j++) {
				double r = Math.sqrt(i * i + j * j);
				if (r < 4.4) put(a + i, b + j, 0, Blocks.COARSE_DIRT);
				if (r >= 4.4 || r < 3.3 || i == 0 && j < 0) continue;
				put(a + i, b + j, 1, Blocks.PACKED_MUD);
				put(a + i, b + j, 2, Blocks.MUD_BRICK_SLAB);
			}
		}
		fill(a - 1, b - 1, 1, a + 1, b + 1, 1, Blocks.POLISHED_BLACKSTONE);
		fill(a - 1, b, 2, a + 1, b, 2, Blocks.SMOOTH_BASALT);
		for (int s = -1; s <= 1; s += 2) for (int y = 3; y <= 5; y++) put(a + s, b, y, y == 3 ? Blocks.POLISHED_BLACKSTONE_WALL : Blocks.IRON_BARS);
		end();
	}

	private void tower(int a, int b) {
		for (int i : new int[] {-2, 2}) for (int j : new int[] {-2, 2}) for (int y = 0; y <= 12; y++) put(a + i, b + j, y, y > 9 ? Blocks.SPRUCE_FENCE : Blocks.STRIPPED_SPRUCE_LOG);
		for (int y = 3; y <= 7; y += 4) walls(a - 2, b - 2, y, a + 2, b + 2, y, Blocks.STRIPPED_SPRUCE_LOG);
		fill(a - 2, b - 2, 9, a + 2, b + 2, 9, Blocks.SPRUCE_PLANKS);
		walls(a - 2, b - 2, 10, a + 2, b + 2, 10, Blocks.SPRUCE_PLANKS);
		fill(a - 3, b - 3, 13, a + 3, b + 3, 13, Blocks.GREEN_TERRACOTTA);
		put(a, b, 12, Blocks.SEA_LANTERN);
	}

	/** Lorries, containers and boxes, so that it looks as if somebody works here. */
	private void yard() {
		lorry(-31, 12);
		lorry(23, 21);
		lorry(38, 21);
		lorry(-8, 60);
		Block[] colours = {Blocks.ORANGE_TERRACOTTA, Blocks.BLUE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.GREEN_TERRACOTTA};
		for (int i = 0; i < 4; i++) {
			int a = 38 + i / 2 * 9, b = 48 + i % 2 * 4;
			for (int k = 0; k < 7; k++) fill(a + k, b, 1, a + k, b + 2, 3, k % 6 == 0 ? Blocks.GRAY_CONCRETE : colours[i]);
		}
		fill(47, 49, 4, 53, 51, 6, Blocks.CYAN_TERRACOTTA);
		crates(58, 51, 2);
		crates(61, 54, 1);
		crates(-38, 25, 2);
		crates(-38, 29, 1);
		crates(12, 24, 1);
		crates(64, 21, 2);
	}

	private void lorry(int a, int b) {
		fill(a, b, 1, a + 7, b + 2, 1, Blocks.GRAY_CONCRETE);
		for (int i : new int[] {1, 6}) for (int j : new int[] {0, 2}) put(a + i, b + j, 1, Blocks.BLACK_CONCRETE);
		fill(a, b, 2, a + 4, b + 2, 3, Blocks.GREEN_WOOL);
		fill(a + 6, b, 2, a + 7, b + 2, 2, Blocks.GREEN_CONCRETE);
		fill(a + 6, b, 3, a + 7, b + 2, 3, Blocks.BLACK_STAINED_GLASS);
	}

	private void fence() {
		BlockState along = Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
		BlockState across = Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
		for (int a = -HALF; a <= HALF; a++) for (int b : new int[] {FRONT, BACK}) post(a, b, Math.floorMod(a, 8) == 3 ? null : along);
		for (int b = FRONT; b <= BACK; b++) if (Math.abs(b) > 11) for (int a : new int[] {-HALF, HALF}) post(a, b, Math.floorMod(b, 8) == 3 ? null : across);
	}

	private void post(int a, int b, BlockState bars) {
		for (int y = 1; y <= 2; y++) {
			if (bars == null) put(a, b, y, Blocks.LIGHT_GRAY_CONCRETE);
			else put(a, b, y, bars);
		}
	}
}
