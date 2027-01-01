package io.github.boyutov.b2.client.vulkan;

import io.github.boyutov.b2.client.render.Film;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Finds out whether the depth of the picture lies alone in its memory, without a stencil beside it. Only then the lens of the scenes can read it. */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.texture.VulkanImage", remap = false)
public abstract class DepthMixin {
	private static final int DEPTH = 2;

	@Inject(method = "createImageView(JIIIIII)J", at = @At("HEAD"), remap = false, require = 0)
	private static void b2$depth(long image, int type, int format, int parts, int layers, int level, int levels, CallbackInfoReturnable<Long> info) {
		if ((parts & DEPTH) != 0) Film.readable(parts == DEPTH);
	}
}
