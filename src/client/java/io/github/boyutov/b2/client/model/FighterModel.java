package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2RenderState;
import io.github.boyutov.b2.world.Blasts;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The interceptor's mesh with its legs and elevons, the simple version for the distance and the pieces of wreckage. */
public final class FighterModel {
	public static final Identifier TEXTURE = B2Mod.id("textures/entity/fighter.png"), GLOW = B2Mod.id("textures/entity/fighter_e.png");
	/** Middle of the lights: left, right, tail. */
	public static final Vector3f[] LIGHTS = {new Vector3f(-7.36F, 2.66F, 5.65F), new Vector3f(7.36F, 2.66F, 5.65F), new Vector3f(0, 2.66F, 10.4F)};
	/** Where the rockets hang, the outer ones first. */
	public static final Vector3f[] RAILS = {new Vector3f(4.95F, 2.24F, 3.7F), new Vector3f(-4.95F, 2.24F, 3.7F), new Vector3f(3.35F, 2.21F, 2.9F), new Vector3f(-3.35F, 2.21F, 2.9F)};
	/** End of the nozzles; the other one is mirrored. */
	public static final Vector3f NOZZLE = new Vector3f(0.82F, 2.6F, 9.6F);

	private Map<String, ObjMesh.Part> parts = Map.of();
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
				B2Mod.LOG.error("The model of the interceptor could not be loaded", e);
			}
			instance = model;
		}
		return instance;
	}

	public static void forget() {
		instance = null;
	}

	private void load(ResourceManager resources) throws Exception {
		Map<String, ObjMesh.Part> read = B2Model.mesh(resources, "fighter.obj").parts;
		try (InputStream in = resources.open(GLOW); NativeImage image = NativeImage.read(in)) {
			for (ObjMesh.Part part : read.values()) part.glow = B2Model.glowing(part, image);
		}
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

	public boolean ready() {
		return !parts.isEmpty();
	}

	/** Place of a part in this frame, or null when it is folded away; the glass is drawn separately. */
	private static Matrix4f pose(String name, B2RenderState s) {
		float fold = Mth.clamp(s.gear, 0, 1) * Mth.DEG_TO_RAD * 94;
		return switch (name) {
			case "glass" -> null;
			case "gear_nose" -> s.gear >= 1 ? null : about(0, 2.35F, -6.2F, 1, 0, 0, -fold);
			case "gear_L" -> s.gear >= 1 ? null : about(-1.45F, 2.4F, 1.6F, 1, 0, 0, fold);
			case "gear_R" -> s.gear >= 1 ? null : about(1.45F, 2.4F, 1.6F, 1, 0, 0, fold);
			// nose up: trailing edges up; roll right: right edge up, left edge down
			case "elevon_L" -> about(-1.75F, 2.811F, 5.96F, 5.25F, 0.147F, 0.185F, Mth.DEG_TO_RAD * (-s.pitch * 17 + s.roll * 19));
			case "elevon_R" -> about(1.75F, 2.811F, 5.96F, 5.25F, -0.147F, -0.185F, Mth.DEG_TO_RAD * (-s.pitch * 17 - s.roll * 19));
			default -> new Matrix4f();
		};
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

	public void drawGlass(PoseStack.Pose pose, VertexConsumer out, int light) {
		ObjMesh.Part glass = parts.get("glass");
		if (glass != null) B2Model.part(pose, out, glass, null, glass.quads, 0xFFFFFFFF, light);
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
