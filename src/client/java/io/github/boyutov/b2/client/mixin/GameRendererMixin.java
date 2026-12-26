package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.CameraRig;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.hud.Hud;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom of the targeting camera; no hand in the picture while flying. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void b2$zoom(Camera camera, float partial, boolean useFovSetting, CallbackInfoReturnable<Float> info) {
		if (!useFovSetting) return;
		if (Sight.active()) info.setReturnValue(Sight.zoom());
		else if (Hud.aircraft() != null) info.setReturnValue(info.getReturnValue() + CameraRig.widen(Hud.aircraft(), partial));
		Hud.setFov(info.getReturnValue());
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void b2$handsOnTheStick(float partial, boolean sleeping, Matrix4f projection, CallbackInfo info) {
		if (Hud.aircraft() != null) info.cancel();
	}
}
