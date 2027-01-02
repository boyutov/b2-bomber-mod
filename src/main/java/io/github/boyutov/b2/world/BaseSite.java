package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.flight.LevelTerrain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Looks for a level place far from everything that players have built, flattens it and puts up the enemy base, a little every tick. */
final class BaseSite {
	private enum Step {SEARCH, LOAD, LEVEL, BUILD, READY, FAILED}

	/** Distance from home, blocks, and how much farther each round of the search goes. */
	private static final int NEAREST = 1050, FARTHER = 210, ROUND = 14, ROUNDS = 12;
	/** Height differences that are fine at once, how much more every round allows, and what is taken only if there is nothing better. */
	private static final int FLAT = 5, PATIENCE = 2, UNEVEN = 22;
	/** Ticks that players may have spent near a place; more means that somebody may live there. */
	private static final long LIVED_IN = 20 * 60 * 3;
	/** Unnatural blocks, counted in every fourth column, that may disappear under the base. */
	private static final int RUIN = 30;
	/** Width of the slope around the levelled ground. */
	private static final int BANK = 6;

	private record Place(int x, int z, Direction along, int uneven) {
	}

	private final ServerLevel level;
	private final Vec3 home;
	private final double heading;
	private final RandomSource random;
	private final long seed;
	private final BasePlan plan;
	private final List<BasePlan.Piece> pieces;
	private final List<Place> uneven = new ArrayList<>();
	private Step step = Step.SEARCH;
	private int tried, waited, row, piece;
	/** The work here had begun before the world was closed. */
	private boolean begun;
	private Place place;
	private CompletableFuture<Place> search;
	private List<ChunkPos> chunks = List.of();
	private final int[] samples = new int[SAMPLES.length];
	private int sample, wet;
	/** The surface in the middle of the runway. */
	BlockPos origin = BlockPos.ZERO;
	Direction along = Direction.EAST;

	/** Points of the drawing whose height decides about a place. */
	private static final int[][] SAMPLES = grid();

	private static int[][] grid() {
		int[][] points = new int[35][];
		// neighbours are far apart in the list, so that a hill or a lake shows after a few of them
		for (int i = 0; i < points.length; i++) points[i * 13 % points.length] = new int[] {-78 + i / 5 * 26, -12 + i % 5 * 19};
		return points;
	}

	/** @param heading direction in which the search begins, radians */
	BaseSite(ServerLevel level, Vec3 home, double heading) {
		this.level = level;
		this.home = home;
		this.heading = heading;
		// of its own, because the search does not run on the thread of the server
		this.random = RandomSource.create(level.getRandom().nextLong());
		this.seed = random.nextLong();
		this.plan = new BasePlan(seed);
		this.pieces = plan.pieces();
	}

	/** Goes on with one that has been written down. */
	BaseSite(ServerLevel level, Vec3 home, CompoundTag t) {
		this.level = level;
		this.home = home;
		this.heading = t.getDoubleOr("heading", 0);
		this.random = RandomSource.create(level.getRandom().nextLong());
		this.seed = t.getLongOr("seed", 0);
		this.plan = new BasePlan(seed);
		this.pieces = plan.pieces();
		BlockPos at = t.read("origin", BlockPos.CODEC).orElse(null);
		if (at == null) return;
		// the land has been torn up already, so it has to be this place
		take(new Place(at.getX(), at.getZ(), Direction.from2DDataValue(t.getIntOr("along", 0)), 0));
		origin = at;
		begun = true;
		row = t.getIntOr("row", 0);
		piece = t.getIntOr("piece", 0);
	}

	CompoundTag write() {
		CompoundTag t = new CompoundTag();
		t.putDouble("heading", heading);
		t.putLong("seed", seed);
		if (step != Step.LEVEL && step != Step.BUILD && !begun) return t;
		t.store("origin", BlockPos.CODEC, origin);
		t.putInt("along", along.get2DDataValue());
		t.putInt("row", row);
		t.putInt("piece", piece);
		return t;
	}

	long seed() {
		return seed;
	}

	BasePlan plan() {
		return plan;
	}

	boolean ready() {
		return step == Step.READY;
	}

	boolean failed() {
		return step == Step.FAILED;
	}

	BlockPos at(int a, int b, int y) {
		return BasePlan.place(origin, along, a, b, y);
	}

	void tick() {
		switch (step) {
			case SEARCH -> search();
			case LOAD -> load();
			case LEVEL -> {
				hold();
				for (int n = 0; n < 4 && step == Step.LEVEL; n++) flatten(row++);
			}
			case BUILD -> {
				hold();
				for (int n = 0; n < 700 && piece < pieces.size(); n++) {
					BasePlan.Piece p = pieces.get(piece++);
					level.setBlock(at(p.a(), p.b(), p.y()), p.state().rotate(BasePlan.turn(along)), RunwayBuilder.FLAGS);
				}
				if (piece == pieces.size()) step = Step.READY;
			}
			default -> { }
		}
	}

	// ---- where ---------------------------------------------------------------------------------------------------------------

	/** The search runs beside the game: like the generator of structures it only asks for heights and needs no land for that. */
	private void search() {
		if (search == null) search = CompletableFuture.supplyAsync(this::find, Util.backgroundExecutor());
		if (!search.isDone()) return;
		Place found = search.exceptionally(e -> {
			B2Mod.LOG.error("No place for a base", e);
			return null;
		}).join();
		search = null;
		if (found == null) step = Step.FAILED;
		else take(found);
	}

	/** @return the next good place, or null if there is none */
	private Place find() {
		while (true) {
			// the longer it takes, the lower the demands
			int enough = FLAT + PATIENCE * (tried / ROUND);
			boolean last = tried == ROUND * ROUNDS;
			if (!uneven.isEmpty() && (last || uneven.getFirst().uneven <= enough)) return uneven.removeFirst();
			if (last) return null;
			Place p = pick();
			boolean useful = level.getWorldBorder().isWithinBounds(new BlockPos(p.x, 0, p.z));
			sample = wet = 0;
			while (useful && sample < SAMPLES.length) useful = measure(p);
			if (!useful) continue;
			int difference = difference();
			if (difference <= enough) return p;
			uneven.add(new Place(p.x, p.z, p.along, difference));
			uneven.sort(Comparator.comparingInt(Place::uneven));
		}
	}

	/** First ahead, then more and more to the sides, and farther away with every round. */
	private Place pick() {
		int n = tried % ROUND, side = (n + 1) / 2 * (n % 2 == 0 ? 1 : -1);
		double angle = heading + (side + random.nextDouble() * 0.6 - 0.3) * 2 * Math.PI / ROUND, distance = NEAREST + tried / ROUND * FARTHER + random.nextInt(FARTHER);
		tried++;
		return new Place((int) Math.round(home.x - Math.sin(angle) * distance), (int) Math.round(home.z + Math.cos(angle) * distance), Direction.from2DDataValue(random.nextInt(4)), 0);
	}

	/** One more height. @return false if the place is of no use */
	private boolean measure(Place place) {
		BlockPos p = BasePlan.place(new BlockPos(place.x, 0, place.z), place.along, SAMPLES[sample][0], SAMPLES[sample][1], 0);
		ServerChunkCache source = level.getChunkSource();
		ChunkGenerator land = source.getGenerator();
		int y = land.getBaseHeight(p.getX(), p.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState()) - 1;
		if (y < level.getMinY() || y < land.getSeaLevel() && land.getBaseHeight(p.getX(), p.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) <= y) wet++;
		samples[sample++] = y;
		// three better ones are enough to fall back on
		return wet < 2 && difference() <= (uneven.size() < 3 ? UNEVEN : uneven.get(2).uneven);
	}

	/** Between the highest and the lowest of the heights so far, but for one odd one at either end. */
	private int difference() {
		if (sample < 4) return 0;
		int[] sorted = Arrays.copyOf(samples, sample);
		Arrays.sort(sorted);
		return sorted[sample - 2] - sorted[1];
	}

	private void take(Place chosen) {
		place = chosen;
		origin = new BlockPos(chosen.x, 0, chosen.z);
		along = chosen.along;
		BlockPos p = at(-BasePlan.HALF - BANK, BasePlan.FRONT - BANK, 0), q = at(BasePlan.HALF + BANK, BasePlan.BACK + BANK, 0);
		chunks = new ArrayList<>();
		for (int x = Math.min(p.getX(), q.getX()) >> 4; x <= Math.max(p.getX(), q.getX()) >> 4; x++) for (int z = Math.min(p.getZ(), q.getZ()) >> 4; z <= Math.max(p.getZ(), q.getZ()) >> 4; z++) chunks.add(new ChunkPos(x, z));
		waited = 0;
		step = Step.LOAD;
	}

	/** Keeps the land there while the work goes on. */
	private void hold() {
		if (waited++ % 20 == 0) for (ChunkPos c : chunks) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, c, 0);
	}

	private void load() {
		hold();
		if (waited % 5 != 0) return;
		for (ChunkPos c : chunks) if (level.getChunkSource().getChunkNow(c.x, c.z) == null) {
			if (waited > 20 * 90 && !begun) step = Step.SEARCH;
			return;
		}
		if (begun) {
			step = Step.LEVEL;
			return;
		}
		String problem = problem();
		B2Mod.LOG.info("Place for a base near {} {}: {}", place.x, place.z, problem == null ? "good" : problem);
		if (problem != null) {
			step = Step.SEARCH;
			return;
		}
		row = -BasePlan.HALF - BANK;
		step = Step.LEVEL;
	}

	/** Looks at the real land: nobody has built here, no village, no lake; and finds the height of the base. */
	private String problem() {
		boolean untouched = true;
		for (ChunkPos c : chunks) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(c.x, c.z);
			if (chunk == null || chunk.getInhabitedTime() > LIVED_IN) return "somebody has been here";
			untouched &= chunk.getInhabitedTime() == 0;
		}
		int columns = 0, water = 0, strange = 0;
		List<Integer> heights = new ArrayList<>();
		BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
		for (int a = -BasePlan.HALF - BANK; a <= BasePlan.HALF + BANK; a += 2) {
			for (int b = BasePlan.FRONT - BANK; b <= BasePlan.BACK + BANK; b += 2) {
				BlockPos p = at(a, b, 0);
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) - 1;
				BlockState state = level.getBlockState(q.set(p.getX(), top, p.getZ()));
				columns++;
				if (!state.getFluidState().isEmpty()) water++;
				else if (!natural(state)) strange++;
				heights.add(RunwayBuilder.ground(level, p.getX(), p.getZ()));
			}
		}
		// where nobody has ever been, a few of them are an old well or a ruined portal; more are a village
		if (strange > (untouched ? RUIN : 0)) return strange + " blocks that are not from nature";
		if (water * 12 > columns) return "water";
		heights.sort(null);
		int low = heights.get(heights.size() / 25), high = heights.get(heights.size() - 1 - heights.size() / 25);
		if (high - low > UNEVEN + 4) return "too uneven, " + (high - low);
		origin = new BlockPos(origin.getX(), heights.get(heights.size() / 2), origin.getZ());
		return null;
	}

	/** What the world itself puts on its surface. */
	private static boolean natural(BlockState s) {
		return s.isAir() || LevelTerrain.yields(s) || s.is(BlockTags.LOGS) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.ICE) || s.is(BlockTags.SNOW)
				|| s.is(Blocks.GRAVEL) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CALCITE) || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON) || s.is(Blocks.BEE_NEST) || s.is(Blocks.CACTUS)
				|| s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BAMBOO) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.BEDROCK) || s.is(Blocks.END_STONE) || s.is(Blocks.LILY_PAD) || s.is(Blocks.POWDER_SNOW);
	}

	// ---- the ground -------------------------------------------------------------------------------------------------------------

	/** One row across the base: hills away, hollows filled, a slope at the edge. */
	private void flatten(int a) {
		if (a > BasePlan.HALF + BANK) {
			step = Step.BUILD;
			return;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int y0 = origin.getY();
		for (int b = BasePlan.FRONT - BANK; b <= BasePlan.BACK + BANK; b++) {
			BlockPos at = at(a, b, 0);
			int x = at.getX(), z = at.getZ();
			int beyond = Math.max(Math.max(Math.abs(a) - BasePlan.HALF, 0), Math.max(BasePlan.FRONT - b, b - BasePlan.BACK));
			int soil = RunwayBuilder.ground(level, x, z), top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
			BlockState turf = level.getBlockState(p.set(x, soil, z));
			if (!turf.isSolidRender()) turf = Blocks.DIRT.defaultBlockState();
			// outside, the land may rise by one block for each step away from the base, or fall
			int highest = beyond > 0 ? y0 + beyond * 2 : y0, lowest = beyond > 0 ? y0 - beyond * 2 : y0;
			for (int y = top; y > Math.min(highest, Math.max(soil, lowest)); y--) {
				BlockState state = level.getBlockState(p.set(x, y, z));
				// trees at the edge may stay as long as they stand on their own ground
				if (!state.isAir() && (beyond == 0 || y > highest && RunwayBuilder.isGround(state) || soil > highest || soil < lowest)) level.setBlock(p, Blocks.AIR.defaultBlockState(), RunwayBuilder.FLAGS);
			}
			if (soil > highest) level.setBlock(p.set(x, highest, z), turf, RunwayBuilder.FLAGS);
			for (int y = Math.max(soil + 1, lowest - 30); y <= lowest; y++) level.setBlock(p.set(x, y, z), y == lowest ? turf : filling(turf), RunwayBuilder.FLAGS);
		}
	}

	private static BlockState filling(BlockState turf) {
		Block block = turf.getBlock();
		return (turf.is(BlockTags.SAND) ? Blocks.SANDSTONE : turf.is(BlockTags.BASE_STONE_OVERWORLD) ? block : Blocks.DIRT).defaultBlockState();
	}
}
