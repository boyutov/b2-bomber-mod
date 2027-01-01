package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.Settings;
import io.github.boyutov.b2.client.mixin.PostChainAccessor;
import io.github.boyutov.b2.client.mixin.PostPassAccessor;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.client.story.Stage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/** What makes the picture of a scene look like a film: a lens that is sharp only at one distance, lights that glow, and colours that fit the hour. Only scenes get it, and no shader pack is needed. */
public final class Film {
	private static final Identifier CHAIN = B2Mod.id("film");
	private static final int SIZE = 5 * 4;
	private static final float[] now = new float[SIZE - 4];
	private static String last = "-";
	private static MappableRingBuffer buffer;
	/** With VulkanMod the depth of the picture can only be read after a change, and only when that change has found its place. */
	private static final boolean VULKAN = FabricLoader.getInstance().isModLoaded("vulkanmod");
	private static volatile boolean readable;
	private static boolean broken;
	private static long before;

	private Film() {
	}

	/** @param alone the depth of the picture has nothing beside it in its memory, so that a shader can read it */
	public static void readable(boolean alone) {
		readable = alone;
	}

	/** Brightness, contrast, colour, dark corners; colour of the shadows; colour of the lights; grain and glow. */
	private static float[] tone(String name) {
		return switch (name) {
			case "dawn" -> v(0.98F, 0.30F, 1.10F, 0.36F, 0.93F, 0.95F, 1.10F, 1.08F, 0.99F, 0.88F, 0.035F, 0.62F);
			case "warm" -> v(1.06F, 0.28F, 1.06F, 0.42F, 0.96F, 0.94F, 1.03F, 1.08F, 1.00F, 0.89F, 0.04F, 0.85F);
			case "cold" -> v(1.22F, 0.30F, 0.84F, 0.44F, 0.86F, 0.98F, 1.13F, 1.00F, 1.02F, 1.05F, 0.05F, 0.90F);
			case "alarm" -> v(0.94F, 0.38F, 0.95F, 0.50F, 1.05F, 0.90F, 0.92F, 1.12F, 0.96F, 0.88F, 0.06F, 0.55F);
			case "grey" -> v(1.20F, 0.24F, 0.58F, 0.44F, 0.92F, 0.98F, 1.08F, 0.98F, 1.00F, 1.02F, 0.05F, 0.50F);
			case "office" -> v(1.08F, 0.38F, 0.80F, 0.55F, 0.84F, 1.00F, 1.08F, 1.00F, 1.04F, 0.98F, 0.05F, 0.90F);
			case "lamp" -> v(1.24F, 0.24F, 1.08F, 0.34F, 0.98F, 0.95F, 1.00F, 1.07F, 1.00F, 0.90F, 0.04F, 0.75F);
			case "memory" -> v(0.96F, 0.06F, 0.72F, 0.52F, 1.12F, 1.03F, 0.90F, 1.10F, 1.01F, 0.84F, 0.07F, 0.95F);
			case "war" -> v(1.14F, 0.38F, 0.66F, 0.48F, 0.90F, 0.95F, 1.03F, 1.10F, 0.98F, 0.86F, 0.07F, 0.62F);
			case "fire" -> v(1.06F, 0.44F, 1.02F, 0.55F, 1.02F, 0.88F, 0.88F, 1.16F, 0.95F, 0.78F, 0.06F, 1.10F);
			default -> v(1.03F, 0.24F, 1.05F, 0.30F, 0.97F, 0.99F, 1.05F, 1.03F, 1.00F, 0.96F, 0.035F, 0.55F);
		};
	}

	private static float[] v(float... v) {
		return v;
	}

	/** After the world has been drawn and before anything lies on top of it. */
	public static void develop(Matrix4f projection, GraphicsResourceAllocator pool) {
		if (broken || !Settings.get().film || !Director.active() || !Stage.here() || Compat.shaders()) {
			last = "-";
			return;
		}
		try {
			Minecraft game = Minecraft.getInstance();
			PostChain chain = game.getShaderManager().getPostChain(CHAIN, LevelTargetBundle.MAIN_TARGETS);
			if (chain == null) {
				broken = true;
				B2Mod.LOG.warn("The film look is not available here");
				return;
			}
			if (buffer == null) buffer = new MappableRingBuffer(() -> "b2 film", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, size());
			GpuBuffer current = buffer.currentBuffer();
			write(current, projection);
			for (PostPass pass : ((PostChainAccessor) chain).b2$passes()) {
				PostPassAccessor p = (PostPassAccessor) pass;
				p.b2$uniforms().computeIfPresent("Film", (name, old) -> current);
				if (p.b2$inputs().stream().anyMatch(i -> i instanceof PostPass.TargetInput t && t.depthBuffer())) {
					List<PostPass.Input> inputs = new ArrayList<>(p.b2$inputs());
					inputs.replaceAll(i -> i instanceof PostPass.TargetInput t && t.depthBuffer() ? new Depth(t) : i);
					p.b2$inputs(inputs);
				}
			}
			chain.process(game.getMainRenderTarget(), pool);
			buffer.rotate();
		} catch (RuntimeException e) {
			broken = true;
			B2Mod.LOG.warn("The film look does not work here", e);
		}
	}

	/** The depth of the picture. With another renderer the view that the game hands out may belong to a depth that nobody has drawn into. */
	private static final class Depth implements PostPass.Input {
		private final PostPass.TargetInput game;
		private GpuTextureView view;

		private Depth(PostPass.TargetInput game) {
			this.game = game;
		}

		@Override
		public void addToPass(FramePass pass, Map<Identifier, ResourceHandle<RenderTarget>> targets) {
			game.addToPass(pass, targets);
		}

		@Override
		public GpuTextureView texture(Map<Identifier, ResourceHandle<RenderTarget>> targets) {
			RenderTarget target = targets.get(game.targetId()).get();
			GpuTexture real = target.getDepthTexture();
			GpuTextureView usual = target.getDepthTextureView();
			if (usual != null && (usual.texture() == real || VULKAN && !drawn(real))) return usual;
			if (view == null || view.texture() != real) {
				if (view != null) view.close();
				view = RenderSystem.getDevice().createTextureView(real);
			}
			return view;
		}

		@Override
		public String samplerName() {
			return game.samplerName();
		}

		@Override
		public boolean bilinear() {
			return game.bilinear();
		}
	}

	private static @Nullable Field waiting;

	/**
	 * VulkanMod notes on a texture that it has to be emptied before it is used the next time, and would do that now to the depth of the finished picture, as
	 * if it was a colour. @return whether the depth can be read
	 */
	private static boolean drawn(GpuTexture depth) {
		if (!readable) return false;
		try {
			if (waiting == null) {
				waiting = depth.getClass().getDeclaredField("needsClear");
				waiting.setAccessible(true);
			}
			waiting.setBoolean(depth, false);
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			B2Mod.LOG.warn("The depth of the picture cannot be read here", e);
			return readable = false;
		}
	}

	private static int size() {
		Std140SizeCalculator s = new Std140SizeCalculator();
		for (int i = 0; i < SIZE / 4; i++) s.putVec4();
		return s.get();
	}

	private static void write(GpuBuffer to, Matrix4f projection) {
		float[] tone = tone(Stage.tone());
		long time = System.nanoTime();
		float soon = last.equals("-") || Stage.veil(1) > 0.98F || Stage.tone().equals("memory") != last.equals("memory") ? 1 : 1 - (float) Math.exp(-(time - before) / 1e9 * 2.2);
		before = time;
		last = Stage.tone();
		for (int i = 0; i < tone.length; i++) now[i] = Mth.lerp(soon, now[i], tone[i]);
		// how the depth of a pixel becomes a distance; some renderers count it from 0 to 1, others from -1 to 1
		float a = projection.m22(), b = projection.m32(), near = -a + b / 0.05F;
		boolean half = near < -0.5F;
		float focus = Director.focus(), soft = VULKAN && !readable ? 0 : Director.soft();
		try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(to, false, true)) {
			Std140Builder s = Std140Builder.intoBuffer(view.data());
			s.putVec4(half ? b / 2 : b, half ? (a - 1) / 2 : a, focus, soft);
			s.putVec4(now[0], now[1], now[2], now[3]);
			s.putVec4(now[4], now[5], now[6], 1);
			s.putVec4(now[7], now[8], now[9], 1);
			s.putVec4(now[10], now[11], time / 41666666L % 977, Stage.tone().equals("ink") ? 1 : Stage.tone().equals("ink2") ? 2 : 0);
		}
	}
}
