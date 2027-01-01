package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Compat;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * The haze hides the end of the loaded land, and with it every aircraft that is farther away. So aircraft are drawn like all entities of the
 * game but with only half of the haze. Shader packs bring a haze of their own.
 */
public final class Haze {
	private static final Identifier SHADER = B2Mod.id("core/aircraft");
	private static final RenderPipeline SOLID = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
			.withLocation(B2Mod.id("pipeline/aircraft")).withFragmentShader(SHADER).withSampler("Sampler1").build());
	/** For what already has the light and shade of blocks in its colours. */
	private static final RenderPipeline FLAT = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
			.withLocation(B2Mod.id("pipeline/outpost")).withFragmentShader(SHADER).withShaderDefine("NO_CARDINAL_LIGHTING").withSampler("Sampler1").build());
	private static final RenderPipeline CUTOUT = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
			.withLocation(B2Mod.id("pipeline/aircraft_cutout")).withFragmentShader(SHADER).withShaderDefine("ALPHA_CUTOUT", 0.1F).withShaderDefine("PER_FACE_LIGHTING").withSampler("Sampler1").withCull(false).build());
	/** For people: their light is already in the colours, and hair has holes. */
	private static final RenderPipeline ACTOR = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
			.withLocation(B2Mod.id("pipeline/actor")).withFragmentShader(SHADER).withShaderDefine("ALPHA_CUTOUT", 0.1F).withShaderDefine("NO_CARDINAL_LIGHTING").withSampler("Sampler1").withCull(false).build());
	private static final RenderPipeline GLOW = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(B2Mod.id("pipeline/aircraft_glow")).withVertexShader("core/entity").withFragmentShader(SHADER)
			.withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING").withSampler("Sampler0")
			.withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).withVertexFormat(DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS).build());
	/** Glass: what is behind it keeps its own distance from the camera. */
	private static final RenderPipeline GLASS = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
			.withLocation(B2Mod.id("pipeline/aircraft_glass")).withFragmentShader(SHADER).withShaderDefine("ALPHA_CUTOUT", 0.02F).withShaderDefine("PER_FACE_LIGHTING").withSampler("Sampler1")
			.withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(false).build());
	private static final RenderPipeline LINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_EMISSIVE_SNIPPET)
			.withLocation(B2Mod.id("pipeline/trail")).withFragmentShader(SHADER).withShaderDefine("PER_FACE_LIGHTING").withSampler("Sampler1")
			.withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(false).build());
	/** For smoke and fire. */
	private static final RenderPipeline PUFF = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.PARTICLE_SNIPPET)
			.withLocation(B2Mod.id("pipeline/puff")).withFragmentShader(B2Mod.id("core/puff")).withBlend(BlendFunction.TRANSLUCENT).build());

	private static final Function<Identifier, RenderType> SOLIDS = Util.memoize(texture -> RenderType.create("b2_aircraft",
			RenderSetup.builder(SOLID).withTexture("Sampler0", texture).useLightmap().useOverlay().affectsCrumbling().setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE).createRenderSetup()));
	private static final Function<Identifier, RenderType> FLATS = Util.memoize(texture -> RenderType.create("b2_outpost",
			RenderSetup.builder(FLAT).withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup()));
	private static final Function<Identifier, RenderType> CUTOUTS = Util.memoize(texture -> RenderType.create("b2_aircraft_cutout",
			RenderSetup.builder(CUTOUT).withTexture("Sampler0", texture).useLightmap().useOverlay().affectsCrumbling().setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE).createRenderSetup()));
	private static final Function<Identifier, RenderType> ACTORS = Util.memoize(texture -> RenderType.create("b2_actor",
			RenderSetup.builder(ACTOR).withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup()));
	private static final Function<Identifier, RenderType> GLOWS = Util.memoize(texture -> RenderType.create("b2_aircraft_glow",
			RenderSetup.builder(GLOW).withTexture("Sampler0", texture).sortOnUpload().createRenderSetup()));
	private static final Function<Identifier, RenderType> PANES = Util.memoize(texture -> RenderType.create("b2_aircraft_glass",
			RenderSetup.builder(GLASS).withTexture("Sampler0", texture).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
	private static final Function<Identifier, RenderType> LINES = Util.memoize(texture -> RenderType.create("b2_trail",
			RenderSetup.builder(LINE).withTexture("Sampler0", texture).useOverlay().sortOnUpload().createRenderSetup()));

	private Haze() {
	}

	/** The pipelines have to be known before the game compiles its shaders. */
	public static void init() {
	}

	public static RenderType solid(Identifier texture) {
		return Compat.shaders() ? RenderTypes.entitySolid(texture) : SOLIDS.apply(texture);
	}

	public static RenderType flat(Identifier texture) {
		return Compat.shaders() ? RenderTypes.entitySolid(texture) : FLATS.apply(texture);
	}

	public static RenderType cutout(Identifier texture) {
		return Compat.shaders() ? RenderTypes.entityCutoutNoCull(texture) : CUTOUTS.apply(texture);
	}

	public static RenderType actor(Identifier texture) {
		return Compat.shaders() ? RenderTypes.entityCutoutNoCull(texture) : ACTORS.apply(texture);
	}

	public static RenderType glass(Identifier texture) {
		return Compat.shaders() ? RenderTypes.entityTranslucent(texture) : PANES.apply(texture);
	}

	public static RenderType glow(Identifier texture) {
		return Compat.shaders() ? RenderTypes.eyes(texture) : GLOWS.apply(texture);
	}

	public static RenderType trail(Identifier texture) {
		return Compat.shaders() ? RenderTypes.entityTranslucentEmissive(texture) : LINES.apply(texture);
	}

	public static RenderPipeline puff() {
		return Compat.shaders() ? RenderPipelines.TRANSLUCENT_PARTICLE : PUFF;
	}
}
