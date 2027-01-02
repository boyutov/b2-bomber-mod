package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.world.Watch;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game takes an entity away from a player who is far from it, or while the chunk below it is still on its way to him. A fast aircraft gets
 * into both without its pilot having left it, and he would be thrown out of his seat. His own aircraft and its crew always stay, and those of the
 * others as far as he wants to see them.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedEntityMixin {
	@Shadow
	@Final
	Entity entity;

	@Shadow
	@Final
	ServerEntity serverEntity;

	/** People of the story change together with the picture, see {@link PersonEntity#tell}. */
	@Inject(method = "<init>", at = @At("TAIL"))
	private void b2$news(CallbackInfo ci) {
		if (entity instanceof PersonEntity p) p.news = serverEntity::sendChanges;
	}

	@ModifyVariable(method = "updatePlayer", at = @At("STORE"), ordinal = 0)
	private boolean b2$aboard(boolean seen, ServerPlayer player) {
		return seen || player.getVehicle() instanceof B2Entity aircraft && (entity == aircraft || entity.getVehicle() == aircraft) || Watch.follows(player, entity);
	}
}
