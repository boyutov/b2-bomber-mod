package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.story.Stage;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The story chooses its music itself. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
	@Shadow
	public abstract void stopPlaying();

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void b2$silence(CallbackInfo info) {
		if (!Stage.here()) return;
		stopPlaying();
		info.cancel();
	}
}
