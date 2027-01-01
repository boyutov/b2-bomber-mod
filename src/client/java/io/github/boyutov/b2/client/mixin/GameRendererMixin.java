package io.github.boyutov.b2.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.Head;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.client.story.Album;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.client.land.FarLand;
import io.github.boyutov.b2.client.render.Film;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom of the targeting camera; no hand in the picture while flying; a view that does not end before the distant aircraft. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Shadow
	@Final
	private CrossFrameResourcePool resourcePool;

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void b2$zoom(Camera camera, float partial, boolean useFovSetting, CallbackInfoReturnable<Float> info) {
		if (!useFovSetting) return;
		if (Director.active()) info.setReturnValue(Director.fov());
		else if (Sight.active()) info.setReturnValue(Sight.zoom());
		else if (Hud.aircraft() != null) info.setReturnValue(Head.view(info.getReturnValue(), Hud.aircraft(), partial));
		Hud.setFov(info.getReturnValue());
	}

	@ModifyReturnValue(method = "getDepthFar", at = @At("RETURN"))
	private float b2$further(float far) {
		return FarLand.visible() ? Math.max(Far.plane(far), FarLand.reach() * 1.5F + 512) : Far.plane(far);
	}

	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(F)Lorg/joml/Matrix4f;"))
	private float b2$view(float degrees) {
		FarLand.view(degrees);
		return degrees;
	}

	/** The world is there, and nothing lies in front of it yet. */
	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", ordinal = 2, shift = At.Shift.AFTER))
	private void b2$develop(DeltaTracker time, CallbackInfo info, @Local(ordinal = 0) Matrix4f projection) {
		Film.develop(projection, resourcePool);
		Album.drawn();
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void b2$handsOnTheStick(float partial, boolean sleeping, Matrix4f projection, CallbackInfo info) {
		if (Hud.aircraft() != null || Stage.scene() || Director.active()) info.cancel();
	}
}
