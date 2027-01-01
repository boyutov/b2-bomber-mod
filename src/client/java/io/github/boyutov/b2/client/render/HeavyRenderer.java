package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.client.model.HeavyModel;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.HeavyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The large aircraft of the story, and the black one that nobody was meant to see. */
public final class HeavyRenderer extends FarRenderer<HeavyEntity, B2RenderState> {
	private static final int[] LAMPS = {0xFF3030, 0x30FF60, 0xFFFFFF, 0xFF4030};
	private static final int COLD = 0x7CF4FF;

	public HeavyRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public B2RenderState createRenderState() {
		return new B2RenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(HeavyEntity entity) {
		return entity.getBoundingBox().inflate(24);
	}

	@Override
	public void extractRenderState(HeavyEntity e, B2RenderState s, float partial) {
		super.extractRenderState(e, s, partial);
		s.heavy = HeavyModel.of(e.kind());
		s.attitude = e.attitude(partial);
		s.gear = Mth.lerp(partial, e.gearOld, e.gear);
		s.open = Mth.lerp(partial, e.doorsOld, e.doors);
		s.power = e.has(B2Entity.DYING) ? 0 : e.power();
		s.manned = e.manned();
		s.scorch = Mth.clamp((70 - e.hull()) / 70F, 0, 1);
		s.beacon = s.manned && (e.tickCount + partial + e.getId() * 5) % 26 < 3 ? 1 : 0;
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		s.distance = (float) camera.distanceTo(new Vec3(s.x, s.y + 3, s.z));
		s.grow = Far.grow(s.distance, s.heavy.size.x());
		s.root = e.has(B2Entity.GROUND) ? 0 : B2Entity.CG;
		s.glare = B2Renderer.glare(e, s.distance);
		s.shadow = s.distance < 260 && !Compat.shaders() ? GroundShadow.of(e, partial) : null;
	}

	@Override
	public void submit(B2RenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.shadow != null) out.order(B2Renderer.SHADOW).submitCustomGeometry(stack, RenderTypes.entityShadow(s.shadow.texture()), s.shadow::draw);
		HeavyModel model = s.heavy;
		if (!model.ready()) return;
		int light = s.lightCoords, tint = B2Model.grey(1 - 0.6F * s.scorch);
		stack.pushPose();
		enter(s, stack, camera, model.size);
		if (s.distance > 700) {
			out.submitCustomGeometry(stack, Haze.solid(model.texture), (pose, buffer) -> B2Model.part(pose, buffer, model.far, null, model.far.quads, tint, light));
		} else {
			out.submitCustomGeometry(stack, Haze.solid(model.texture), (pose, buffer) -> model.draw(pose, buffer, s, tint, light));
			out.order(B2Renderer.GLOW).submitCustomGeometry(stack, Haze.glow(model.glow), (pose, buffer) -> model.drawGlow(pose, buffer, s));
		}
		lights(s, model, stack, out, camera);
		stack.popPose();
	}

	private static void lights(B2RenderState s, HeavyModel model, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		float flame = model.flame * Mth.clamp((s.power - 0.3F) / 0.5F, 0, 1);
		if (!s.manned && s.open < 0.02F && flame <= 0) return;
		Quaternionf facing = new Quaternionf(s.attitude).conjugate().mul(camera.orientation);
		out.order(B2Renderer.HALOS).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, buffer) -> {
			float grow = B2Renderer.lamp(s, 0.4F);
			for (int i = 0; i < model.lights.length; i++) {
				float k = (i < 3 ? 0.85F : s.beacon) * s.glare;
				if (s.manned && model.lights[i] != null && k > 0.03F) B2Renderer.halo(pose, buffer, model.lights[i], facing, i < 3 ? grow : grow * 1.8F, LAMPS[i], k);
			}
			for (int side = -1; side <= 1 && flame > 0; side += 2) B2Renderer.halo(pose, buffer, new Vector3f(side * model.nozzle.x, model.nozzle.y, model.nozzle.z), facing, (0.9F + Math.min(s.distance, 500) * 0.006F) / s.grow, 0xFF9050, 0.5F * flame * s.glare);
			if (s.open > 0.02F) {
				// the cold light behind its doors and in its only eye
				float pulse = s.open * (0.85F + 0.15F * Mth.sin(s.ageInTicks * 0.35F));
				B2Renderer.halo(pose, buffer, new Vector3f(0, 1.0F, -0.6F), facing, 3.4F, COLD, 0.55F * pulse);
				B2Renderer.halo(pose, buffer, new Vector3f(0, 1.1F, 0.6F), facing, 1.5F, COLD, 0.7F * pulse);
				B2Renderer.halo(pose, buffer, new Vector3f(0, 1.1F, -1.8F), facing, 1.5F, COLD, 0.7F * pulse);
				B2Renderer.halo(pose, buffer, new Vector3f(0, 1.8F, -5.9F), facing, 0.6F + Math.min(s.distance, 400) * 0.004F, COLD, 0.8F * pulse);
			}
		});
	}
}
