package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.story.Stage;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Words have to be understood in the middle of a battle, too: as long as somebody speaks, engines, explosions and music are quieter. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	@Inject(method = "calculateVolume(FLnet/minecraft/sounds/SoundSource;)F", at = @At("RETURN"), cancellable = true)
	private void b2$stepBack(float volume, SoundSource source, CallbackInfoReturnable<Float> info) {
		// what a place sounds like is quiet anyway, and it must not come and go with every word
		if (source != SoundSource.VOICE && Stage.others() < 1) info.setReturnValue(info.getReturnValueF() * (source == SoundSource.AMBIENT ? 0.45F + 0.55F * Stage.others() : Stage.others()));
	}
}
