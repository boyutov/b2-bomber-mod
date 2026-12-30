package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.net.CoursePayload;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The land on the course of a fast aircraft comes first. The game loads chunks in a circle around the player, as many beside and behind as ahead,
 * and at 70 m/s they are always late. So the strip that the aircraft crosses within the next seconds is asked for with a stronger claim, the
 * stronger the sooner it is needed. At any speed the pilot is told how high the land on his course is, long before it can be seen.
 */
public final class Course {
	/** Up to this speed the circle is good enough, m/s, unless the aircraft flies low. */
	private static final double FAST = 39;
	/** How far ahead: seconds, and blocks at most. Heights cost next to nothing, so the pilot knows them for longer. */
	private static final double SECONDS = 6, FARTHEST = 480, KNOWN = 12;
	/** Blocks from one place on the course to the next one. */
	private static final int STEP = 24;
	/** How many chunks around a place are claimed: the nearest one that is missing, those further ahead, and one that is there already. */
	private static final double WIDE = 6, NARROW = 4, DONE = 5;
	/** Seconds over which the claims get weaker. */
	private static final double WINDOW = 3;
	/** Seconds: with less land than that ahead everything new comes too late, and so much of it is given up then. */
	private static final double LATE = 0.8, SKIP = 3;
	/** Up to this many radians per tick the flight counts as straight. In a turn nobody knows yet what may be given up. */
	private static final double STRAIGHT = 0.006;
	/** An aircraft that is less than this many blocks above the ground cannot do without the land. */
	private static final double LOW = 40;
	/** Ticks between two looks ahead, and how long a claim lasts when it is not renewed. */
	private static final int PAUSE = 4, LASTS = 30;
	/** Nanoseconds that the heights may take in one go. */
	private static final long MOST = 2_500_000;
	/** Seconds until the place whose chunks are sent first. */
	private static final double SOON = 0.65;
	/** Chunks around that place that must not wait, and how many of them may go in one tick. */
	private static final int CLOSE = 5;
	public static final int AT_ONCE = 6;
	private static final TicketType CLAIM = Registry.register(BuiltInRegistries.TICKET_TYPE, B2Mod.id("course"),
			new TicketType(LASTS, TicketType.FLAG_LOADING | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED));

	/** Chunks whose height the pilot knows. */
	private final LongOpenHashSet told = new LongOpenHashSet();
	private @Nullable UUID listener;
	private double heading;
	/** Blocks flown so far, and from which of them on land is asked for. */
	private double flown, start;

	/** Has to be called early, before the registries are closed. */
	public static void init() {
	}

	public void tick(ServerLevel level, B2Entity a, ServerPlayer pilot) {
		if (a.tickCount % PAUSE != 0) return;
		double speed = Math.hypot(a.flight.vx, a.flight.vz), now = Math.atan2(a.flight.vz, a.flight.vx), turn = Math.IEEEremainder(now - heading, 2 * Math.PI) / PAUSE;
		heading = now;
		if (speed < 1 || a.has(B2Entity.GROUND)) return;
		if (!pilot.getUUID().equals(listener) || told.size() > 3000) {
			told.clear();
			listener = pilot.getUUID();
		}
		double x = a.getX(), z = a.getZ(), h = now;
		boolean straight = Math.abs(turn) < STRAIGHT;
		ChunkPos[] places = new ChunkPos[(int) (speed * KNOWN / STEP) + 1];
		LongArrayList fresh = new LongArrayList();
		IntArrayList heights = new IntArrayList();
		long began = System.nanoTime();
		for (int n = 0; n < places.length; n++) {
			ChunkPos place = places[n] = new ChunkPos(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
			for (int k = -1; k <= 1; k++) for (int i = -1; i <= 1; i++) {
				long chunk = ChunkPos.asLong(place.x + i, place.z + k);
				if (fresh.size() == CoursePayload.LIMIT || System.nanoTime() - began > MOST || !told.add(chunk)) continue;
				fresh.add(chunk);
				heights.add(height(level, place.x + i, place.z + k));
			}
			// a turn goes on for a while, but hardly ever full circle
			h += turn * STEP / speed * 20;
			turn *= 0.85;
			x += Math.cos(h) * STEP;
			z += Math.sin(h) * STEP;
		}
		if (!fresh.isEmpty() && ServerPlayNetworking.canSend(pilot, CoursePayload.TYPE)) ServerPlayNetworking.send(pilot, new CoursePayload(fresh.toLongArray(), heights.toIntArray()));
		flown += speed * PAUSE / 20;
		boolean low = low(level, a, speed, places);
		if (speed >= FAST || low) claim(level, speed, straight && !low, places);
	}

	/** Whether it is about to fly low above the ground. */
	private static boolean low(ServerLevel level, B2Entity a, double speed, ChunkPos[] places) {
		for (int n = 0; n < places.length && n * STEP <= speed * SKIP; n++) {
			if (a.getY() + Math.min(0, a.flight.vy) * n * STEP / speed < height(level, places[n].x, places[n].z) + LOW) return true;
		}
		return false;
	}

	/**
	 * Asks for the strip. Once the aircraft has caught up with the chunks that are being made, every further one would come just too late. So the
	 * next ones are given up, and from a place further ahead on the land is there in time again.
	 *
	 * @param free whether anything may be given up
	 */
	private void claim(ServerLevel level, double speed, boolean free, ChunkPos[] places) {
		if (!free) start = 0;
		int end = Math.min(places.length, (int) (Math.min(speed * SECONDS, FARTHEST) / STEP) + 1), from = Math.max(0, Mth.ceil((start - flown) / STEP)), gap = gap(level, places, from, end);
		if (free && gap < end && gap * STEP < speed * LATE) {
			start = flown + speed * SKIP;
			from = Mth.ceil(speed * SKIP / STEP);
			gap = gap(level, places, from, end);
		}
		for (int i = from; i < end; i++) {
			double radius = i < gap ? DONE : Mth.lerp(Math.min(1, (i - gap) * STEP / (speed * WINDOW)), WIDE, NARROW);
			level.getChunkSource().addTicketWithRadius(CLAIM, places[i], (int) Math.round(radius));
		}
	}

	/** The first place where a chunk is missing, there or beside it. */
	private static int gap(ServerLevel level, ChunkPos[] places, int from, int end) {
		for (int n = from; n < end; n++) {
			for (int k = -1; k <= 1; k++) for (int i = -1; i <= 1; i++) if (level.getChunkSource().getChunkNow(places[n].x + i, places[n].z + k) == null) return n;
		}
		return end;
	}

	private static boolean fast(ServerPlayer player) {
		return player.getVehicle() instanceof B2Entity a && Math.hypot(a.flight.vx, a.flight.vz) >= FAST;
	}

	/** The chunk that matters most to a player: the one in which he is, or in a fast aircraft one that he is about to reach. */
	public static ChunkPos ahead(ServerPlayer player, ChunkPos here) {
		if (!fast(player)) return here;
		Vec3 v = ((B2Entity) player.getVehicle()).velocity(), at = player.getVehicle().position();
		return new ChunkPos(Mth.floor(at.x + v.x * SOON) >> 4, Mth.floor(at.z + v.z * SOON) >> 4);
	}

	/** How many of the chunks that wait to be sent to a player are close to that place. */
	public static int urgent(ServerPlayer player, LongSet waiting) {
		if (waiting.isEmpty() || !fast(player)) return 0;
		ChunkPos place = ahead(player, player.chunkPosition());
		int n = 0;
		for (LongIterator i = waiting.iterator(); i.hasNext(); ) {
			long chunk = i.nextLong();
			if (Math.max(Math.abs(ChunkPos.getX(chunk) - place.x), Math.abs(ChunkPos.getZ(chunk) - place.z)) <= CLOSE) n++;
		}
		return n;
	}

	/** The highest ground in a chunk, or about how high it is going to be. */
	private static int height(ServerLevel level, int chunkX, int chunkZ) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
		if (chunk == null) return Land.rough(level, chunkX, chunkZ);
		int top = level.getMinY();
		for (int k = 1; k < 16; k += 4) for (int i = 1; i < 16; i += 4) top = Math.max(top, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, i, k) + 1);
		return top;
	}
}
