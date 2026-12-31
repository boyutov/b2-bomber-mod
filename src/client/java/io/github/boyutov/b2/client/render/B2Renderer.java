package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.fx.Trails;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.entity.B2Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class B2Renderer extends FarRenderer<B2Entity, B2RenderState> {
	public static final Identifier FLARE = B2Mod.id("textures/effect/flare.png");
	/**
	 * The game draws all layers of one number in no particular sequence and only then goes on to the next number.
	 * Whatever lies on top of something else therefore needs a higher one.
	 */
	public static final int SHADOW = -1, GLOW = 1, GLASS = 2, HALOS = 3, RIBBONS = 4, FLASHES = 5;
	private static final Vector3fc SIZE = new Vector3f(52, 3, 21);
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
		s.grow = Far.grow(s.distance, SIZE.x());
		s.root = e.has(B2Entity.GROUND) ? 0 : B2Entity.CG;
		s.glare = glare(e, s.distance);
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
		enter(s, stack, camera, SIZE);
		boolean clean = s.gear >= 1 && s.bay <= 0;
		if (clean && s.distance > 150 || s.distance > 420) {
			var part = s.distance > 330 ? model.far : model.near;
			out.submitCustomGeometry(stack, Haze.solid(B2Model.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, part, null, part.quads, tint, light));
		} else {
			Matrix4f[] poses = model.pose(s);
			out.submitCustomGeometry(stack, Haze.solid(B2Model.TEXTURE), (pose, buffer) -> model.draw(pose, buffer, poses, tint, light));
			out.order(GLOW).submitCustomGeometry(stack, Haze.glow(B2Model.GLOW), (pose, buffer) -> model.drawGlow(pose, buffer, poses, s));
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
		out.order(HALOS).submitCustomGeometry(stack, Haze.glow(FLARE), (pose, buffer) -> {
			float grow = lamp(s, 0.35F);
			for (int i = 0; i < 5; i++) {
				float k = (i < 3 ? s.manned ? 0.85F : 0 : s.beacon) * s.glare;
				if (k > 0.03F) halo(pose, buffer, model.lights[i], facing, grow * (i < 3 ? 1 : 1.7F), LAMP_COLOURS[i], k);
			}
			if (s.landingLight) {
				Vector3f nose = new Quaternionf(s.attitude).transform(new Vector3f(0, 0, -1)), look = new Quaternionf(camera.orientation).transform(new Vector3f(0, 0, 1));
				float front = Math.max(0, nose.dot(look));
				if (front > 0.05F) halo(pose, buffer, new Vector3f(-0.27F, 1.3F, -8.9F), facing, (1.4F + Math.min(s.distance, 700) * 0.02F) / s.grow * front, 0xFFF6E0, front);
			}
		});
	}

	/** Size of the halo around a lamp: near ones are dazzling, distant ones little more than points. @param size of a near one */
	static float lamp(B2RenderState s, float size) {
		return size * (1 + Math.min(s.distance, 400) * 0.0215F + Math.max(0, s.distance - 400) * 0.0062F) / s.grow;
	}

	/** By day the sky outshines the lamps, and from afar only the aircraft itself is seen. */
	static float glare(Entity e, float distance) {
		return 1 - 0.7F * Mth.clamp((distance - 150) / 350, 0, 1) * (Trails.daylight(e.level()) - 0.2F) / 0.8F;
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
