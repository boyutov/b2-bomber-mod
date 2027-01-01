package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.story.Stage;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The night over the strait is dark blue and not black. */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void b2$night(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo info) {
		if (Stage.here()) state.skyColor = Stage.night(state.skyColor);
	}
}
