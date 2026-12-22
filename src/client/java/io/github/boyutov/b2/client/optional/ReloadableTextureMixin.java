package io.github.boyutov.b2.client.optional;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.client.render.SharpTextures;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The large textures of the aircraft get mipmaps and smooth filtering, otherwise they flicker in the distance. The game runs without it, too. */
@Mixin(ReloadableTexture.class)
public abstract class ReloadableTextureMixin extends AbstractTexture {
	@Shadow
	public abstract Identifier resourceId();

	@ModifyArg(method = "doLoad", index = 6, require = 0, at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/systems/GpuDevice;createTexture(Ljava/util/function/Supplier;ILcom/mojang/blaze3d/textures/TextureFormat;IIII)Lcom/mojang/blaze3d/textures/GpuTexture;"))
	private int b2$levels(int levels) {
		return SharpTextures.wanted(resourceId()) ? SharpTextures.LEVELS : levels;
	}

	@Inject(method = "doLoad", at = @At("RETURN"), require = 0)
	private void b2$mipmaps(NativeImage image, CallbackInfo info) {
		if (SharpTextures.wanted(resourceId())) SharpTextures.fill(texture, image);
	}

	@Inject(method = "apply", at = @At("TAIL"), require = 0)
	private void b2$smooth(TextureContents contents, CallbackInfo info) {
		if (SharpTextures.wanted(resourceId())) sampler = SharpTextures.sampler();
	}
}
