package io.github.boyutov.b2.world;

import io.github.boyutov.b2.entity.Distant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Who sees what from how far away. The game shows entities only as far as it shows the land, which is a few seconds of flight. Aircraft and what
 * they fire are seen and keep going up to the distance that each player has chosen in his own game.
 */
public final class Watch {
	/** What can be chosen, blocks. */
	public static final int LEAST = 512, MOST = 8192, USUAL = 4096;
	private static final Map<UUID, Integer> REACH = new HashMap<>();

	private Watch() {
	}

	public static void init() {
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> {
			// he may be back already
			if (server.getPlayerList().getPlayer(handler.getPlayer().getUUID()) == null) REACH.remove(handler.getPlayer().getUUID());
		}));
	}

	public static void clear() {
		REACH.clear();
	}

	/** The game of a player has named his distance. */
	public static void told(ServerPlayer player, int blocks) {
		int now = Mth.clamp(blocks, 0, MOST);
		Integer before = REACH.put(player.getUUID(), now);
		// otherwise the server looks again only when one of the two has moved
		if (before == null || before != now) player.level().getChunkSource().move(player);
	}

	/** How far a player sees aircraft, or 0 when his game has not said anything. */
	public static int reach(ServerPlayer player) {
		return REACH.getOrDefault(player.getUUID(), 0);
	}

	/** The longest of these distances in a world. */
	public static int farthest(ServerLevel level) {
		int most = 0;
		for (ServerPlayer p : level.players()) most = Math.max(most, reach(p));
		return most;
	}

	/** Whether a player has to know of something, with or without the land below it. Crews belong to their aircraft. */
	public static boolean follows(ServerPlayer player, Entity entity) {
		if (!(entity instanceof Distant) && !(entity.getVehicle() instanceof Distant)) return false;
		double far = Math.min(reach(player), entity instanceof Distant it ? it.farthest() : ((Distant) entity.getVehicle()).farthest());
		return flat(player, entity.position()) <= far * far && entity.broadcastToPlayer(player);
	}

	/** Whether anybody can see a place, or is at least that near to it. */
	public static boolean watched(ServerLevel level, Vec3 at, double near) {
		for (ServerPlayer p : level.players()) {
			double far = Math.max(near, reach(p));
			if (flat(p, at) <= far * far) return true;
		}
		return false;
	}

	private static double flat(ServerPlayer player, Vec3 at) {
		double dx = player.getX() - at.x, dz = player.getZ() - at.z;
		return dx * dx + dz * dz;
	}
}
