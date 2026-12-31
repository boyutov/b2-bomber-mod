package io.github.boyutov.b2.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

/**
 * Aircraft that stand somewhere. The game puts them away together with their chunk as soon as nobody is near, and every airfield would look
 * deserted from the sky. So the world remembers where they are, and the one chunk below each of them stays as long as somebody sees that far.
 *
 * @param id of the aircraft
 */
public record Parked(UUID id, BlockPos at) {
	public static final Codec<Parked> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Parked::id),
			BlockPos.CODEC.fieldOf("at").forGetter(Parked::at)).apply(instance, Parked::new));
	/** So many are kept at most, the nearest ones. */
	private static final int MOST = 24;

	public static void init() {
		// it may be put away before the next look at the list
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK || !(entity instanceof B2Entity a) || !a.waits()) return;
			List<Parked> all = new ArrayList<>(level.getAttachedOrElse(B2Registry.PARKED, List.of()));
			all.removeIf(p -> p.id.equals(a.getUUID()));
			all.add(new Parked(a.getUUID(), a.blockPosition()));
			change(level, all);
		});
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 == 0) for (ServerLevel level : server.getAllLevels()) keep(level, look(level));
	}

	/** Brings the list up to date. */
	private static List<Parked> look(ServerLevel level) {
		List<Parked> before = level.getAttachedOrElse(B2Registry.PARKED, List.of()), now = new ArrayList<>();
		for (Entity e : level.getAllEntities()) if (e instanceof B2Entity a && a.waits()) now.add(new Parked(a.getUUID(), a.blockPosition()));
		// one that is not there although its chunk is has been taken away or has flown off
		for (Parked p : before) if (level.getEntity(p.id) == null && !level.areEntitiesLoaded(ChunkPos.asLong(p.at))) now.add(p);
		change(level, now);
		return now;
	}

	private static void change(ServerLevel level, List<Parked> now) {
		now.sort(Comparator.comparing(Parked::id));
		if (!now.equals(level.getAttachedOrElse(B2Registry.PARKED, List.of()))) level.setAttached(B2Registry.PARKED, List.copyOf(now));
	}

	private static void keep(ServerLevel level, List<Parked> all) {
		if (all.isEmpty() || Watch.farthest(level) == 0) return;
		List<Parked> seen = new ArrayList<>(all);
		seen.removeIf(p -> !Watch.watched(level, p.at.getCenter(), 0));
		if (seen.size() > MOST) seen.sort(Comparator.comparingDouble(p -> p.nearest(level)));
		for (int i = 0; i < Math.min(MOST, seen.size()); i++) Land.keep(level, new ChunkPos(seen.get(i).at));
	}

	/** Distance to the nearest player, squared. */
	private double nearest(ServerLevel level) {
		double least = Double.MAX_VALUE;
		for (ServerPlayer p : level.players()) least = Math.min(least, p.distanceToSqr(at.getCenter()));
		return least;
	}
}
