package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.flight.LevelTerrain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Looks for flat ground, levels it and paves a runway with markings and lights. */
public final class RunwayBuilder {
	public static final int LENGTH = 240;
	/** Paved half width: 25 blocks in all. */
	public static final int HALF = 12;
	/** Half width kept free of trees and hills, because the wings span 52 blocks. */
	private static final int CLEAR = 30;
	private static final int MAX_UNEVEN = 5;
	private static final int MAX_SIDE_CUT = 9;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/** 3 x 5 digits, rows from the top. */
	private static final int[] DIGITS = {0b111_101_101_101_111, 0b010_110_010_010_111, 0b111_001_111_100_111, 0b111_001_111_001_111, 0b101_101_111_001_001,
			0b111_100_111_001_111, 0b111_100_111_101_111, 0b111_001_010_010_010, 0b111_101_111_101_111, 0b111_101_111_001_111};

	private static final class Plan {
		ServerLevel level;
		ServerPlayer player;
		/** Middle of the near end, on the surface. */
		BlockPos start, clicked;
		Direction direction;
		int uneven;
		String problem;
		int worst;
		long made;
		int row = -4;
	}

	private static final Map<UUID, Plan> PLANS = new HashMap<>();
	private static final List<Plan> JOBS = new ArrayList<>();

	private RunwayBuilder() {
	}

	/** @return true when the construction starts */
	public static boolean use(ServerLevel level, ServerPlayer player, BlockPos clicked) {
		Direction direction = player.getDirection();
		Plan plan = PLANS.get(player.getUUID());
		if (plan != null && plan.level == level && plan.problem == null && plan.direction.getAxis() == direction.getAxis() && plan.clicked.closerThan(clicked, 5) && level.getGameTime() - plan.made < 20 * 40) {
			PLANS.remove(player.getUUID());
			JOBS.add(plan);
			player.displayClientMessage(Component.translatable("b2.runway.building"), true);
			return true;
		}
		plan = survey(level, player, clicked, direction);
		PLANS.put(player.getUUID(), plan);
		if (plan.problem != null) {
			player.displayClientMessage(Component.translatable(plan.problem, plan.worst), true);
			level.playSound(null, clicked, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1, 1);
		} else {
			player.displayClientMessage(Component.translatable("b2.runway.ready", plan.uneven), true);
			level.playSound(null, clicked, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1, 0.8F);
		}
		return false;
	}

	private static Plan survey(ServerLevel level, ServerPlayer player, BlockPos clicked, Direction direction) {
		Plan plan = new Plan();
		plan.level = level;
		plan.player = player;
		plan.clicked = clicked;
		plan.direction = direction;
		plan.made = level.getGameTime();
		Direction right = direction.getClockWise();
		BlockPos start = clicked.relative(direction, -LENGTH / 2);
		plan.start = start;
		List<Integer> strip = new ArrayList<>(), sides = new ArrayList<>();
		int water = 0, columns = 0;
		for (int i = 0; i < LENGTH; i += 3) {
			for (int j = -CLEAR; j <= CLEAR; j += 3) {
				int x = start.getX() + direction.getStepX() * i + right.getStepX() * j, z = start.getZ() + direction.getStepZ() * i + right.getStepZ() * j;
				if (!level.hasChunk(x >> 4, z >> 4)) {
					plan.problem = "b2.runway.not_loaded";
					return plan;
				}
				int y = ground(level, x, z);
				if (!level.getFluidState(new BlockPos(x, y + 1, z)).isEmpty()) water++;
				columns++;
				(Math.abs(j) <= HALF ? strip : sides).add(y);
			}
		}
		if (water * 12 > columns) {
			plan.problem = "b2.runway.water";
			return plan;
		}
		int[] heights = strip.stream().mapToInt(Integer::intValue).sorted().toArray();
		int middle = heights[heights.length / 2];
		int[] off = Arrays.stream(heights).map(h -> Math.abs(h - middle)).sorted().toArray();
		plan.uneven = off[(int) (off.length * 0.97)];
		int[] cut = sides.stream().mapToInt(h -> h - middle).sorted().toArray();
		int side = cut[(int) (cut.length * 0.97)];
		plan.start = new BlockPos(start.getX(), middle, start.getZ());
		if (plan.uneven > MAX_UNEVEN || side > MAX_SIDE_CUT) {
			plan.problem = "b2.runway.uneven";
			plan.worst = Math.max(plan.uneven, side);
		}
		return plan;
	}

	/** Height of the topmost block of real ground, below trees and plants. */
	private static int ground(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
		while (p.getY() > level.getMinY() && !isGround(level.getBlockState(p))) p.move(Direction.DOWN);
		return p.getY();
	}

	private static boolean isGround(BlockState state) {
		return !state.isAir() && state.getFluidState().isEmpty() && !LevelTerrain.yields(state) && !state.is(BlockTags.LOGS);
	}

	public static void tick() {
		for (Plan plan : PLANS.values()) {
			long age = plan.level.getGameTime() - plan.made;
			if (plan.problem == null && age < 20 * 40 && age % 10 == 0 && !plan.player.hasDisconnected()) outline(plan);
		}
		if (JOBS.isEmpty()) return;
		for (Plan plan : List.copyOf(JOBS)) {
			for (int n = 0; n < 3 && plan.row < LENGTH + 4; n++) row(plan, plan.row++);
			if (plan.row >= LENGTH + 4) {
				JOBS.remove(plan);
				finish(plan);
			}
		}
	}

	public static void clear() {
		PLANS.clear();
		JOBS.clear();
	}

	private static void outline(Plan plan) {
		Direction right = plan.direction.getClockWise();
		for (int i = 0; i <= LENGTH; i += 6) {
			for (int s = -1; s <= 1; s += 2) dot(plan, right, Math.min(i, LENGTH - 1), s * HALF);
		}
		for (int j = -HALF; j <= HALF; j += 3) {
			dot(plan, right, 0, j);
			dot(plan, right, LENGTH - 1, j);
		}
	}

	private static void dot(Plan plan, Direction right, int i, int j) {
		double x = plan.start.getX() + 0.5 + plan.direction.getStepX() * i + right.getStepX() * j, z = plan.start.getZ() + 0.5 + plan.direction.getStepZ() * i + right.getStepZ() * j;
		plan.level.sendParticles(plan.player, ParticleTypes.END_ROD, true, true, x, plan.start.getY() + 1.6, z, 1, 0, 0, 0, 0);
	}

	private static void row(Plan plan, int i) {
		ServerLevel level = plan.level;
		RandomSource random = level.getRandom();
		Direction direction = plan.direction, right = direction.getClockWise();
		int y0 = plan.start.getY();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int j = -CLEAR; j <= CLEAR; j++) {
			int x = plan.start.getX() + direction.getStepX() * i + right.getStepX() * j, z = plan.start.getZ() + direction.getStepZ() * i + right.getStepZ() * j;
			if (!level.hasChunk(x >> 4, z >> 4)) continue;
			int soil = ground(level, x, z), top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
			BlockState turf = level.getBlockState(p.set(x, soil, z));
			for (int y = top; y > y0; y--) {
				if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
			}
			boolean paved = Math.abs(j) <= HALF && i >= 0 && i < LENGTH;
			int beyond = Math.max(Math.abs(j) - HALF, Math.max(-i, i - LENGTH + 1));
			if (paved) {
				level.setBlock(p.set(x, y0, z), paint(i, j, direction, random), FLAGS);
				for (int y = y0 - 1; y > y0 - 12 && !isGround(level.getBlockState(p.set(x, y, z))); y--) level.setBlock(p, Blocks.STONE.defaultBlockState(), FLAGS);
			} else if (soil > y0) {
				level.setBlock(p.set(x, y0, z), turf, FLAGS);
			} else if (beyond <= 4) {
				// a gentle bank instead of a wall
				for (int y = soil + 1; y <= y0 - beyond + 1; y++) level.setBlock(p.set(x, y, z), y == y0 - beyond + 1 ? turf : Blocks.DIRT.defaultBlockState(), FLAGS);
			}
		}
	}

	/** The surface at {@code i} blocks along and {@code j} blocks to the right of the middle. */
	private static BlockState paint(int i, int j, Direction direction, RandomSource random) {
		int a = Math.abs(j), end = Math.min(i, LENGTH - 1 - i);
		boolean far = i > LENGTH / 2;
		if (end == 0 && a % 3 == 0) return Blocks.VERDANT_FROGLIGHT.defaultBlockState();
		if (a == HALF) return (end + 6) % 12 == 0 ? (end < 60 ? Blocks.OCHRE_FROGLIGHT : Blocks.SEA_LANTERN).defaultBlockState() : asphalt(random);
		if (a == HALF - 1) return white(random);
		if (end >= 4 && end < 16) return a >= 2 && a <= HALF - 3 && a % 3 != 1 ? white(random) : asphalt(random);
		if (end >= 20 && end < 30) {
			int number = far ? Runway.number(-direction.getStepX(), -direction.getStepZ()) : Runway.number(direction.getStepX(), direction.getStepZ());
			int column = (far ? -j : j) + 3, row = 4 - (end - 20) / 2;
			if (column >= 0 && column < 7 && column != 3) {
				int digit = column < 3 ? number / 10 : number % 10, c = column < 3 ? column : column - 4;
				if ((DIGITS[digit] >> (14 - row * 3 - c) & 1) != 0) return white(random);
			}
			return asphalt(random);
		}
		if (end >= 46 && end < 58 && (a == 5 || a == 6)) return white(random);
		if ((end >= 72 && end < 80 || end >= 92 && end < 100) && a == 5) return white(random);
		if (a == 0 && end > 34 && end % 12 < 7) return white(random);
		if (end > 38 && end < 96 && (a >= 5 && a <= 7 || a <= 1) && random.nextInt(100) < 34 - Math.abs(end - 60) / 2) return Blocks.BLACK_CONCRETE.defaultBlockState();
		return asphalt(random);
	}

	private static BlockState asphalt(RandomSource random) {
		int r = random.nextInt(100);
		return (r < 5 ? Blocks.CYAN_TERRACOTTA : r < 7 ? Blocks.BLACK_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState();
	}

	private static BlockState white(RandomSource random) {
		return (random.nextInt(12) == 0 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState();
	}

	private static void finish(Plan plan) {
		List<Runway> all = new ArrayList<>(plan.level.getAttachedOrElse(B2Registry.RUNWAYS, List.of()));
		BlockPos start = plan.start.above();
		all.removeIf(r -> r.start().closerThan(start, 40));
		all.add(new Runway(start, plan.direction, LENGTH, 2 * HALF + 1));
		plan.level.setAttached(B2Registry.RUNWAYS, List.copyOf(all));
		if (!plan.player.hasDisconnected()) {
			plan.player.displayClientMessage(Component.translatable("b2.runway.done"), true);
			plan.level.playSound(null, plan.player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 1);
		}
	}
}
