package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.world.Land;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Now and then the game wants to send a cat, a patrol or a trader to a player, looks for a place beside him and waits until the land is there. They
 * come a little later when somebody flies faster than the land arrives.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	@Inject(method = "tickCustomSpawners", at = @At("HEAD"), cancellable = true)
	private void b2$visitors(boolean enemies, CallbackInfo info) {
		if (Land.outrun((ServerLevel) (Object) this)) info.cancel();
	}

	/** See {@link ServerChunkCacheMixin}: what has not been asked for never comes. */
	@ModifyVariable(method = "waitForEntities", at = @At("HEAD"), argsOnly = true)
	private int b2$little(int radius) {
		return Story.aloft((ServerLevel) (Object) this) ? 0 : radius;
	}
}
