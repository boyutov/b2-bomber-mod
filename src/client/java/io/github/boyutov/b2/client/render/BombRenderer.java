package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.entity.BombEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

public final class BombRenderer extends EntityRenderer<BombEntity, BombRenderer.State> {
	public static final class State extends EntityRenderState {
		float yaw, pitch;
	}

	public BombRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected int getSkyLightLevel(BombEntity e, BlockPos at) {
		return B2Renderer.sky(e, at, super.getSkyLightLevel(e, at));
	}

	@Override
	public void extractRenderState(BombEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
		s.pitch = Mth.lerp(partial, e.xRotO, e.getXRot());
	}

	@Override
	public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		B2Model model = B2Model.get(Minecraft.getInstance().getResourceManager());
		if (model.bomb == null) return;
		stack.pushPose();
		stack.translate(0, 0.25, 0);
		stack.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
		stack.mulPose(Axis.XP.rotationDegrees(-s.pitch));
		int light = s.lightCoords;
		out.submitCustomGeometry(stack, RenderTypes.entitySolid(B2Model.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, model.bomb, null, model.bomb.quads, 0xFFFFFFFF, light));
		stack.popPose();
	}
}
