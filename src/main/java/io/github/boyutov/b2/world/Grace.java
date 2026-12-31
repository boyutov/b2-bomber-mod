package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Registry;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;

/**
 * Whoever dies in a crash may come back right beside it, because his bed stands near the runway. What still goes off and burns there must not kill
 * him once more.
 */
public final class Grace {
	/** Ticks after coming back for which explosions and fire do no harm. */
	private static final int LASTS = 20 * 5;
	/** Those who died in a crash or beside it and have not come back yet, and the tick until which those are safe who have. */
	private static final Set<UUID> FELL = new HashSet<>();
	private static final Map<UUID, Integer> SAFE = new HashMap<>();

	private Grace() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer p && (source.is(B2Registry.CRASH) || source.is(DamageTypeTags.IS_EXPLOSION) && Blasts.wreck(p.level(), p.position()))) FELL.add(p.getUUID());
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((before, now, alive) -> {
			if (FELL.remove(now.getUUID()) && !alive) SAFE.put(now.getUUID(), now.level().getServer().getTickCount() + LASTS);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer p) || !spared(p, source));
	}

	public static void clear() {
		FELL.clear();
		SAFE.clear();
	}

	private static boolean spared(ServerPlayer player, DamageSource source) {
		Integer until = SAFE.get(player.getUUID());
		if (until == null) return false;
		if (player.level().getServer().getTickCount() > until) {
			SAFE.remove(player.getUUID());
			return false;
		}
		boolean fire = source.is(DamageTypeTags.IS_FIRE);
		if (fire) player.clearFire();
		return fire || source.is(DamageTypeTags.IS_EXPLOSION);
	}
}
