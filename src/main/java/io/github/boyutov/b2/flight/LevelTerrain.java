package io.github.boyutov.b2.flight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The Minecraft world as the flight physics sees it. Leaves and plants give way, water carries like ground. */
public final class LevelTerrain implements FlightModel.Terrain, Aerobatics.Ground {
	private final Level level;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	public LevelTerrain(Level level) {
		this.level = level;
	}

	/** Whether a block column has arrived. The client's level claims to have every chunk, so the chunk source is asked instead. */
	public static boolean loaded(Level level, int x, int z) {
		return level.getChunkSource().hasChunk(x >> 4, z >> 4);
	}

	/** Fast things leave the area around the players in which the game moves entities, and would hang in the air there; this keeps them going for the next two seconds. */
	public static void keepGoing(ServerLevel level, Entity entity) {
		level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, entity.chunkPosition(), 3);
	}

	@Override
	public double surface(double x, double yTop, double z, double depth) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		if (!loaded(level, bx, bz)) return NONE;
		double bottom = yTop - depth;
		for (int y = Mth.floor(yTop), last = Mth.floor(bottom); y >= last; y--) {
			double top = y + height(bx, y, bz);
			if (top > y && top <= yTop && top >= bottom) return top;
		}
		return NONE;
	}

	@Override
	public double height(double x, double z) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		return loaded(level, bx, bz) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) : NONE;
	}

	@Override
	public boolean solid(double x, double y, double z) {
		int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
		return loaded(level, bx, bz) && y - by < height(bx, by, bz);
	}

	/** Height of the solid part of a block, 0 if the aircraft can pass through it. */
	private double height(int x, int y, int z) {
		BlockState state = level.getBlockState(pos.set(x, y, z));
		if (state.isAir()) return 0;
		if (state.getFluidState().is(FluidTags.WATER)) return 0.88;
		if (yields(state)) return 0;
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() ? 0 : Math.min(1, shape.max(Direction.Axis.Y));
	}

	/** Blocks that a bomber simply brushes aside. */
	public static boolean yields(BlockState state) {
		return state.is(BlockTags.LEAVES) || state.canBeReplaced() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS);
	}
}
