package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Compat;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.client.model.JetModel;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The fighters, flown by a player or by the enemy. */
public final class FighterRenderer extends FarRenderer<JetEntity, B2RenderState> {
	private static final Vector3fc SIZE = new Vector3f(14.5F, 2.4F, 21);
	private static final Identifier PLAIN = B2Mod.id("textures/effect/plain.png");
	/** Nose, tips of the wings, the two folds in the middle, the keel. */
	private static final float[][] PAPER = {{0, 0, -0.10F}, {-0.075F, 0.016F, 0.075F}, {0.075F, 0.016F, 0.075F}, {-0.009F, 0.020F, 0.075F}, {0.009F, 0.020F, 0.075F}, {0, -0.030F, 0.070F}};
	/** Its faces, each from both sides. */
	private static final int[][] FOLDS = {{0, 1, 3, 3}, {3, 1, 0, 0}, {0, 4, 2, 2}, {2, 4, 0, 0}, {0, 3, 5, 5}, {5, 3, 0, 0}, {0, 5, 4, 4}, {4, 5, 0, 0}};
	private static final int[] TINTS = {0xFFF7F6F0, 0xFFC9CCCE, 0xFFE4E6E6, 0xFFBFC3C6, 0xFFD2D5D6, 0xFFD2D5D6, 0xFFBABEC2, 0xFFBABEC2};
	private static final int[] LAMPS = {0xFF3030, 0x30FF60, 0xFFFFFF};
	/** The bombs of the bomber, a size smaller, and what fits into a bay; rockets with short fins fit there too. */
	private static final float BOMB = 0.72F, INNER_BOMB = 0.52F, FINS = 0.62F;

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
	public void extractRenderState(JetEntity e, B2RenderState s, float partial) {
		super.extractRenderState(e, s, partial);
		Minecraft game = Minecraft.getInstance();
		boolean aboard = game.player != null && game.player.getVehicle() == e;
		s.model = JetModel.of(e);
		s.attitude = e.attitude(partial);
		s.gear = Mth.lerp(partial, e.gearOld, e.gear);
		s.hatch = Mth.lerp(partial, e.hatchOld, e.hatch);
		s.brake = e.has(B2Entity.GROUND) ? 0 : Mth.lerp(partial, e.brakeOld, e.brake);
		s.chute = Mth.lerp(partial, e.chuteOld, e.chute);
		s.pitch = Mth.lerp(partial, e.pitchStickOld, e.pitchStick);
		s.roll = Mth.lerp(partial, e.rollStickOld, e.rollStick);
		s.yaw = Mth.lerp(partial, e.yawStickOld, e.yawStick);
		s.bay = Mth.lerp(partial, e.bayOld, e.bay);
		s.aft = Mth.lerp(partial, e.aftOld, e.aft);
		s.flank = Mth.lerp(partial, e.flankOld, e.flank);
		Vector3f flow = new Quaternionf(s.attitude).conjugate().transform(e.velocity().toVector3f());
		s.alpha = flow.length() < 12 ? 0 : (float) Mth.atan2(-flow.y, Math.max(-flow.z, 0.01));
		s.power = e.has(B2Entity.DYING) ? 0 : e.power();
		s.stores = e.stores();
		s.rockets = e.rockets();
		s.enemy = e instanceof FighterEntity;
		s.skin = s.model.skin(e.paint());
		s.second = e instanceof WingmanEntity;
		s.paper = Stage.panel() && s.model == JetModel.fighter() && e.getFirstPassenger() instanceof Player;
		// somebody from the story may sit there himself
		s.pilot = (s.enemy || s.second && !((WingmanEntity) e).hostile() && e.manned()) && e.tickCount - e.crewed > 12;
		s.rails = e.rails();
		s.pylons = e.pylons();
		s.internal = e.internal();
		s.manned = e.manned();
		s.scorch = Mth.clamp((70 - e.hull()) / 70F, 0, 1);
		s.hidden = aboard && Sight.active();
		s.inside = aboard && !s.hidden && game.options.getCameraType().isFirstPerson();
		s.beacon = (e.tickCount + partial + e.getId() * 5) % 22 < 3 && s.manned ? 1 : 0;
		Vec3 camera = game.gameRenderer.getMainCamera().position();
		s.distance = (float) camera.distanceTo(new Vec3(s.x, s.y + 3, s.z));
		s.grow = Far.grow(s.distance, SIZE.x());
		s.root = e.has(B2Entity.GROUND) ? 0 : B2Entity.CG;
		s.glare = B2Renderer.glare(e, s.distance);
		s.shadow = s.distance < 200 && !Compat.shaders() ? GroundShadow.of(e, partial) : null;
	}

	@Override
	public void submit(B2RenderState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.shadow != null) out.order(B2Renderer.SHADOW).submitCustomGeometry(stack, RenderTypes.entityShadow(s.shadow.texture()), s.shadow::draw);
		JetModel model = s.model;
		B2Model shared = B2Model.get(Minecraft.getInstance().getResourceManager());
		if (!model.ready() || s.hidden) return;
		int light = s.lightCoords, tint = B2Model.grey(1 - 0.6F * s.scorch);
		stack.pushPose();
		enter(s, stack, camera, SIZE);
		if (s.distance > 190 && s.gear >= 1 || s.distance > 420) {
			out.submitCustomGeometry(stack, Haze.solid(s.skin), (pose, buffer) -> B2Model.part(pose, buffer, model.far, null, model.far.quads, tint, light));
		} else {
			out.submitCustomGeometry(stack, Haze.solid(s.skin), (pose, buffer) -> model.draw(pose, buffer, s, tint, light));
			out.submitCustomGeometry(stack, Haze.solid(model.cockpitTexture), (pose, buffer) -> model.drawCockpit(pose, buffer, s, light));
			out.order(B2Renderer.GLOW).submitCustomGeometry(stack, Haze.glow(model.glow), (pose, buffer) -> model.drawGlow(pose, buffer, s));
			if (s.paper && s.distance < 40) out.submitCustomGeometry(stack, Haze.flat(PLAIN), (pose, buffer) -> paper(pose, buffer, light));
			if (s.manned && s.distance < 90) {
				out.order(B2Renderer.GLOW).submitCustomGeometry(stack, Haze.glow(model.cockpitGlow), (pose, buffer) -> model.drawCockpitGlow(pose, buffer, s));
				out.order(B2Renderer.GLASS).submitCustomGeometry(stack, Haze.glass(model.cockpitTexture), (pose, buffer) -> model.drawPane(pose, buffer, light));
			}
			out.order(B2Renderer.GLASS).submitCustomGeometry(stack, Haze.glass(s.skin), (pose, buffer) -> {
				if (!s.enemy && !s.second || s.pilot && s.second) model.drawMarks(pose, buffer, s, tint, light);
				if (!s.inside) model.drawGlass(pose, buffer, s, light);
			});
			load(s, shared, stack, out, tint, light);
		}
		if (s.chute > 0.02F) chute(s, stack, out, light);
		if (s.manned && !s.inside) lights(s, stack, out, camera);
		stack.popPose();
	}

	/** A plane folded out of a sheet of paper, on the hood to the right of the glass. */
	private static void paper(PoseStack.Pose pose, VertexConsumer out, int light) {
		// the instruments light it up a little even at night
		int lit = LightTexture.pack(Math.max(LightTexture.block(light), 7), LightTexture.sky(light));
		for (int f = 0; f < FOLDS.length; f++) for (int k = 0; k < 4; k++) {
			float[] p = PAPER[FOLDS[f][k]];
			// it looks a little to the side and leans on one wing
			float x = p[0] * 0.94F + p[2] * 0.34F, z = p[2] * 0.94F - p[0] * 0.34F, y = p[1] + p[0] * 0.10F - p[2] * 0.12F;
			out.addVertex(pose, 0.262F + x, 3.812F + y, -7.09F + z).setColor(TINTS[f]).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lit).setNormal(pose, 0, 1, 0);
		}
	}

	/** Rockets and bombs that are still there. */
	private static void load(B2RenderState s, B2Model shared, PoseStack stack, SubmitNodeCollector out, int tint, int light) {
		if (shared.rocket != null) {
			for (int i = 1; i <= Math.min(s.rockets, s.rails.length * 2); i++) {
				double[] at = s.rails[s.rails.length - 1 - (i - 1) / 2];
				if (s.internal && (i > 2 ? s.aft : s.flank) <= 0) continue;
				stack.pushPose();
				stack.translate((i & 1) == 1 ? -at[0] : at[0], at[1], at[2]);
				if (s.internal) stack.scale(FINS, FINS, 1);
				out.submitCustomGeometry(stack, Haze.cutout(B2Model.ROCKET), (pose, buffer) -> B2Model.part(pose, buffer, shared.rocket, null, shared.rocket.quads, tint, light));
				stack.popPose();
			}
		}
		if (shared.bomb == null || s.enemy || s.internal && s.bay <= 0) return;
		float size = s.internal ? INNER_BOMB : BOMB;
		for (int i = 0; i < s.pylons.length; i++) {
			if ((s.stores >> i & 1) == 0) continue;
			double[] at = s.pylons[i];
			stack.pushPose();
			stack.translate(at[0], at[1], at[2]);
			stack.scale(size, size, size);
			out.submitCustomGeometry(stack, Haze.solid(B2Model.TEXTURE), (pose, buffer) -> B2Model.part(pose, buffer, shared.bomb, null, shared.bomb.quads, tint, light));
			stack.popPose();
		}
	}

	/** The brake parachute behind the tail. */
	private static void chute(B2RenderState s, PoseStack stack, SubmitNodeCollector out, int light) {
		float open = s.chute * s.chute * (3 - 2 * s.chute), wave = Mth.sin(s.ageInTicks * 0.21F) * 2.2F, nod = Mth.sin(s.ageInTicks * 0.16F + 1) * 1.6F;
		stack.pushPose();
		stack.translate(s.model.tail.x, s.model.tail.y, s.model.tail.z);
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
		out.order(B2Renderer.HALOS).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, buffer) -> {
			float grow = B2Renderer.lamp(s, 0.27F);
			for (int i = 0; i < 3; i++) B2Renderer.halo(pose, buffer, s.model.lights[i], facing, i == 2 ? grow * (0.7F + s.beacon) : grow, LAMPS[i], 0.8F * s.glare);
			if (flame <= 0) return;
			for (int side = -1; side <= 1; side += 2) {
				Vector3f nozzle = new Vector3f(), back = new Vector3f();
				s.model.jet(side, s, nozzle, back);
				plume(pose, buffer, nozzle, back, facing, 7.5F * flame * flicker, 0.72F, 0xFF7A2C, 0.75F * flame);
				plume(pose, buffer, nozzle, back, facing, 4.2F * flame * flicker, 0.42F, 0xFFE0B0, 0.9F * flame);
				B2Renderer.halo(pose, buffer, nozzle, facing, (1.1F + Math.min(s.distance, 500) * 0.008F + Math.max(0, s.distance - 500) * 0.0025F) / s.grow, 0xFF9A50, 0.75F * flame);
				// bright knots where the pressure waves in the jet cross
				if (s.distance < 120) for (int i = 1; i < 5; i++) B2Renderer.halo(pose, buffer, new Vector3f(back).mul(i * 1.15F * flicker).add(nozzle), facing, 0.42F - 0.07F * i, 0xFFE8C8, (0.62F - 0.1F * i) * flame);
			}
		});
	}

	/** A flame: the round glow drawn out along the jet, turned to the camera. */
	private static void plume(PoseStack.Pose pose, VertexConsumer out, Vector3f at, Vector3f back, Quaternionf facing, float length, float width, int rgb, float alpha) {
		Vector3f across = facing.transform(new Vector3f(0, 0, 1)).cross(back);
		if (across.lengthSquared() < 1e-3F) return;
		across.normalize(width);
		int colour = Mth.clamp((int) (alpha * 255), 0, 255) << 24 | rgb;
		for (int k = 0; k < 4; k++) {
			float a = k == 0 || k == 3 ? -1 : 1, z = k < 2 ? -length * 0.3F : length;
			out.addVertex(pose, at.x + across.x * a + back.x * z, at.y + across.y * a + back.y * z, at.z + across.z * a + back.z * z).setColor(colour).setUv((a + 1) / 2, k < 2 ? 0 : 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
		}
	}
}
