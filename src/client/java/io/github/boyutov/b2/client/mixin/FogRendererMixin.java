package io.github.boyutov.b2.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.boyutov.b2.client.land.FarLand;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.client.story.Thunder;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The haze that hides the end of the loaded chunks moves to the end of the far land. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@ModifyReturnValue(method = "computeFogColor", at = @At("RETURN"))
	private Vector4f b2$night(Vector4f colour) {
		if (!Stage.here()) return colour;
		float flash = Thunder.light();
		return colour.set(Math.max(colour.x, 0.043F) + 0.15F * flash, Math.max(colour.y, 0.058F) + 0.17F * flash, Math.max(colour.z, 0.108F) + 0.25F * flash, colour.w);
	}

	@Inject(method = "setupFog", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
	private void b2$further(Camera camera, int chunks, DeltaTracker tracker, float darkness, ClientLevel level, CallbackInfoReturnable<Vector4f> info, @Local FogData fog) {
		if (!FarLand.visible()) return;
		// thick fog, as under water or with blindness, stays as it is
		if (fog.environmentalEnd >= 200) {
			float reach = FarLand.reach(), times = reach / 1024;
			fog.environmentalStart = fog.environmentalStart <= 0 ? fog.environmentalStart * FarLand.haze(1, times) : FarLand.haze(fog.environmentalStart, fog.environmentalStart * times);
			fog.environmentalEnd = FarLand.haze(fog.environmentalEnd, fog.environmentalEnd * times);
			fog.renderDistanceStart = FarLand.haze(fog.renderDistanceStart, reach * 0.8F);
			fog.renderDistanceEnd = FarLand.haze(fog.renderDistanceEnd, reach * 0.98F);
		}
		FarLand.sight(Math.min(fog.environmentalEnd, fog.renderDistanceEnd));
	}
}
