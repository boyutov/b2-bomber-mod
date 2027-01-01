package io.github.boyutov.b2.client.optional;

import io.github.boyutov.b2.client.story.Stage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Jade tells the name of every wall that somebody looks at. In the story nobody should be reading that. */
@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
abstract class JadeMixin {
	@Inject(method = "shouldShow", at = @At("HEAD"), cancellable = true, remap = false)
	private static void b2$quiet(CallbackInfoReturnable<Boolean> info) {
		if (Stage.here()) info.setReturnValue(false);
	}
}
