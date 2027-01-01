package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2RenderState;
import io.github.boyutov.b2.entity.HeavyEntity;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The airliner, the bomber of the south and the one without a cockpit. */
public final class HeavyModel {
	private static final Map<HeavyEntity.Kind, HeavyModel> ALL = new EnumMap<>(HeavyEntity.Kind.class);

	public final Identifier texture, glow;
	/** Wingspan, height of the body and length. */
	public final Vector3fc size;
	/** Middle of the lights: left, right, tail; the flashing one on the back. */
	public final Vector3f[] lights;
	/** End of the right engine. */
	public final Vector3f nozzle;
	public final float flame;
	private final String name;
	private Map<String, ObjMesh.Part> parts = Map.of();
	public ObjMesh.Part far;

	private HeavyModel(HeavyEntity.Kind kind) {
		name = kind.name().toLowerCase(Locale.ROOT);
		texture = B2Mod.id("textures/entity/" + name + ".png");
		glow = B2Mod.id("textures/entity/" + name + "_e.png");
		size = switch (kind) {
			case LINER -> new Vector3f(33, 3.9F, 33);
			case RAIDER -> new Vector3f(28, 2.6F, 28);
			case NEMO -> new Vector3f(17, 1.6F, 10);
		};
		lights = switch (kind) {
			case LINER -> new Vector3f[] {new Vector3f(-15.9F, 3.62F, 4.7F), new Vector3f(15.9F, 3.62F, 4.7F), new Vector3f(0, 4.75F, 16.4F), new Vector3f(0, 5.95F, -1)};
			case RAIDER -> new Vector3f[] {new Vector3f(-13.95F, 2.78F, 6.2F), new Vector3f(13.95F, 2.78F, 6.2F), new Vector3f(0, 9, 14.6F), null};
			case NEMO -> new Vector3f[] {};
		};
		nozzle = switch (kind) {
			case LINER -> new Vector3f(5.5F, 1.62F, 0.4F);
			case RAIDER -> new Vector3f(1.86F, 2.98F, 5.9F);
			case NEMO -> new Vector3f(0.75F, 2.3F, 2.5F);
		};
		flame = kind == HeavyEntity.Kind.RAIDER ? 1 : 0;
	}

	public static HeavyModel of(HeavyEntity.Kind kind) {
		return ALL.computeIfAbsent(kind, k -> {
			HeavyModel model = new HeavyModel(k);
			try {
				model.load(Minecraft.getInstance().getResourceManager());
			} catch (Exception e) {
				B2Mod.LOG.error("The model {} could not be loaded", model.name, e);
			}
			return model;
		});
	}

	public static void forget() {
		ALL.clear();
	}

	private void load(ResourceManager resources) throws IOException {
		far = B2Model.mesh(resources, name + "_far.obj").parts.get("body");
		parts = JetModel.shining(resources, B2Model.mesh(resources, name + ".obj").parts, glow);
	}

	public boolean ready() {
		return !parts.isEmpty();
	}

	/** Place of a part, or null when it is put away. */
	private static Matrix4f pose(String part, B2RenderState s) {
		// 1 means that the wheels are up
		if (part.equals("gear")) return s.gear > 0.97F ? null : new Matrix4f().translate(0, s.gear * 1.5F, 0);
		if (part.startsWith("door_")) {
			float side = part.endsWith("L") ? -1 : 1, open = s.open * s.open * (3 - 2 * s.open);
			return new Matrix4f().translate(side * 0.71F, 1.3F, 0).rotateZ(side * -open * 1.75F).translate(-side * 0.71F, -1.3F, 0);
		}
		if (part.equals("eye") && s.open < 0.02F) return null;
		return new Matrix4f();
	}

	private static float shine(String part, B2RenderState s) {
		if (part.equals("eye")) return s.open;
		// the joints of the one without a cockpit light up when it opens
		if (!s.manned && part.equals("body")) return s.open * 0.8F;
		if (part.equals("beacon")) return s.beacon;
		return s.manned ? 1 : 0;
	}

	public void draw(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int colour, int light) {
		parts.forEach((name, part) -> {
			Matrix4f at = pose(name, s);
			if (at != null) B2Model.part(pose, out, part, at, part.quads, colour, light);
		});
	}

	public void drawGlow(PoseStack.Pose pose, VertexConsumer out, B2RenderState s) {
		parts.forEach((name, part) -> {
			Matrix4f at = part.glow.length == 0 ? null : pose(name, s);
			float k = shine(name, s);
			if (at != null && k > 0.02F) B2Model.part(pose, out, part, at, part.glow, B2Model.grey(k), 0xF000F0);
		});
	}
}
