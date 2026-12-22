package io.github.boyutov.b2.client.fx;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.particle.v1.ParticleRendererRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.ParticleGroupRenderState;
import net.minecraft.client.renderer.state.QuadParticleRenderState;

/**
 * Draws smoke and fire from the farthest puff to the nearest one. The game draws particles in the order of their birth, and as every
 * particle also hides what lies behind it, the soft edge of a near puff would cut a hole into the smoke behind it.
 */
public final class PuffGroup extends ParticleGroup<Puff> {
	public static final ParticleRenderType TYPE = new ParticleRenderType("b2:puffs");
	private static final Comparator<Puff> FARTHEST_FIRST = (a, b) -> Float.compare(b.depth, a.depth);

	private final QuadParticleRenderState state = new QuadParticleRenderState();
	private final List<Puff> seen = new ArrayList<>();

	private PuffGroup(ParticleEngine engine) {
		super(engine);
	}

	public static void init() {
		ParticleRendererRegistry.register(TYPE, PuffGroup::new);
		ParticleRendererRegistry.registerOrdering(ParticleRenderType.SINGLE_QUADS, TYPE);
	}

	@Override
	public ParticleGroupRenderState extractRenderState(Frustum frustum, Camera camera, float partial) {
		seen.clear();
		for (Puff puff : particles) if (puff.prepare(frustum, camera, partial)) seen.add(puff);
		seen.sort(FARTHEST_FIRST);
		for (Puff puff : seen) puff.extract(state, camera, partial);
		return state;
	}
}
