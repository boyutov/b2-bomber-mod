package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.entity.ParachuteEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** A round canopy with orange and white panels, drawn from scratch. */
public final class ParachuteRenderer extends EntityRenderer<ParachuteEntity, ParachuteRenderer.State> {
	private static final Identifier CLOTH = B2Mod.id("textures/effect/cloth.png");
	private static final int GORES = 20, RINGS = 6;

	public static final class State extends EntityRenderState {
		float canopy, yaw, sway;
	}

	public ParachuteRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(ParachuteEntity entity) {
		return entity.getBoundingBox().inflate(5, 10, 5);
	}

	@Override
	protected int getSkyLightLevel(ParachuteEntity e, BlockPos at) {
		return B2Renderer.sky(e, at, super.getSkyLightLevel(e, at));
	}

	@Override
	public void extractRenderState(ParachuteEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.canopy = Mth.lerp(partial, e.canopyOld, e.canopy);
		s.yaw = e.getYRot(partial);
		// the full canopy swings slowly, the folded one flutters
		s.sway = Mth.sin((e.tickCount + partial) * 0.07F) * 6 * s.canopy + Mth.sin((e.tickCount + partial) * 1.3F) * 3 * (1 - s.canopy);
	}

	@Override
	public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.canopy < 0.02F) return;
		stack.pushPose();
		stack.translate(0, 1.3, 0);
		stack.mulPose(Axis.YP.rotationDegrees(-s.yaw));
		stack.mulPose(Axis.ZP.rotationDegrees(s.sway));
		stack.mulPose(Axis.XP.rotationDegrees(-7));
		float open = s.canopy;
		dome(stack, out, 0.5F + 3.6F * open, 7.2F - 1.2F * open, 1.4F + 1.2F * open, 0.22F, s.lightCoords);
		stack.popPose();
	}

	/** A dome of coloured cloth over the origin, with its lines. @param height of its edge, @param rise from the edge to the top, @param hands half of the distance between the two bundles of lines */
	static void dome(PoseStack stack, SubmitNodeCollector out, float radius, float height, float rise, float hands, int light) {
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutNoCull(CLOTH), (pose, buffer) -> {
			for (int g = 0; g < GORES; g++) {
				int colour = g % 2 == 0 ? 0xFFF26A1B : 0xFFF3EFE6;
				for (int r = 0; r < RINGS; r++) {
					point(pose, buffer, g, r, radius, height, rise, colour, light);
					point(pose, buffer, g, r + 1, radius, height, rise, colour, light);
					point(pose, buffer, g + 1, r + 1, radius, height, rise, colour, light);
					point(pose, buffer, g + 1, r, radius, height, rise, colour, light);
				}
				// suspension lines
				float a = Mth.TWO_PI * g / GORES, x = Mth.cos(a) * radius, z = Mth.sin(a) * radius, w = 0.018F, sx = (g < GORES / 2 ? 1 : -1) * hands;
				line(pose, buffer, x, height, z, sx, 0, w, light);
			}
		});
	}

	private static void point(PoseStack.Pose pose, VertexConsumer out, int gore, int ring, float radius, float height, float rise, int colour, int light) {
		float a = Mth.TWO_PI * gore / GORES, t = ring / (float) RINGS * Mth.HALF_PI, bulge = 1 + 0.03F * Mth.sin(a * GORES);
		float c = Mth.cos(t) * bulge, y = Mth.sin(t);
		out.addVertex(pose, Mth.cos(a) * radius * c, height + rise * y, Mth.sin(a) * radius * c).setColor(colour).setUv((gore % 4) / 4F, ring / (float) RINGS).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
				.setNormal(pose, Mth.cos(a) * c, 0.35F + y, Mth.sin(a) * c);
	}

	private static void line(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float x1, float z1, float w, int light) {
		float[][] p = {{x - w, y, z}, {x + w, y, z}, {x1 + w, 0, z1}, {x1 - w, 0, z1}};
		for (float[] v : p) out.addVertex(pose, v[0], v[1], v[2]).setColor(0xFFD8D4C8).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
	}
}
