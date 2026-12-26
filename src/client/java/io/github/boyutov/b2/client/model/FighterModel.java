package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2RenderState;
import io.github.boyutov.b2.world.Blasts;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The fighter's mesh with its legs, elevons, canopy and cockpit, the simple version for the distance and the pieces of wreckage. */
public final class FighterModel {
	public static final Identifier TEXTURE = B2Mod.id("textures/entity/fighter.png"), GLOW = B2Mod.id("textures/entity/fighter_e.png");
	public static final Identifier COCKPIT = B2Mod.id("textures/entity/fighter_cockpit.png"), COCKPIT_GLOW = B2Mod.id("textures/entity/fighter_cockpit_e.png");
	/** Middle of the lights: left, right, tail. */
	public static final Vector3f[] LIGHTS = {new Vector3f(-7.36F, 2.66F, 5.65F), new Vector3f(7.36F, 2.66F, 5.65F), new Vector3f(0, 2.66F, 10.4F)};
	/** End of the nozzles; the other one is mirrored. */
	public static final Vector3f NOZZLE = new Vector3f(0.82F, 2.6F, 9.6F);
	/** Size of the cockpit's picture, and how many of its pixels the ball of the artificial horizon turns for one degree. */
	private static final float SHEET = 1024, DEGREE = 1.12F;

	private Map<String, ObjMesh.Part> parts = Map.of(), cockpit = Map.of();
	public ObjMesh.Part far;
	public final List<ObjMesh.Part> wreck = new ArrayList<>();
	private static FighterModel instance;

	private FighterModel() {
	}

	public static FighterModel get(ResourceManager resources) {
		if (instance == null) {
			FighterModel model = new FighterModel();
			try {
				model.load(resources);
			} catch (Exception e) {
				B2Mod.LOG.error("The model of the fighter could not be loaded", e);
			}
			instance = model;
		}
		return instance;
	}

	public static void forget() {
		instance = null;
	}

	private void load(ResourceManager resources) throws IOException {
		Map<String, ObjMesh.Part> read = B2Model.mesh(resources, "fighter.obj").parts;
		cockpit = shining(resources, B2Model.mesh(resources, "fighter_cockpit.obj").parts, COCKPIT_GLOW);
		shining(resources, read, GLOW);
		far = B2Model.mesh(resources, "fighter_far.obj").parts.get("body");
		ObjMesh.Part body = read.get("body");
		wreck.add(body.cut("nose", p -> p[2] < -2.6));
		wreck.add(body.cut("left", p -> p[2] >= -2.6 && p[0] < -1.7));
		wreck.add(body.cut("right", p -> p[2] >= -2.6 && p[0] > 1.7));
		wreck.add(body.cut("tail", p -> p[2] >= -2.6 && Math.abs(p[0]) <= 1.7));
		for (String name : new String[] {"gear_L", "elevon_R", "gear_nose", "elevon_L"}) wreck.add(read.get(name));
		while (wreck.size() < Blasts.SMALL_PIECES) wreck.add(wreck.get(4));
		wreck.replaceAll(ObjMesh.Part::centred);
		parts = read;
	}

	private static Map<String, ObjMesh.Part> shining(ResourceManager resources, Map<String, ObjMesh.Part> parts, Identifier picture) throws IOException {
		try (InputStream in = resources.open(picture); NativeImage image = NativeImage.read(in)) {
			for (ObjMesh.Part part : parts.values()) part.glow = B2Model.glowing(part, image);
		}
		return parts;
	}

	public boolean ready() {
		return !parts.isEmpty();
	}

	/** Place of a part in this frame, or null when it is folded away or drawn separately. */
	private static Matrix4f pose(String name, B2RenderState s) {
		float fold = Mth.clamp(s.gear, 0, 1) * Mth.DEG_TO_RAD * 94;
		return switch (name) {
			case "glass", "canopy_glass", "marks" -> null;
			case "canopy" -> lifted(s);
			case "brake" -> s.brake <= 0 ? new Matrix4f() : about(0, 4.1F, -3.45F, 1, 0, 0, -48 * Mth.DEG_TO_RAD * smooth(s.brake));
			case "gear_nose" -> s.gear >= 1 ? null : about(0, 2.35F, -6.2F, 1, 0, 0, -fold);
			case "gear_L" -> s.gear >= 1 ? null : about(-1.45F, 2.4F, 1.6F, 1, 0, 0, fold);
			case "gear_R" -> s.gear >= 1 ? null : about(1.45F, 2.4F, 1.6F, 1, 0, 0, fold);
			// nose up: trailing edges up; roll right: right edge up, left edge down
			case "elevon_L" -> about(-1.75F, 2.811F, 5.96F, 5.25F, 0.147F, 0.185F, Mth.DEG_TO_RAD * (-s.pitch * 17 + s.roll * 19));
			case "elevon_R" -> about(1.75F, 2.811F, 5.96F, 5.25F, -0.147F, -0.185F, Mth.DEG_TO_RAD * (-s.pitch * 17 - s.roll * 19));
			default -> new Matrix4f();
		};
	}

	/** The part of the canopy that opens, hinged behind the seat. */
	private static Matrix4f lifted(B2RenderState s) {
		return s.hatch <= 0 ? new Matrix4f() : about(0, 3.42F, -4.58F, 1, 0, 0, 40 * Mth.DEG_TO_RAD * smooth(s.hatch));
	}

	/** The hands of the pilot: stick and throttle. */
	private static Matrix4f hands(String name, B2RenderState s) {
		return switch (name) {
			case "stick" -> new Matrix4f().translate(0, 2.77F, -6.06F).rotateX(0.24F * s.pitch).rotateZ(-0.24F * s.roll).translate(0, -2.77F, 6.06F);
			case "throttle" -> about(-0.385F, 3.13F, -6.12F, 1, 0, 0, 0.42F - 0.84F * s.power);
			default -> new Matrix4f();
		};
	}

	private static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	private static Matrix4f about(float x, float y, float z, float ax, float ay, float az, float angle) {
		return new Matrix4f().translate(x, y, z).rotate(angle, new Vector3f(ax, ay, az).normalize()).translate(-x, -y, -z);
	}

	public void draw(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int colour, int light) {
		parts.forEach((name, part) -> {
			Matrix4f at = pose(name, s);
			if (at != null) B2Model.part(pose, out, part, at, part.quads, colour, light);
		});
	}

	/** The cockpit without its glass; the enemy brings a pilot of his own. */
	public void drawCockpit(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int light) {
		cockpit.forEach((name, part) -> {
			if (name.equals("hud") || name.equals("pilot") && !s.enemy) return;
			if (name.equals("ball")) ball(pose, out, part, s, 0xFFFFFFFF, light);
			else B2Model.part(pose, out, part, hands(name, s), part.quads, 0xFFFFFFFF, light);
		});
	}

	public void drawCockpitGlow(PoseStack.Pose pose, VertexConsumer out, B2RenderState s) {
		cockpit.forEach((name, part) -> {
			if (part.glow.length == 0 || name.equals("hud") || name.equals("pilot")) return;
			if (name.equals("ball")) ball(pose, out, part, s, 0xFFFFFFFF, 0xF000F0);
			else B2Model.part(pose, out, part, hands(name, s), part.glow, 0xFFFFFFFF, 0xF000F0);
		});
	}

	/** The artificial horizon: a round window behind which the picture of sky and ground turns and slides. */
	private static void ball(PoseStack.Pose pose, VertexConsumer out, ObjMesh.Part part, B2RenderState s, int colour, int light) {
		Vector3f nose = s.attitude.transform(new Vector3f(0, 0, -1)), wing = s.attitude.transform(new Vector3f(1, 0, 0)), roof = s.attitude.transform(new Vector3f(0, 1, 0));
		float bank = (float) Mth.atan2(-wing.y, roof.y), sin = Mth.sin(bank), cos = Mth.cos(bank), slide = Mth.clamp((float) Math.asin(Mth.clamp(nose.y, -1, 1)) * Mth.RAD_TO_DEG, -80, 80) * DEGREE;
		// all faces meet in the middle
		float mu = part.uv[part.quads[0] * 2], mv = part.uv[part.quads[0] * 2 + 1];
		for (int c : part.quads) {
			float x = (part.uv[c * 2] - mu) * SHEET, y = (mv - part.uv[c * 2 + 1]) * SHEET, side = x * cos + y * sin, up = y * cos - x * sin + slide;
			out.addVertex(pose, part.position[c * 3], part.position[c * 3 + 1], part.position[c * 3 + 2]).setColor(colour).setUv(mu + side / SHEET, mv - up / SHEET).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
					.setNormal(pose, part.normal[c * 3], part.normal[c * 3 + 1], part.normal[c * 3 + 2]);
		}
	}

	/** The number on the nose and the name on the fins. */
	public void drawMarks(PoseStack.Pose pose, VertexConsumer out, int colour, int light) {
		ObjMesh.Part marks = parts.get("marks");
		if (marks != null) B2Model.part(pose, out, marks, null, marks.quads, colour, light);
	}

	public void drawGlass(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int light) {
		ObjMesh.Part glass = parts.get("glass"), canopy = parts.get("canopy_glass");
		if (glass != null) B2Model.part(pose, out, glass, null, glass.quads, 0xFFFFFFFF, light);
		if (canopy != null) B2Model.part(pose, out, canopy, lifted(s), canopy.quads, 0xFFFFFFFF, light);
	}

	/** The pane of the head-up display. */
	public void drawPane(PoseStack.Pose pose, VertexConsumer out, int light) {
		ObjMesh.Part pane = cockpit.get("hud");
		if (pane != null) B2Model.part(pose, out, pane, null, pane.quads, 0xFFFFFFFF, light);
	}

	/** The nozzles glow with the thrust, the lights whenever somebody is aboard. */
	public void drawGlow(PoseStack.Pose pose, VertexConsumer out, B2RenderState s) {
		parts.forEach((name, part) -> {
			Matrix4f at = part.glow.length == 0 ? null : pose(name, s);
			float k = name.equals("body") ? Mth.clamp(s.power * 1.1F, 0, 1) : s.manned ? 1 : 0;
			if (at != null && k > 0.02F) B2Model.part(pose, out, part, at, part.glow, B2Model.grey(k * k), 0xF000F0);
		});
	}
}
