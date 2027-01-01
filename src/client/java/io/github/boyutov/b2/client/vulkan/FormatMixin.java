package io.github.boyutov.b2.client.vulkan;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** VulkanMod prefers a depth of 24 bits that shares its memory with a stencil, which nobody uses. One of 32 bits is just as quick, more exact, and can be read by the lens of the scenes. */
@Pseudo
@Mixin(targets = "net.vulkanmod.vulkan.device.DeviceManager", remap = false)
public abstract class FormatMixin {
	@ModifyVariable(method = "findDepthFormat(Z)I", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
	private static boolean b2$wholeDepth(boolean small) {
		return false;
	}
}
