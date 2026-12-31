package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.client.mixin.SpriteContentsAccessor;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** The colours of blocks from far away: the average of their textures. */
final class Shades {
	private static final Map<TextureAtlasSprite, Integer> KNOWN = new ConcurrentHashMap<>();
	private static final int GREY = 0x8A8A8A;

	private Shades() {
	}

	/** After a change of the resource packs. */
	static void forget() {
		KNOWN.clear();
	}

	/** @param tint colour of the grass, for blocks that take it on, or -1 */
	static int of(BlockState state, Direction face, int tint) {
		try {
			BlockStateModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
			for (BlockModelPart part : model.collectParts(RandomSource.create(42))) {
				for (int pass = 0; pass < 2; pass++) {
					for (BakedQuad quad : part.getQuads(pass == 0 ? face : null)) {
						if (quad.direction() != face) continue;
						int colour = average(quad.sprite());
						return quad.isTinted() && tint != -1 ? mix(colour, tint, 1) : colour;
					}
				}
			}
			return average(model.particleIcon());
		} catch (RuntimeException e) {
			return GREY;
		}
	}

	/** Mixed as light and not as numbers, and without the empty parts. */
	private static int average(TextureAtlasSprite sprite) {
		return KNOWN.computeIfAbsent(sprite, s -> {
			NativeImage image = ((SpriteContentsAccessor) s.contents()).b2$pixels();
			double red = 0, green = 0, blue = 0, weight = 0;
			for (int y = 0; y < s.contents().height(); y++) {
				for (int x = 0; x < s.contents().width(); x++) {
					int p = image.getPixel(x, y);
					double a = ARGB.alpha(p) / 255.0;
					red += light(p >> 16) * a;
					green += light(p >> 8) * a;
					blue += light(p) * a;
					weight += a;
				}
			}
			return weight == 0 ? GREY : number(red / weight) << 16 | number(green / weight) << 8 | number(blue / weight);
		});
	}

	private static double light(int number) {
		return Math.pow((number & 0xFF) / 255.0, 2.2);
	}

	private static int number(double light) {
		return (int) Math.round(Math.pow(light, 1 / 2.2) * 255);
	}

	/** One colour in the light of another one. @param k how bright it is */
	static int mix(int colour, int tint, float k) {
		int out = 0;
		for (int shift = 0; shift <= 16; shift += 8) out |= Math.min(255, (int) ((colour >> shift & 0xFF) * (tint >> shift & 0xFF) / 255F * k)) << shift;
		return out;
	}
}
