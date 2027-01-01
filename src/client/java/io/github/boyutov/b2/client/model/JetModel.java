package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2RenderState;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.SukhoiEntity;
import io.github.boyutov.b2.world.Blasts;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A fighter's mesh with everything that moves, its cockpit, the simple version for the distance and the pieces of wreckage. */
public abstract class JetModel {
	/** Size of the cockpit's picture, and how many of its pixels the ball of the artificial horizon turns for one degree. */
	private static final float SHEET = 1024, DEGREE = 1.12F;
	private static final Identifier NORTH = B2Mod.id("textures/entity/fighter_north.png"), SOUTH = B2Mod.id("textures/entity/fighter_south.png");
	/** The picture of the first number, and how far to the right of it there is another one; see make_fighter.py. */
	private static final float NUMBER = 1 - 984 / 1024F, SECOND = 240 / 2048F;
	private static JetModel fighter, sukhoi;

	/** The paint, what shines by itself, and the same for the cockpit. */
	public final Identifier texture, glow, cockpitTexture, cockpitGlow;
	private final String name;
	/** Middle of the lights: left, right, tail. */
	public final Vector3f[] lights;
	/** Where the brake parachute hangs. */
	public final Vector3f tail;

	protected Map<String, ObjMesh.Part> parts = Map.of(), cockpit = Map.of();
	public ObjMesh.Part far;
	public final List<ObjMesh.Part> wreck = new ArrayList<>();

	protected JetModel(String name, Vector3f tail, Vector3f... lights) {
		this.name = name;
		this.tail = tail;
		this.lights = lights;
		texture = B2Mod.id("textures/entity/" + name + ".png");
		glow = B2Mod.id("textures/entity/" + name + "_e.png");
		cockpitTexture = B2Mod.id("textures/entity/" + name + "_cockpit.png");
		cockpitGlow = B2Mod.id("textures/entity/" + name + "_cockpit_e.png");
	}

	public static JetModel of(B2Entity aircraft) {
		return aircraft instanceof SukhoiEntity ? sukhoi() : fighter();
	}

	public static JetModel fighter() {
		if (fighter == null) fighter = read(new FighterModel());
		return fighter;
	}

	public static JetModel sukhoi() {
		if (sukhoi == null) sukhoi = read(new SukhoiModel());
		return sukhoi;
	}

	/** Reads both again. */
	public static void reload() {
		fighter = sukhoi = null;
		fighter();
		sukhoi();
	}

	private static JetModel read(JetModel model) {
		try {
			model.load(Minecraft.getInstance().getResourceManager());
		} catch (Exception e) {
			B2Mod.LOG.error("The model {} could not be loaded", model.name, e);
		}
		return model;
	}

	private void load(ResourceManager resources) throws IOException {
		Map<String, ObjMesh.Part> read = B2Model.mesh(resources, name + ".obj").parts;
		cockpit = shining(resources, B2Model.mesh(resources, name + "_cockpit.obj").parts, cockpitGlow);
		shining(resources, read, glow);
		far = B2Model.mesh(resources, name + "_far.obj").parts.get("body");
		scrap(read);
		while (wreck.size() < Blasts.SMALL_PIECES) wreck.add(wreck.get(4));
		wreck.replaceAll(ObjMesh.Part::centred);
		parts = read;
	}

	/** Fills {@link #wreck}: nose, left and right wing, tail, then smaller parts. */
	protected abstract void scrap(Map<String, ObjMesh.Part> read);

	protected static Map<String, ObjMesh.Part> shining(ResourceManager resources, Map<String, ObjMesh.Part> parts, Identifier picture) throws IOException {
		try (InputStream in = resources.open(picture); NativeImage image = NativeImage.read(in)) {
			for (ObjMesh.Part part : parts.values()) part.glow = B2Model.glowing(part, image);
		}
		return parts;
	}

	public boolean ready() {
		return !parts.isEmpty();
	}

	/** Place of a part in this frame, or null when it is folded away or drawn separately. */
	protected abstract Matrix4f pose(String name, B2RenderState s);

	/** The part of the canopy that opens. */
	protected abstract Matrix4f canopy(B2RenderState s);

	/** The hands of the pilot: stick and throttle. */
	protected abstract Matrix4f hands(String name, B2RenderState s);

	/** End of a nozzle and the direction in which the jet leaves it. @param side -1 left, 1 right */
	public abstract void jet(int side, B2RenderState s, Vector3f at, Vector3f direction);

	/** How brightly a part glows, 0..1: nozzles with the thrust, lights whenever somebody is aboard. */
	protected float shine(String name, B2RenderState s) {
		return name.equals("body") || name.startsWith("nozzle") ? Mth.clamp(s.power * 1.1F, 0, 1) : s.manned ? 1 : 0;
	}

	protected static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	/** A turn about an axis through a point, radians. */
	protected static Matrix4f about(float x, float y, float z, float ax, float ay, float az, float angle) {
		return new Matrix4f().translate(x, y, z).rotate(angle, new Vector3f(ax, ay, az).normalize()).translate(-x, -y, -z);
	}

	public void draw(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int colour, int light) {
		parts.forEach((name, part) -> {
			Matrix4f at = pose(name, s);
			if (at != null) B2Model.part(pose, out, part, at, part.quads, colour, light);
		});
	}

	/** The colours of a country of the story. @param paint as in {@link io.github.boyutov.b2.entity.JetEntity} */
	public Identifier skin(int paint) {
		return this != fighter || paint == 0 ? texture : paint == 1 ? NORTH : SOUTH;
	}

	/** The cockpit without its glass; whoever is not a player is a part of the model. */
	public void drawCockpit(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int light) {
		cockpit.forEach((name, part) -> {
			if (name.equals("hud") || name.equals("pilot") && !s.pilot) return;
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
	public void drawMarks(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int colour, int light) {
		ObjMesh.Part marks = parts.get("marks");
		if (marks == null) return;
		if (!s.second) {
			B2Model.part(pose, out, marks, null, marks.quads, colour, light);
			return;
		}
		for (int c : marks.quads) {
			float u = marks.uv[c * 2], v = marks.uv[c * 2 + 1];
			out.addVertex(pose, marks.position[c * 3], marks.position[c * 3 + 1], marks.position[c * 3 + 2]).setColor(colour).setUv(1 - v > NUMBER ? u + SECOND : u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
					.setNormal(pose, marks.normal[c * 3], marks.normal[c * 3 + 1], marks.normal[c * 3 + 2]);
		}
	}

	public void drawGlass(PoseStack.Pose pose, VertexConsumer out, B2RenderState s, int light) {
		ObjMesh.Part glass = parts.get("glass"), canopy = parts.get("canopy_glass");
		if (glass != null) B2Model.part(pose, out, glass, null, glass.quads, 0xFFFFFFFF, light);
		if (canopy != null) B2Model.part(pose, out, canopy, canopy(s), canopy.quads, 0xFFFFFFFF, light);
	}

	/** The pane of the head-up display. */
	public void drawPane(PoseStack.Pose pose, VertexConsumer out, int light) {
		ObjMesh.Part pane = cockpit.get("hud");
		if (pane != null) B2Model.part(pose, out, pane, null, pane.quads, 0xFFFFFFFF, light);
	}

	public void drawGlow(PoseStack.Pose pose, VertexConsumer out, B2RenderState s) {
		parts.forEach((name, part) -> {
			Matrix4f at = part.glow.length == 0 ? null : pose(name, s);
			float k = shine(name, s);
			if (at != null && k > 0.02F) B2Model.part(pose, out, part, at, part.glow, B2Model.grey(k * k), 0xF000F0);
		});
	}
}
