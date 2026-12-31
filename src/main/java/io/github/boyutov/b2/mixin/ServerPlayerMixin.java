package io.github.boyutov.b2.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.world.Land;
import net.minecraft.advancements.criterion.PlayerTrigger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The game looks around a player for many things, and waits for the land when it is still missing. The crew of a fast aircraft is far away by then. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	/** In every tick: water and fire. */
	@WrapWithCondition(method = "doTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;tick()V"))
	private boolean b2$above(Player player) {
		return b2$settled(player, 1);
	}

	/** Once a second: the biome and the building, for the advancements. Above missing land they have to do without. */
	@WrapWithCondition(method = "doTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/criterion/PlayerTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;)V"))
	private boolean b2$whereabouts(PlayerTrigger trigger, ServerPlayer player) {
		return b2$settled(player, 8);
	}

	@Unique
	private static boolean b2$settled(Player player, double beside) {
		return !(player.getVehicle() instanceof B2Entity) || !(player.level() instanceof ServerLevel level) || Land.below(level, player, beside);
	}
}
