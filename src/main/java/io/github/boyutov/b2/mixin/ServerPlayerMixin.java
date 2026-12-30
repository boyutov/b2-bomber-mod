package io.github.boyutov.b2.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.world.Land;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In every tick the game looks for water and fire around a player. The crew of an aircraft above land that is still missing has none, and does not wait for it. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	@WrapWithCondition(method = "doTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;tick()V"))
	private boolean b2$above(Player player) {
		return !(player.getVehicle() instanceof B2Entity) || !(player.level() instanceof ServerLevel level) || Land.below(level, player);
	}
}
