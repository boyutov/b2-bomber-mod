package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.client.model.JetModel;
import io.github.boyutov.b2.client.model.ObjMesh;
import io.github.boyutov.b2.entity.DebrisEntity;
import io.github.boyutov.b2.world.Blasts;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Charred wreckage: the same texture, nearly black, both sides visible. */
public final class DebrisRenderer extends EntityRenderer<DebrisEntity, DebrisRenderer.State> {
	public static final class State extends EntityRenderState {
		float yaw, spin, sink;
		int piece;
	}

	public DebrisRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(DebrisEntity entity) {
		return entity.getBoundingBox().inflate(10);
	}

	@Override
	protected int getSkyLightLevel(DebrisEntity e, BlockPos at) {
		return B2Renderer.sky(e, at, super.getSkyLightLevel(e, at));
	}

	@Override
	public void extractRenderState(DebrisEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.yaw = e.getYRot() + e.getId() * 47;
		s.spin = Mth.lerp(partial, e.spinOld, e.spin);
		s.piece = e.piece();
		s.sink = Math.max(0, e.tickCount + partial - (DebrisEntity.LIFE - 240)) / 100F;
	}

	@Override
	public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		int kind = s.piece / Blasts.PIECES;
		JetModel jet = kind == 0 ? null : kind == 1 ? JetModel.fighter() : JetModel.sukhoi();
		List<ObjMesh.Part> wreck = jet == null ? B2Model.get(Minecraft.getInstance().getResourceManager()).wreck : jet.wreck;
		if (wreck.isEmpty()) return;
		var part = wreck.get(Math.floorMod(s.piece, Blasts.PIECES) % wreck.size());
		stack.pushPose();
		stack.translate(0, 0.35 - s.sink, 0);
		stack.mulPose(Axis.YP.rotationDegrees(s.yaw));
		stack.mulPose(Axis.XP.rotationDegrees(s.spin));
		stack.mulPose(Axis.ZP.rotationDegrees(s.spin * 0.4F));
		int light = s.lightCoords;
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutNoCull(jet == null ? B2Model.TEXTURE : jet.texture), (pose, buffer) -> B2Model.part(pose, buffer, part, null, part.quads, 0xFF3A3532, light));
		stack.popPose();
	}
}
