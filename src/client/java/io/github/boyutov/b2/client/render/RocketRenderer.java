package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.entity.RocketEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.Mth;

public final class RocketRenderer extends EntityRenderer<RocketEntity, RocketRenderer.State> {
	public static final class State extends EntityRenderState {
		float yaw, pitch, spin;
	}

	public RocketRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(RocketEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
		s.pitch = Mth.lerp(partial, e.xRotO, e.getXRot());
		s.spin = (e.tickCount + partial) * 7;
	}

	@Override
	public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		B2Model model = B2Model.get(Minecraft.getInstance().getResourceManager());
		if (model.rocket == null) return;
		stack.pushPose();
		stack.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
		stack.mulPose(Axis.XP.rotationDegrees(-s.pitch));
		stack.mulPose(Axis.ZP.rotationDegrees(s.spin));
		int light = s.lightCoords;
		out.submitCustomGeometry(stack, RenderTypes.entityCutoutNoCull(B2Model.ROCKET), (pose, buffer) -> B2Model.part(pose, buffer, model.rocket, null, model.rocket.quads, 0xFFFFFFFF, light));
		stack.popPose();
	}
}
