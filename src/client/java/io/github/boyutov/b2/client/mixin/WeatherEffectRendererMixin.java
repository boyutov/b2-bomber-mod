package io.github.boyutov.b2.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.boyutov.b2.client.fx.Rain;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Columns of rain stand still, and an aircraft would fly right through them. */
@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
	@ModifyReturnValue(method = "getPrecipitationAt", at = @At("RETURN"))
	private Biome.Precipitation b2$fast(Biome.Precipitation usual, Level level, BlockPos at) {
		return Rain.instead() || Rain.roofed(at) ? Biome.Precipitation.NONE : Rain.kind(usual);
	}
}
