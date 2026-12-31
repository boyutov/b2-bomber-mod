package io.github.boyutov.b2.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.Head;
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

/** Zoom of the targeting camera; no hand in the picture while flying; a view that does not end before the distant aircraft. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void b2$zoom(Camera camera, float partial, boolean useFovSetting, CallbackInfoReturnable<Float> info) {
		if (!useFovSetting) return;
		if (Sight.active()) info.setReturnValue(Sight.zoom());
		else if (Hud.aircraft() != null) info.setReturnValue(Head.view(info.getReturnValue(), Hud.aircraft(), partial));
		Hud.setFov(info.getReturnValue());
	}

	@ModifyReturnValue(method = "getDepthFar", at = @At("RETURN"))
	private float b2$further(float far) {
		return Far.plane(far);
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void b2$handsOnTheStick(float partial, boolean sleeping, Matrix4f projection, CallbackInfo info) {
		if (Hud.aircraft() != null) info.cancel();
	}
}
