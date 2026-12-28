package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.Head;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While flying the mouse moves the aircraft or the head of the pilot: that of a player cannot look further than straight up. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void b2$fly(double x, double y, CallbackInfo info) {
		if ((Object) this instanceof LocalPlayer player && Head.mouse(player, x, y)) info.cancel();
	}
}
