package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.story.land.StraitGenerator;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The story has a curtain of its own, and knows better when it may open. */
@Mixin(targets = "net.minecraft.client.multiplayer.LevelLoadTracker$WaitingForPlayerChunk")
public abstract class WaitingForPlayerChunkMixin {
	@Shadow
	@Final
	private ClientLevel level;

	@Inject(method = "isReady", at = @At("HEAD"), cancellable = true)
	private void b2$curtain(CallbackInfoReturnable<Boolean> ready) {
		if (StraitGenerator.of(level)) ready.setReturnValue(true);
	}
}
