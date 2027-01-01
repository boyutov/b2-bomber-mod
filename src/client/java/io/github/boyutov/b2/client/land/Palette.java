package io.github.boyutov.b2.client.land;

import io.github.boyutov.b2.client.mixin.SpriteContentsAccessor;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** The colours of the blocks from far away: the average of their textures, in the colour of the biome. One object belongs to one thread. */
final class Palette {
	/** A face of a block: light that has always the same colour, and light that takes the colour of the biome. */
	private record Face(float red, float green, float blue, float tintedRed, float tintedGreen, float tintedBlue, int tint) {
	}

	private record Look(Face top, Face side) {
	}

	private static final Map<BlockState, Look> LOOKS = new ConcurrentHashMap<>();
	private static final Map<TextureAtlasSprite, float[]> SPRITES = new ConcurrentHashMap<>();
	private static final Face STRANGE = new Face(0.2F, 0.2F, 0.2F, 0, 0, 0, -1);
	/** How many times the textures have changed. */
	private static volatile int changes;

	private final Long2LongOpenHashMap known = new Long2LongOpenHashMap();
	private final Map<Biome, Integer> biomes = new IdentityHashMap<>();
	private final Surroundings surroundings = new Surroundings();
	private int seen = -1;
	/** The last answer: neighbours are often alike. */
	private BlockState lastState;
	private Biome lastBiome;
	private long lastColors;

	/** After a change of the textures everything is measured again. */
	static void forget() {
		LOOKS.clear();
		SPRITES.clear();
		changes++;
	}

	/** Tells apart the colours before and after a change of the textures. */
	static int paint() { return changes; }

	/** Colour of the top in the upper half, of the sides in the lower half. */
	long colors(BlockState state, Biome biome) {
		if (seen != changes) {
			seen = changes;
			known.clear();
			biomes.clear();
			lastState = null;
		}
		if (state == lastState && biome == lastBiome) return lastColors;
		long key = (long) Block.getId(state) << 16 | (biome == null ? 0 : biomes.computeIfAbsent(biome, b -> biomes.size() + 1));
		long value = known.get(key);
		if (value == 0) {
			Look look = LOOKS.computeIfAbsent(state, Palette::look);
			surroundings.biome = biome;
			int top = color(look.top, state);
			// a wall of a wide cell stands for many small steps, and each of them has its own top
			value = (long) top << 32 | Tint.mix(color(look.side, state), top, 0.35F) & 0xFFFFFFFFL | 1L << 63;
			known.put(key, value);
		}
		lastState = state;
		lastBiome = biome;
		lastColors = value;
		return value;
	}

	/** Colour of a wall of plain stone. */
	int rock() { return side(colors(Blocks.STONE.defaultBlockState(), null)); }

	static int top(long colors) { return (int) (colors >> 32) & 0xFFFFFF; }

	static int side(long colors) { return (int) colors & 0xFFFFFF; }

	private int color(Face face, BlockState state) {
		if (face.tint < 0) return Tint.color(face.red, face.green, face.blue);
		int tint = state.getFluidState().is(Fluids.WATER) && state.is(Blocks.WATER) ? surroundings.biome.getWaterColor() : Minecraft.getInstance().getBlockColors().getColor(state, surroundings, BlockPos.ZERO, face.tint);
		return Tint.color(face.red + face.tintedRed * Tint.light(tint, 16), face.green + face.tintedGreen * Tint.light(tint, 8), face.blue + face.tintedBlue * Tint.light(tint, 0));
	}

	private static Look look(BlockState state) {
		try {
			if (state.is(Blocks.WATER)) return water();
			BlockStateModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
			List<BlockModelPart> parts = model.collectParts(RandomSource.create(42));
			// through the leaves one looks into the dark inside of the tree
			float dark = state.getBlock() instanceof LeavesBlock ? 0.62F : 1;
			Face top = face(parts, Direction.UP, model, dark), side = face(parts, Direction.NORTH, model, dark);
			return new Look(top, side);
		} catch (RuntimeException e) {
			return new Look(STRANGE, STRANGE);
		}
	}

	/** One looks through water into the dark, so it is much darker than its texture. */
	private static Look water() {
		float[] s = sprite(Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(Blocks.WATER.defaultBlockState()));
		Face face = new Face(0.003F, 0.005F, 0.007F, s[0] * 0.52F, s[1] * 0.52F, s[2] * 0.52F, 0);
		return new Look(face, face);
	}

	private static Face face(List<BlockModelPart> parts, Direction direction, BlockStateModel model, float dark) {
		float[] sum = new float[6];
		int tint = -1;
		boolean found = false;
		for (BlockModelPart part : parts) {
			for (int pass = 0; pass < 2; pass++) {
				for (BakedQuad quad : part.getQuads(pass == 0 ? direction : null)) {
					if (quad.direction() != direction) continue;
					float[] s = sprite(quad.sprite());
					float share = found ? s[3] : 1;
					for (int i = 0; i < 6; i++) sum[i] *= 1 - share;
					int shift = quad.isTinted() ? 3 : 0;
					for (int i = 0; i < 3; i++) sum[shift + i] += s[i] * share * dark;
					if (quad.isTinted()) tint = quad.tintIndex();
					found = true;
				}
			}
		}
		if (!found) {
			float[] s = sprite(model.particleIcon());
			return new Face(s[0] * dark, s[1] * dark, s[2] * dark, 0, 0, 0, -1);
		}
		return new Face(sum[0], sum[1], sum[2], sum[3], sum[4], sum[5], tint);
	}

	/** Average light of the filled part of a texture and the size of this part. */
	private static float[] sprite(TextureAtlasSprite sprite) {
		return SPRITES.computeIfAbsent(sprite, s -> {
			SpriteContents contents = s.contents();
			double red = 0, green = 0, blue = 0, weight = 0;
			int width = contents.width(), height = contents.height();
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					int pixel = ((SpriteContentsAccessor) contents).b2$pixels().getPixel(x, y);
					float alpha = ARGB.alpha(pixel) / 255F;
					red += Tint.light(pixel, 16) * alpha;
					green += Tint.light(pixel, 8) * alpha;
					blue += Tint.light(pixel, 0) * alpha;
					weight += alpha;
				}
			}
			if (weight == 0) return new float[] {0.2F, 0.2F, 0.2F, 0};
			return new float[] {(float) (red / weight), (float) (green / weight), (float) (blue / weight), (float) (weight / (width * height))};
		});
	}

	/** Just enough of a world to ask for the colour of a block in a biome. */
	private static final class Surroundings implements BlockAndTintGetter {
		private Biome biome;

		@Override
		public float getShade(Direction direction, boolean shade) { return 1; }

		@Override
		public LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) { return resolver.getColor(biome, pos.getX(), pos.getZ()); }

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) { return null; }

		@Override
		public BlockState getBlockState(BlockPos pos) { return Blocks.AIR.defaultBlockState(); }

		@Override
		public FluidState getFluidState(BlockPos pos) { return Fluids.EMPTY.defaultFluidState(); }

		@Override
		public int getHeight() { return 384; }

		@Override
		public int getMinY() { return -64; }
	}
}
