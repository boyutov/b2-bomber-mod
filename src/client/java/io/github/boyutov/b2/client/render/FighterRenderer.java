package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.client.model.FighterModel;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.JetEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The fighter, flown by a player or by the enemy. */
public final class FighterRenderer extends EntityRenderer<JetEntity, B2RenderState> {
	private static final int[] LAMPS = {0xFF3030, 0x30FF60, 0xFFFFFF};
	/** The bombs of the bomber, a size smaller. */
	private static final float BOMB = 0.72F;

	public FighterRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public B2RenderState createRenderState() {
		return new B2RenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(JetEntity entity) {
		return entity.getBoundingBox().inflate(entity.has(B2Entity.CHUTE) ? 26 : 14);
	}

	@Override
	protected int getSkyLightLevel(JetEntity e, BlockPos at) {
		return B2Renderer.sky(e, at, super.getSkyLightLevel(e, at));
	}

	@Override
	public void extractRenderState(JetEntity e, B2RenderState s, float partial) {
		super.extractRenderState(e, s, partial);
		Minecraft game = Minecraft.getInstance();
		boolean aboard = game.player != null && game.player.getVehicle() == e;
		s.attitude = e.attitude(partial);
		s.gear = Mth.lerp(partial, e.gearOld, e.gear);
		s.hatch = Mth.lerp(partial, e.hatchOld, e.hatch);
		s.brake = e.has(B2Entity.GROUND) ? 0 : Mth.lerp(partial, e.brakeOld, e.brake);
		s.chute = Mth.lerp(partial, e.chuteOld, e.chute);
		s.pitch = Mth.lerp(partial, e.pitchStickOld, e.pitchStick);
		s.roll = Mth.lerp(partial, e.rollStickOld, e.rollStick);
		s.power = e.has(B2Entity.DYING) ? 0 : e.power();
		s.stores = e.stores();
		s.rockets = e.rockets();
		s.enemy = e instanceof FighterEntity;
		s.manned = e.manned();
		s.scorch = Mth.clamp((70 - e.hull()) / 70F, 0, 1);
		s.hidden = aboard && Sight.active();
		s.inside = aboard && !s.hidden && game.options.getCameraType().isFirstPerson();
		s.beacon = (e.tickCount + partial + e.getId() * 5) % 22 < 3 && s.manned ? 1 : 0;
		Vec3 camera = game.gameRenderer.getMainCamera().position();
		s.distance = (float) camera.distanceTo(new Vec3(s.x, s.y + 3, s.z));
		s.shadow = s.distance < 200 && !Compat.shaders() ? GroundShadow.of(e, partial) : null;
	}

	@Override
	public void submit(B2RenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.shadow != null) out.order(B2Renderer.SHADOW).submitCustomGeometry(stack, RenderTypes.entityShadow(s.shadow.texture()), s.shadow::draw);
		FighterModel model = FighterModel.get(Minecraft.getInstance().getResourceManager());
		B2Model shared = B2Model.get(Minecraft.getInstance().getResourceManager());
		if (!model.ready() || s.hidden) return;
		int light = s.lightCoords, tint = B2Model.grey(1 - 0.6F * s.scorch);
		stack.pushPose();
		stack.translate(0, B2Entity.CG, 0);
		stack.mulPose(s.attitude);
		stack.translate(0, -B2Entity.CG, 0);
		if (s.distance > 190 && s.gear >= 1) {
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(FighterModel.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, model.far, null, model.far.quads, tint, light));
		} else {
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(FighterModel.TEXTURE), (pose, buffer) -> model.draw(pose, buffer, s, tint, light));
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(FighterModel.COCKPIT), (pose, buffer) -> model.drawCockpit(pose, buffer, s, light));
			out.order(B2Renderer.GLOW).submitCustomGeometry(stack, RenderTypes.eyes(FighterModel.GLOW), (pose, buffer) -> model.drawGlow(pose, buffer, s));
			if (s.manned && s.distance < 90) {
				out.order(B2Renderer.GLOW).submitCustomGeometry(stack, RenderTypes.eyes(FighterModel.COCKPIT_GLOW), (pose, buffer) -> model.drawCockpitGlow(pose, buffer, s));
				out.order(B2Renderer.GLASS).submitCustomGeometry(stack, RenderTypes.entityTranslucent(FighterModel.COCKPIT), (pose, buffer) -> model.drawPane(pose, buffer, light));
			}
			out.order(B2Renderer.GLASS).submitCustomGeometry(stack, RenderTypes.entityTranslucent(FighterModel.TEXTURE), (pose, buffer) -> {
				if (!s.enemy) model.drawMarks(pose, buffer, tint, light);
				if (!s.inside) model.drawGlass(pose, buffer, s, light);
			});
			load(s, shared, stack, out, tint, light);
		}
		if (s.chute > 0.02F) chute(s, stack, out, light);
		if (s.manned && !s.inside) lights(s, stack, out, camera);
		stack.popPose();
	}

	/** Rockets and bombs that are still there. */
	private static void load(B2RenderState s, B2Model shared, PoseStack stack, SubmitNodeCollector out, int tint, int light) {
		if (shared.rocket != null) {
			for (int i = 1; i <= Math.min(s.rockets, JetEntity.RAILS.length * 2); i++) {
				double[] at = JetEntity.RAILS[JetEntity.RAILS.length - 1 - (i - 1) / 2];
				stack.pushPose();
				stack.translate((i & 1) == 1 ? -at[0] : at[0], at[1], at[2]);
				out.submitCustomGeometry(stack, RenderTypes.entityCutoutNoCull(B2Model.ROCKET), (pose, buffer) -> B2Model.part(pose, buffer, shared.rocket, null, shared.rocket.quads, tint, light));
				stack.popPose();
			}
		}
		if (shared.bomb == null || s.enemy) return;
		for (int i = 0; i < JetEntity.RACKS.length; i++) {
			if ((s.stores >> i & 1) == 0) continue;
			double[] at = JetEntity.RACKS[i];
			stack.pushPose();
			stack.translate(at[0], at[1], at[2]);
			stack.scale(BOMB, BOMB, BOMB);
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(B2Model.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, shared.bomb, null, shared.bomb.quads, tint, light));
			stack.popPose();
		}
	}

	/** The brake parachute behind the tail. */
	private static void chute(B2RenderState s, PoseStack stack, SubmitNodeCollector out, int light) {
		float open = s.chute * s.chute * (3 - 2 * s.chute), wave = Mth.sin(s.ageInTicks * 0.21F) * 2.2F, nod = Mth.sin(s.ageInTicks * 0.16F + 1) * 1.6F;
		stack.pushPose();
		stack.translate(0, 2.66, 10.3);
		stack.mulPose(Axis.YP.rotationDegrees(wave));
		// the opening of the dome looks forward, a little below the line of the hull
		stack.mulPose(Axis.XP.rotationDegrees(88 + nod));
		ParachuteRenderer.dome(stack, out, 0.35F + 2.5F * open, 4 + 5.5F * open, 0.8F + 1.1F * open, 0.05F, light);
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
				// bright knots where the pressure waves in the jet cross
				if (s.distance < 120) for (int i = 1; i < 5; i++) B2Renderer.halo(pose, buffer, new Vector3f(nozzle).add(0, 0, i * 1.15F * flicker), facing, 0.42F - 0.07F * i, 0xFFE8C8, (0.62F - 0.1F * i) * flame);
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
