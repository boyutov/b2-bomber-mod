package io.github.boyutov.b2.client.vulkan;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.boyutov.b2.client.land.FarLand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** New chunks are there at once in the world of the story, also with VulkanMod, which draws them in its own way. */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.WorldRenderer", remap = false)
public abstract class ChunksMixin {
	@ModifyExpressionValue(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", remap = false), remap = false, require = 0)
	private float b2$atOnce(float seconds) {
		return FarLand.visible() ? 0 : seconds;
	}
}
