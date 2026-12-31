package io.github.boyutov.b2.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.SukhoiEntity;
import io.github.boyutov.b2.net.FleetPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
 * Every pilot is told where his own ones are.
 *
 * @param id    of the aircraft
 * @param kind  0 the bomber, 1 the BK-52, 2 the Su-57
 * @param owner who has flown it last, or has put it there
 */
public record Parked(UUID id, BlockPos at, int kind, Optional<UUID> owner) {
	public static final Codec<Parked> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Parked::id),
			BlockPos.CODEC.fieldOf("at").forGetter(Parked::at),
			Codec.INT.optionalFieldOf("kind", 0).forGetter(Parked::kind),
			UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(Parked::owner)).apply(instance, Parked::new));
	/** So many are kept at most, the nearest ones. */
	private static final int MOST = 24;
	/** What every pilot was told last. */
	private static final Map<UUID, List<FleetPayload.Craft>> TOLD = new HashMap<>();

	public static void init() {
		// it may be put away before the next look at the list
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity.getRemovalReason() != Entity.RemovalReason.UNLOADED_TO_CHUNK || !(entity instanceof B2Entity a) || !a.waits()) return;
			List<Parked> all = new ArrayList<>(level.getAttachedOrElse(B2Registry.PARKED, List.of()));
			all.removeIf(p -> p.id.equals(a.getUUID()));
			all.add(of(a));
			change(level, all);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> TOLD.remove(handler.getPlayer().getUUID()));
	}

	public static void clear() {
		TOLD.clear();
	}

	private static Parked of(B2Entity a) {
		return new Parked(a.getUUID(), a.blockPosition(), a instanceof SukhoiEntity ? 2 : a instanceof JetEntity ? 1 : 0, Optional.ofNullable(a.owner()));
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) return;
		for (ServerLevel level : server.getAllLevels()) {
			List<Parked> all = look(level);
			keep(level, all);
			for (ServerPlayer p : level.players()) tell(p, all);
		}
	}

	/** Names the places of his own aircraft to a pilot when they have changed. */
	private static void tell(ServerPlayer player, List<Parked> all) {
		List<FleetPayload.Craft> own = new ArrayList<>();
		// those that nobody has flown yet since the world was made by an older version belong to the one whose world it is
		boolean host = player.level().getServer().isSingleplayerOwner(player.nameAndId());
		for (Parked p : all) if ((p.owner.isPresent() ? p.owner.get().equals(player.getUUID()) : host) && own.size() < FleetPayload.LIMIT) own.add(new FleetPayload.Craft(p.kind, p.at));
		if (own.equals(TOLD.getOrDefault(player.getUUID(), List.of())) || !ServerPlayNetworking.canSend(player, FleetPayload.TYPE)) return;
		TOLD.put(player.getUUID(), own);
		ServerPlayNetworking.send(player, new FleetPayload(own));
	}

	/** Brings the list up to date. */
	private static List<Parked> look(ServerLevel level) {
		List<Parked> before = level.getAttachedOrElse(B2Registry.PARKED, List.of()), now = new ArrayList<>();
		for (Entity e : level.getAllEntities()) if (e instanceof B2Entity a && a.waits()) now.add(of(a));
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
