package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import io.github.boyutov.b2.B2Mod;
import java.util.OptionalDouble;
import net.minecraft.resources.Identifier;

/** Smaller versions of a texture for the distance. */
public final class SharpTextures {
	public static final int LEVELS = 6;
	private static GpuSampler sampler;

	private SharpTextures() {
	}

	/** The aircraft. People are made of large pixels like everybody else in the game. */
	public static boolean wanted(Identifier id) {
		return id.getNamespace().equals(B2Mod.ID) && (id.getPath().startsWith("textures/entity/") && !id.getPath().startsWith("textures/entity/person/") || id.getPath().equals("textures/effect/puffs.png"));
	}

	public static GpuSampler sampler() {
		if (sampler == null) {
			GpuDevice device = RenderSystem.getDevice();
			sampler = device.createSampler(AddressMode.REPEAT, AddressMode.REPEAT, FilterMode.LINEAR, FilterMode.LINEAR, Math.min(8, Math.max(1, device.getMaxSupportedAnisotropy())), OptionalDouble.empty());
		}
		return sampler;
	}

	/** Computes and uploads the levels after the first one, as many as the texture was created with. */
	public static void fill(GpuTexture texture, NativeImage image) {
		if (texture == null || texture.getMipLevels() < 2) return;
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		NativeImage level = image;
		for (int i = 1; i < texture.getMipLevels(); i++) {
			NativeImage half = halve(level);
			if (level != image) level.close();
			level = half;
			encoder.writeToTexture(texture, level, i, 0, 0, 0, level.getWidth(), level.getHeight(), 0, 0);
		}
		if (level != image) level.close();
	}

	private static NativeImage halve(NativeImage a) {
		int w = Math.max(1, a.getWidth() / 2), h = Math.max(1, a.getHeight() / 2);
		NativeImage out = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = a.getPixel(2 * x, 2 * y), q = a.getPixel(2 * x + 1, 2 * y), r = a.getPixel(2 * x, 2 * y + 1), s = a.getPixel(2 * x + 1, 2 * y + 1), colour = 0;
				for (int shift = 0; shift < 32; shift += 8) {
					int sum = (p >>> shift & 255) + (q >>> shift & 255) + (r >>> shift & 255) + (s >>> shift & 255);
					colour |= (sum + 2) / 4 << shift;
				}
				out.setPixel(x, y, colour);
			}
		}
		return out;
	}
}
