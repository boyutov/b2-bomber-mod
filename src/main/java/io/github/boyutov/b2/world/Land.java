package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.entity.B2Entity;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Land that is still missing. Aircraft and what they fire get to places whose chunks have not been made yet, and a server that is asked for a
 * block there stands still until they are. So nobody asks: the way is free above the height that the land is going to have.
 */
public final class Land {
	/** By how many blocks the generator's rough idea of the surface may be too low. */
	private static final int SPARE = 8;
	/** Heights to remember in each dimension. */
	private static final int MOST = 4096;
	/** Something this near to the ground, or on it within so many seconds, needs the land. */
	private static final double LOW = 24, SOON = 4;
	private static final int UNKNOWN = Integer.MIN_VALUE;
	/** One lets things move on, the other one asks for the land. */
	private static final TicketType ALOFT = claim("aloft", TicketType.FLAG_SIMULATION), GROUND = claim("ground", TicketType.FLAG_LOADING);
	private static final Map<ResourceKey<Level>, Long2IntLinkedOpenHashMap> ROUGH = new HashMap<>();

	private Land() {
	}

	private static TicketType claim(String name, int kind) {
		return Registry.register(BuiltInRegistries.TICKET_TYPE, B2Mod.id(name), new TicketType(40, kind | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED));
	}

	/** Has to be called early, before the registries are closed. */
	public static void init() {
	}

	public static void clear() {
		ROUGH.clear();
	}

	public static boolean here(ServerLevel level, double x, double z) {
		return level.getChunkSource().getChunkNow(Mth.floor(x) >> 4, Mth.floor(z) >> 4) != null;
	}

	/** Whether there is land everywhere below something, and right beside it. */
	public static boolean below(ServerLevel level, Entity entity) {
		return below(level, entity, 1);
	}

	/** @param beside how far around it there has to be land as well, blocks */
	public static boolean below(ServerLevel level, Entity entity, double beside) {
		return below(level, entity.getBoundingBox().inflate(beside));
	}

	/** Whether there is land everywhere below a part of the sky. */
	static boolean below(ServerLevel level, AABB box) {
		for (int x = Mth.floor(box.minX) >> 4; x <= Mth.floor(box.maxX) >> 4; x++) {
			for (int z = Mth.floor(box.minZ) >> 4; z <= Mth.floor(box.maxZ) >> 4; z++) if (level.getChunkSource().getChunkNow(x, z) == null) return false;
		}
		return true;
	}

	/** Whether somebody flies where the land around him is still missing. */
	public static boolean outrun(ServerLevel level) {
		for (ServerPlayer p : level.players()) if (p.getVehicle() instanceof B2Entity && !below(level, p, 48)) return true;
		return false;
	}

	/** Height of the ground: as it is, or about as the world generator is going to make it. */
	public static int height(ServerLevel level, double x, double z) {
		int bx = Mth.floor(x), bz = Mth.floor(z);
		LevelChunk chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
		return chunk != null ? chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15) + 1 : rough(level, bx >> 4, bz >> 4);
	}

	/** About how high the land in a chunk is going to be. */
	static int rough(ServerLevel level, int chunkX, int chunkZ) {
		Long2IntLinkedOpenHashMap heights = ROUGH.computeIfAbsent(level.dimension(), k -> new Long2IntLinkedOpenHashMap());
		long chunk = ChunkPos.asLong(chunkX, chunkZ);
		int known = heights.getOrDefault(chunk, UNKNOWN);
		if (known != UNKNOWN) return known;
		int height = estimate(level, chunkX * 16 + 8, chunkZ * 16 + 8);
		if (heights.size() >= MOST) heights.removeFirstInt();
		heights.put(chunk, height);
		return height;
	}

	private static int estimate(ServerLevel level, int x, int z) {
		ServerChunkCache source = level.getChunkSource();
		if (source.getGenerator() instanceof NoiseBasedChunkGenerator generator) {
			// the generator's own rough idea of the surface: quick, and a little too low
			DensityFunction surface = source.randomState().router().preliminarySurfaceLevel();
			if (surface.minValue() < surface.maxValue()) return Math.max(generator.getSeaLevel(), Mth.floor(surface.compute(new DensityFunction.SinglePointContext(x, 0, z))) + SPARE);
		}
		return source.getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
	}

	/** Everything of a kind in a part of the sky. The level itself does not name what is above land that is still missing. */
	public static <E extends Entity> List<E> aloft(ServerLevel level, Class<E> kind, AABB where, Predicate<? super E> wanted) {
		List<E> found = new ArrayList<>();
		for (Entity e : level.getAllEntities()) {
			if (!kind.isInstance(e) || e.isRemoved() || !where.intersects(e.getBoundingBox())) continue;
			E one = kind.cast(e);
			if (wanted.test(one)) found.add(one);
		}
		return found;
	}

	/** The first solid thing on a short way. */
	public static BlockHitResult sweep(ServerLevel level, Vec3 from, Vec3 to, ClipContext.Fluid fluid, Entity who) {
		if (here(level, from.x, from.z) && here(level, to.x, to.z)) return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, fluid, who));
		BlockPos at = BlockPos.containing(to);
		return to.y > height(level, to.x, to.z) ? BlockHitResult.miss(to, Direction.UP, at) : new BlockHitResult(to, Direction.UP, at, false);
	}

	/**
	 * Fast things leave the area around the players in which the game moves entities, and would hang in the air there. This keeps one going for
	 * the next two seconds. Land is only asked for where it comes down soon, and below what would be lost without it.
	 */
	public static void keepGoing(ServerLevel level, Entity entity) {
		level.getChunkSource().addTicketWithRadius(ALOFT, entity.chunkPosition(), 3);
		// a chunk that is put away takes everything with it that is above it at that moment and that can be saved; and a crew needs the land first of all
		if (entity.shouldBeSaved() || entity.isVehicle()) level.getChunkSource().addTicketWithRadius(GROUND, entity.chunkPosition(), 1);
		Vec3 v = entity.getDeltaMovement().scale(20);
		double above = entity.getY() - height(level, entity.getX(), entity.getZ()), left = above < LOW ? 0 : v.y < -1 ? above / -v.y : SOON;
		if (left < SOON) level.getChunkSource().addTicketWithRadius(GROUND, new ChunkPos(Mth.floor(entity.getX() + v.x * left) >> 4, Mth.floor(entity.getZ() + v.z * left) >> 4), 2);
	}

	/** Has the land around a place made if it is not there yet, and keeps it for the next two seconds. */
	public static void prepare(ServerLevel level, double x, double z, int chunks) {
		level.getChunkSource().addTicketWithRadius(GROUND, new ChunkPos(Mth.floor(x) >> 4, Mth.floor(z) >> 4), chunks);
	}

	/** Has the land around a place made, and tells whether all of it is there already. @param wide how far it reaches, blocks */
	public static boolean ready(ServerLevel level, Vec3 at, double wide) {
		prepare(level, at.x, at.z, Mth.ceil(wide / 16));
		return below(level, AABB.ofSize(at, wide * 2, 1, wide * 2));
	}

	/** Keeps a single chunk and what stands in it there for the next two seconds. Nothing moves in it. */
	static void keep(ServerLevel level, ChunkPos chunk) {
		level.getChunkSource().addTicketWithRadius(GROUND, chunk, 0);
	}

	/** Keeps the land around a place there, and everything on it going, for the next two seconds. */
	static void hold(ServerLevel level, Vec3 place, int chunks) {
		ChunkPos middle = new ChunkPos(BlockPos.containing(place));
		level.getChunkSource().addTicketWithRadius(GROUND, middle, chunks);
		level.getChunkSource().addTicketWithRadius(ALOFT, middle, chunks);
	}
}
