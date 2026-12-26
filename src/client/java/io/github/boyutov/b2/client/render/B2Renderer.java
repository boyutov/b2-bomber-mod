package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.entity.B2Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class B2Renderer extends EntityRenderer<B2Entity, B2RenderState> {
	public static final Identifier FLARE = B2Mod.id("textures/effect/flare.png");
	/**
	 * The game draws all layers of one number in no particular sequence and only then goes on to the next number.
	 * Whatever lies on top of something else therefore needs a higher one.
	 */
	public static final int SHADOW = -1, GLOW = 1, GLASS = 2, HALOS = 3, RIBBONS = 4, FLASHES = 5;
	private static final int[] LAMP_COLOURS = {0xFF3030, 0x30FF60, 0xFFFFFF, 0xFF3828, 0xFF3828};

	public B2Renderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public B2RenderState createRenderState() {
		return new B2RenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(B2Entity entity) {
		return entity.getBoundingBox().inflate(28, 28, 28);
	}

	@Override
	protected int getSkyLightLevel(B2Entity e, BlockPos at) {
		return sky(e, at, super.getSkyLightLevel(e, at));
	}

	@Override
	public void extractRenderState(B2Entity e, B2RenderState s, float partial) {
		super.extractRenderState(e, s, partial);
		Minecraft game = Minecraft.getInstance();
		boolean aboard = game.player != null && game.player.getVehicle() == e;
		s.attitude = e.attitude(partial);
		s.gear = Mth.lerp(partial, e.gearOld, e.gear);
		s.bay = Mth.lerp(partial, e.bayOld, e.bay);
		s.hatch = Mth.lerp(partial, e.hatchOld, e.hatch);
		s.aux = Mth.lerp(partial, e.auxOld, e.aux);
		s.brake = Mth.lerp(partial, e.brakeOld, e.brake);
		s.pitch = Mth.lerp(partial, e.pitchStickOld, e.pitchStick);
		s.roll = Mth.lerp(partial, e.rollStickOld, e.rollStick);
		s.yaw = Mth.lerp(partial, e.yawStickOld, e.yawStick);
		s.steering = Mth.lerp(partial, e.steerOld, e.steer);
		s.wheels = Mth.lerp(partial, e.wheelsOld, e.wheels);
		s.launcherLeft = Mth.lerp(partial, e.launcherLeftOld, e.launcherLeft);
		s.launcherRight = Mth.lerp(partial, e.launcherRightOld, e.launcherRight);
		s.power = e.has(B2Entity.DYING) ? 0 : e.power();
		s.stores = e.stores();
		s.manned = !e.getPassengers().isEmpty() && !e.has(B2Entity.DYING);
		s.scorch = Mth.clamp((70 - e.hull()) / 70F, 0, 1);
		s.hidden = aboard && Sight.active();
		s.inside = aboard && !s.hidden && game.options.getCameraType().isFirstPerson();
		float t = (e.tickCount + partial + e.getId() * 7) % 26;
		s.beacon = s.manned || s.power > 0.02F ? Math.max(0, 1 - Math.abs(t - 3) / 3) : 0;
		s.landingLight = s.manned && s.gear < 0.3F && s.power > 0.02F;
		Vec3 camera = game.gameRenderer.getMainCamera().position();
		s.distance = (float) camera.distanceTo(new Vec3(s.x, s.y + 3, s.z));
		s.shadow = s.distance < 260 && !Compat.shaders() ? GroundShadow.of(e, partial) : null;
	}

	@Override
	public void submit(B2RenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.shadow != null) out.order(SHADOW).submitCustomGeometry(stack, RenderTypes.entityShadow(s.shadow.texture()), s.shadow::draw);
		if (s.hidden) return;
		B2Model model = B2Model.get(Minecraft.getInstance().getResourceManager());
		if (model.near == null) return;
		int light = s.lightCoords, tint = B2Model.grey(1 - 0.55F * s.scorch);
		stack.pushPose();
		stack.translate(0, B2Entity.CG, 0);
		stack.mulPose(s.attitude);
		stack.translate(0, -B2Entity.CG, 0);
		boolean clean = s.gear >= 1 && s.bay <= 0;
		if (clean && s.distance > 150 || s.distance > 420) {
			var part = s.distance > 330 ? model.far : model.near;
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(B2Model.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, part, null, part.quads, tint, light));
		} else {
			Matrix4f[] poses = model.pose(s);
			out.submitCustomGeometry(stack, RenderTypes.entitySolid(B2Model.TEXTURE), (pose, buffer) -> model.draw(pose, buffer, poses, tint, light));
			out.order(GLOW).submitCustomGeometry(stack, RenderTypes.eyes(B2Model.GLOW), (pose, buffer) -> model.drawGlow(pose, buffer, poses, s));
			if (!s.inside) out.order(GLASS).submitCustomGeometry(stack, RenderTypes.entityTranslucent(B2Model.TEXTURE), (pose, buffer) -> model.drawGlass(pose, buffer, 0xFFFFFFFF, light));
		}
		if (!s.inside) lamps(s, model, stack, out, camera);
		stack.popPose();
	}

	/** Halos around the position lights, the flashing beacons and the landing light. */
	private static void lamps(B2RenderState s, B2Model model, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (!s.manned && s.beacon <= 0) return;
		// the halo faces the camera, so the attitude of the aircraft has to be undone
		Quaternionf facing = new Quaternionf(s.attitude).conjugate().mul(camera.orientation);
		out.order(HALOS).submitCustomGeometry(stack, RenderTypes.eyes(FLARE), (pose, buffer) -> {
			float grow = 0.35F + s.distance * 0.0075F;
			for (int i = 0; i < 5; i++) {
				float k = i < 3 ? s.manned ? 0.85F : 0 : s.beacon;
				if (k > 0.03F) halo(pose, buffer, model.lights[i], facing, grow * (i < 3 ? 1 : 1.7F), LAMP_COLOURS[i], k);
			}
			if (s.landingLight) {
				Vector3f nose = new Quaternionf(s.attitude).transform(new Vector3f(0, 0, -1)), look = new Quaternionf(camera.orientation).transform(new Vector3f(0, 0, 1));
				float front = Math.max(0, nose.dot(look));
				if (front > 0.05F) halo(pose, buffer, new Vector3f(-0.27F, 1.3F, -8.9F), facing, (1.4F + s.distance * 0.02F) * front, 0xFFF6E0, front);
			}
		});
	}

	/** Light of the sky on something in the air. Above land that has not arrived yet the game knows of none, and the aircraft would be black. */
	static int sky(Entity e, BlockPos at, int known) {
		return known < 15 && e.level().dimensionType().hasSkyLight() && at.getY() > e.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) ? 15 : known;
	}

	public static void halo(PoseStack.Pose pose, VertexConsumer out, Vector3f at, Quaternionf facing, float size, int rgb, float alpha) {
		Vector3f right = facing.transform(new Vector3f(size, 0, 0)), up = facing.transform(new Vector3f(0, size, 0));
		int colour = Mth.clamp((int) (alpha * 255), 0, 255) << 24 | rgb & 0xFFFFFF;
		for (int k = 0; k < 4; k++) {
			float a = k == 0 || k == 3 ? -1 : 1, b = k < 2 ? -1 : 1;
			out.addVertex(pose, at.x + right.x * a + up.x * b, at.y + right.y * a + up.y * b, at.z + right.z * a + up.z * b).setColor(colour).setUv((a + 1) / 2, (1 - b) / 2)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
		}
	}
}
