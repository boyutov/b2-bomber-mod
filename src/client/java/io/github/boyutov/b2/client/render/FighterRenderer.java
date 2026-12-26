package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.client.model.FighterModel;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class FighterRenderer extends EntityRenderer<FighterEntity, B2RenderState> {
	private static final int[] LAMPS = {0xFF3030, 0x30FF60, 0xFFFFFF};

	public FighterRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public B2RenderState createRenderState() {
		return new B2RenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(FighterEntity entity) {
		return entity.getBoundingBox().inflate(14);
	}

	@Override
	public void extractRenderState(FighterEntity e, B2RenderState s, float partial) {
		super.extractRenderState(e, s, partial);
		s.attitude = e.attitude(partial);
		s.gear = Mth.lerp(partial, e.gearOld, e.gear);
		s.pitch = Mth.lerp(partial, e.pitchStickOld, e.pitchStick);
		s.roll = Mth.lerp(partial, e.rollStickOld, e.rollStick);
		s.power = e.has(B2Entity.DYING) ? 0 : e.power();
		s.stores = e.rockets();
		s.manned = e.manned();
		s.scorch = Mth.clamp((70 - e.hull()) / 70F, 0, 1);
		s.beacon = (e.tickCount + partial + e.getId() * 5) % 22 < 3 && s.manned ? 1 : 0;
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		s.distance = (float) camera.distanceTo(new Vec3(s.x, s.y + 3, s.z));
		s.shadow = s.distance < 200 && !Compat.shaders() ? GroundShadow.of(e, partial) : null;
	}

	@Override
	public void submit(B2RenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.shadow != null) out.order(B2Renderer.SHADOW).submitCustomGeometry(stack, RenderTypes.entityShadow(s.shadow.texture()), s.shadow::draw);
		FighterModel model = FighterModel.get(Minecraft.getInstance().getResourceManager());
		B2Model shared = B2Model.get(Minecraft.getInstance().getResourceManager());
		if (!model.ready()) return;
		int light = s.lightCoords, tint = B2Model.grey(1 - 0.6F * s.scorch);
		stack.pushPose();
		stack.translate(0, B2Entity.CG, 0);
		stack.mulPose(s.attitude);
		stack.translate(0, -B2Entity.CG, 0);
		if (s.distance > 190 && s.gear >= 1) {
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(FighterModel.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, model.far, null, model.far.quads, tint, light));
		} else {
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(FighterModel.TEXTURE), (pose, buffer) -> model.draw(pose, buffer, s, tint, light));
			out.order(B2Renderer.GLOW).submitCustomGeometry(stack, RenderTypes.eyes(FighterModel.GLOW), (pose, buffer) -> model.drawGlow(pose, buffer, s));
			out.order(B2Renderer.GLASS).submitCustomGeometry(stack, RenderTypes.entityTranslucent(FighterModel.TEXTURE), (pose, buffer) -> model.drawGlass(pose, buffer, light));
			if (shared.rocket != null) for (int i = 0; i < Math.min(s.stores, FighterModel.RAILS.length); i++) {
				Vector3f at = FighterModel.RAILS[FighterModel.RAILS.length - 1 - i];
				stack.pushPose();
				stack.translate(at.x, at.y, at.z);
				out.submitCustomGeometry(stack, RenderTypes.entityCutoutNoCull(B2Model.ROCKET), (pose, buffer) -> B2Model.part(pose, buffer, shared.rocket, null, shared.rocket.quads, tint, light));
				stack.popPose();
			}
		}
		if (s.manned) lights(s, stack, out, camera);
		stack.popPose();
	}

	/** Halos around the lights and the flames behind the nozzles. */
	private static void lights(B2RenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		Quaternionf facing = new Quaternionf(s.attitude).conjugate().mul(camera.orientation);
		float flame = Mth.clamp((s.power - 0.45F) / 0.5F, 0, 1), flicker = 0.92F + 0.08F * Mth.sin(s.ageInTicks * 2.7F);
		out.order(B2Renderer.HALOS).submitCustomGeometry(stack, RenderTypes.eyes(B2Renderer.FLARE), (pose, buffer) -> {
			float grow = 0.25F + s.distance * 0.006F;
			for (int i = 0; i < 3; i++) B2Renderer.halo(pose, buffer, FighterModel.LIGHTS[i], facing, i == 2 ? grow * (0.7F + s.beacon) : grow, LAMPS[i], 0.8F);
			if (flame <= 0) return;
			for (int side = -1; side <= 1; side += 2) {
				Vector3f nozzle = new Vector3f(FighterModel.NOZZLE).mul(side, 1, 1);
				plume(pose, buffer, nozzle, facing, 7.5F * flame * flicker, 0.72F, 0xFF7A2C, 0.75F * flame);
				plume(pose, buffer, nozzle, facing, 4.2F * flame * flicker, 0.42F, 0xFFE0B0, 0.9F * flame);
				B2Renderer.halo(pose, buffer, nozzle, facing, 1.1F + s.distance * 0.008F, 0xFF9A50, 0.75F * flame);
			}
		});
	}

	/** A flame that points backwards: the round glow drawn out along the axis of the aircraft, turned to the camera. */
	private static void plume(PoseStack.Pose pose, VertexConsumer out, Vector3f at, Quaternionf facing, float length, float width, int rgb, float alpha) {
		Vector3f across = facing.transform(new Vector3f(0, 0, 1)).cross(new Vector3f(0, 0, 1));
		if (across.lengthSquared() < 1e-3F) return;
		across.normalize(width);
		int colour = Mth.clamp((int) (alpha * 255), 0, 255) << 24 | rgb;
		for (int k = 0; k < 4; k++) {
			float a = k == 0 || k == 3 ? -1 : 1, z = k < 2 ? -length * 0.3F : length;
			out.addVertex(pose, at.x + across.x * a, at.y + across.y * a, at.z + z).setColor(colour).setUv((a + 1) / 2, k < 2 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
		}
	}
}
