package io.github.boyutov.b2.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.boyutov.b2.client.land.FarLand;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** New chunks do not come out of the mist in the world of the story, because there is land and no mist behind them. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@ModifyExpressionValue(method = "compileSections", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(D)I"))
	private int b2$atOnce(int milliseconds) {
		return FarLand.visible() ? 0 : milliseconds;
	}
}
