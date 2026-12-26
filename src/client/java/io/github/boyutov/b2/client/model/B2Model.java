package io.github.boyutov.b2.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2RenderState;
import io.github.boyutov.b2.world.Blasts;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The aircraft's mesh with its hinges, the two simple versions for the distance, one bomb, the rocket and the pieces of wreckage. */
public final class B2Model {
	public static final Identifier TEXTURE = B2Mod.id("textures/entity/b2.png");
	public static final Identifier GLOW = B2Mod.id("textures/entity/b2_e.png");
	public static final Identifier ROCKET = B2Mod.id("textures/entity/rocket.png");

	private enum Kind { FIXED, HINGE, FOLLOW, CONTROL, WHEEL, ROTARY }

	private static final class Joint {
		ObjMesh.Part part;
		int parent = -1;
		Kind kind = Kind.FIXED;
		String group = "";
		final Vector3f pivot = new Vector3f(), axis = new Vector3f(1, 0, 0);
		float from, to, radius = 0.5F;
		float[] angles;
		int store = -1;
		boolean left;
	}

	private final List<Joint> joints = new ArrayList<>();
	public ObjMesh.Part near, far, bomb, rocket;
	public final List<ObjMesh.Part> wreck = new ArrayList<>();
	/** Middle of the lights: left, right, tail, top, bottom. */
	public final Vector3f[] lights = new Vector3f[5];
	private static float[] scratch = new float[0];

	private static B2Model instance;

	/** Loads the model on first use and again after the resources were reloaded. */
	public static B2Model get(ResourceManager resources) {
		if (instance == null) {
			B2Model model = new B2Model();
			try {
				model.load(resources);
			} catch (Exception e) {
				B2Mod.LOG.error("The aircraft model could not be loaded", e);
			}
			instance = model;
		}
		return instance;
	}

	public static void forget() {
		instance = null;
	}

	static ObjMesh mesh(ResourceManager resources, String name) throws IOException {
		try (BufferedReader reader = resources.openAsReader(B2Mod.id("meshes/" + name))) {
			return ObjMesh.read(reader);
		}
	}

	private void load(ResourceManager resources) throws IOException {
		ObjMesh mesh = mesh(resources, "b2.obj");
		try (InputStream in = resources.open(GLOW); NativeImage image = NativeImage.read(in)) {
			for (ObjMesh.Part part : mesh.parts.values()) part.glow = glowing(part, image);
		}
		JsonObject rig;
		try (BufferedReader reader = resources.openAsReader(B2Mod.id("meshes/b2_rig.json"))) {
			rig = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("parts");
		}
		List<String> names = new ArrayList<>(mesh.parts.keySet());
		// parents first, so that one pass is enough every frame
		names.sort(java.util.Comparator.comparingInt((ToIntFunction<String>) n -> depth(rig, n)));
		for (String name : names) {
			Joint joint = new Joint();
			joint.part = mesh.parts.get(name);
			joint.left = name.contains("_L");
			if (name.startsWith("store_")) joint.store = (joint.left ? 8 : 0) + name.charAt(name.length() - 1) - '0';
			JsonObject o = rig.getAsJsonObject(name);
			if (o != null) {
				if (o.has("parent") && !o.get("parent").isJsonNull()) joint.parent = names.indexOf(o.get("parent").getAsString());
				if (o.has("group")) joint.group = o.get("group").getAsString();
				vector(o, "pivot", joint.pivot);
				vector(o, "axis", joint.axis);
				if (o.has("radius")) joint.radius = o.get("radius").getAsFloat();
				switch (o.get("type").getAsString()) {
					case "hinge" -> {
						joint.kind = Kind.HINGE;
						joint.from = o.get("angle_at_0").getAsFloat();
						joint.to = o.get("angle_at_1").getAsFloat();
					}
					case "control" -> {
						joint.kind = Kind.CONTROL;
						joint.from = o.get("min").getAsFloat();
						joint.to = o.get("max").getAsFloat();
					}
					case "follow" -> {
						joint.kind = Kind.FOLLOW;
						JsonArray a = o.getAsJsonArray("angles_by_gear");
						joint.angles = new float[a.size()];
						for (int i = 0; i < a.size(); i++) joint.angles[i] = a.get(i).getAsFloat();
					}
					case "wheel" -> joint.kind = Kind.WHEEL;
					case "rotary" -> joint.kind = Kind.ROTARY;
					default -> { }
				}
			}
			joints.add(joint);
		}
		near = mesh(resources, "b2_lod1.obj").parts.values().iterator().next();
		far = mesh(resources, "b2_lod2.obj").parts.values().iterator().next();
		bomb = mesh.parts.get("store_R_0").centred();
		rocket = mesh(resources, "rocket.obj").parts.get("rocket");
		String[] lamps = {"light_nav_L", "light_nav_R", "light_tail", "light_beacon_top", "light_beacon_bot"};
		for (int i = 0; i < lamps.length; i++) {
			float[] c = mesh.parts.get(lamps[i]).centre();
			lights[i] = new Vector3f(c);
		}
		breakUp(mesh);
	}

	private static int depth(JsonObject rig, String name) {
		int d = 0;
		for (JsonObject o = rig.getAsJsonObject(name); o != null && o.has("parent") && !o.get("parent").isJsonNull() && d < 8; d++) o = rig.getAsJsonObject(o.get("parent").getAsString());
		return d;
	}

	private static void vector(JsonObject o, String key, Vector3f out) {
		if (!o.has(key)) return;
		JsonArray a = o.getAsJsonArray(key);
		out.set(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
	}

	/** Faces with light-emitting pixels, so that the second, full-bright pass only draws those. */
	static int[] glowing(ObjMesh.Part part, NativeImage image) {
		int w = image.getWidth(), h = image.getHeight(), n = 0;
		int[] out = new int[part.quads.length];
		for (int q = 0; q < part.quads.length; q += 4) {
			boolean lit = false;
			for (int s = 0; s <= 6 && !lit; s++) {
				for (int t = 0; t <= 6 && !lit; t++) {
					float a = s / 6F, b = t / 6F, u = 0, v = 0;
					float[] k = {(1 - a) * (1 - b), a * (1 - b), a * b, (1 - a) * b};
					for (int c = 0; c < 4; c++) {
						u += k[c] * part.uv[part.quads[q + c] * 2];
						v += k[c] * part.uv[part.quads[q + c] * 2 + 1];
					}
					int p = image.getPixel(Mth.clamp((int) (u * w), 0, w - 1), Mth.clamp((int) (v * h), 0, h - 1));
					lit = (p >>> 24) > 12 && Math.max(p >> 16 & 255, Math.max(p >> 8 & 255, p & 255)) > 14;
				}
			}
			if (lit) for (int c = 0; c < 4; c++) out[n++] = part.quads[q + c];
		}
		return java.util.Arrays.copyOf(out, n);
	}

	/** Cuts the airframe along ragged lines and adds a few loose parts. */
	private void breakUp(ObjMesh mesh) {
		ObjMesh.Part body = mesh.parts.get("body");
		wreck.add(body.cut("wing_left", p -> p[0] < -7.5));
		wreck.add(body.cut("wing_right", p -> p[0] > 7.5));
		wreck.add(body.cut("nose", p -> Math.abs(p[0]) <= 7.5 && p[2] < -3.5));
		wreck.add(body.cut("tail", p -> Math.abs(p[0]) <= 7.5 && p[2] >= -3.5));
		for (String name : new String[] {"gear_main_L", "gear_main_R", "gear_nose", "elevon_mid_L", "elevon_inner_R", "door_main_L", "door_bay_R_inner", "launcher_L", "wheels_main_front_R", "rudder_upper_L", "door_bay_L_outer", "wheels_nose"}) {
			ObjMesh.Part part = mesh.parts.get(name);
			if (part != null) wreck.add(part);
		}
		while (wreck.size() < Blasts.PIECES) wreck.add(wreck.get(4 + wreck.size() % 4));
		wreck.replaceAll(ObjMesh.Part::centred);
	}

	// ---- posing ------------------------------------------------------------------------------------------------------------

	/** Places every visible part for one frame; hidden parts stay null. */
	public Matrix4f[] pose(B2RenderState s) {
		Matrix4f[] poses = new Matrix4f[joints.size()];
		for (int i = 0; i < poses.length; i++) {
			Joint j = joints.get(i);
			Matrix4f parent = j.parent >= 0 ? poses[j.parent] : null;
			if (j.parent >= 0 && parent == null || !visible(j, s)) continue;
			Matrix4f m = parent == null ? new Matrix4f() : new Matrix4f(parent);
			float angle = angle(j, s);
			if (j.kind == Kind.WHEEL && j.part.name.equals("wheels_nose")) m.translate(j.pivot).rotateY(-s.steering).translate(-j.pivot.x, -j.pivot.y, -j.pivot.z);
			if (angle != 0) m.translate(j.pivot).rotate(angle * Mth.DEG_TO_RAD, j.axis).translate(-j.pivot.x, -j.pivot.y, -j.pivot.z);
			poses[i] = m;
		}
		return poses;
	}

	private static boolean visible(Joint j, B2RenderState s) {
		String n = j.part.name;
		if (j.store >= 0) return s.bay > 0 && (s.stores >> j.store & 1) != 0;
		if (n.startsWith("launcher") || n.equals("interior_bomb_bay")) return s.bay > 0;
		if (n.startsWith("gear") || n.startsWith("wheels") || n.startsWith("truck") || n.startsWith("brace") || n.equals("interior_gear_wells")) return s.gear < 1;
		return switch (n) {
			case "interior_crew_well" -> s.hatch > 0;
			case "ladder" -> s.hatch > 0.6F;
			case "glass" -> false;    // drawn last, see through
			case "cockpit" -> s.distance < 90;
			default -> true;
		};
	}

	private static float angle(Joint j, B2RenderState s) {
		float swing = Mth.clamp(s.gear / 0.78F, 0, 1), doors = 1 - Mth.clamp((s.gear - 0.74F) / 0.26F, 0, 1);
		float side = j.left ? -1 : 1;
		return switch (j.kind) {
			case HINGE -> Mth.lerp(switch (j.group) {
				case "gear" -> swing;
				case "gear_doors" -> doors;
				case "bomb_bay" -> smooth(s.bay);
				case "aux_inlets" -> smooth(s.aux);
				case "crew_hatch" -> smooth(s.hatch);
				case "split_rudder" -> Mth.clamp(smooth(s.brake) * 0.92F + Math.max(0, side * s.yaw) * 0.45F + (s.gear >= 1 ? 0.05F : 0), 0, 1);
				default -> 0F;
			}, j.from, j.to);
			case FOLLOW -> {
				float t = swing * (j.angles.length - 1);
				int k = Math.min((int) t, j.angles.length - 2);
				yield j.angles[k] + Mth.wrapDegrees(j.angles[k + 1] - j.angles[k]) * (t - k);
			}
			// nose up: trailing edges up; roll right: right edge up, left edge down
			case CONTROL -> j.part.name.equals("glas") ? Mth.clamp(-s.pitch * 13, j.from, j.to) : Mth.clamp(-s.pitch * 17 - side * s.roll * 21, j.from, j.to);
			case WHEEL -> -s.wheels * 0.5F / j.radius * Mth.RAD_TO_DEG % 360;
			case ROTARY -> j.left ? s.launcherLeft : s.launcherRight;
			case FIXED -> 0;
		};
	}

	private static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	// ---- drawing --------------------------------------------------------------------------------------------------------------

	public void draw(PoseStack.Pose pose, VertexConsumer out, Matrix4f[] poses, int colour, int light) {
		for (int i = 0; i < poses.length; i++) {
			if (poses[i] != null) part(pose, out, joints.get(i).part, poses[i], joints.get(i).part.quads, colour, light);
		}
	}

	public void drawGlass(PoseStack.Pose pose, VertexConsumer out, int colour, int light) {
		for (Joint j : joints) if (j.part.name.equals("glass")) part(pose, out, j.part, null, j.part.quads, colour, light);
	}

	public void drawGlow(PoseStack.Pose pose, VertexConsumer out, Matrix4f[] poses, B2RenderState s) {
		for (int i = 0; i < poses.length; i++) {
			ObjMesh.Part p = joints.get(i).part;
			if (poses[i] == null || p.glow.length == 0) continue;
			float k = switch (p.name) {
				case "body" -> Mth.clamp(s.power * 1.15F, 0, 1) * Mth.clamp(s.power * 1.15F, 0, 1);
				case "cockpit" -> s.manned ? 1 : 0.18F;
				case "light_beacon_top", "light_beacon_bot" -> s.beacon;
				default -> s.manned ? 1 : 0;
			};
			if (k > 0.02F) part(pose, out, p, poses[i], p.glow, grey(k), 0xF000F0);
		}
	}

	public static int grey(float k) {
		int g = Mth.clamp((int) (k * 255), 0, 255);
		return 0xFF000000 | g << 16 | g << 8 | g;
	}

	private static int darker(int colour, float k) {
		return colour & 0xFF000000 | (int) ((colour >> 16 & 255) * k) << 16 | (int) ((colour >> 8 & 255) * k) << 8 | (int) ((colour & 255) * k);
	}

	/** Transforms a part and writes its faces. Each vertex is transformed once, however many faces share it. */
	public static synchronized void part(PoseStack.Pose pose, VertexConsumer out, ObjMesh.Part p, Matrix4f local, int[] quads, int colour, int light) {
		Matrix4f m = new Matrix4f(pose.pose());
		if (local != null) m.mul(local);
		int n = p.vertices();
		if (scratch.length < n * 6) scratch = new float[n * 6];
		float[] s = scratch;
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		float[] v = p.position, w = p.normal;
		for (int i = 0, a = 0, b = 0; i < n; i++, a += 3, b += 6) {
			float x = v[a], y = v[a + 1], z = v[a + 2];
			s[b] = m00 * x + m10 * y + m20 * z + m30;
			s[b + 1] = m01 * x + m11 * y + m21 * z + m31;
			s[b + 2] = m02 * x + m12 * y + m22 * z + m32;
			x = w[a];
			y = w[a + 1];
			z = w[a + 2];
			s[b + 3] = m00 * x + m10 * y + m20 * z;
			s[b + 4] = m01 * x + m11 * y + m21 * z;
			s[b + 5] = m02 * x + m12 * y + m22 * z;
		}
		int overlay = OverlayTexture.NO_OVERLAY;
		float[] shade = light == 0xF000F0 ? null : p.shade;
		for (int c : quads) {
			int b = c * 6;
			out.addVertex(s[b], s[b + 1], s[b + 2], shade == null ? colour : darker(colour, shade[c]), p.uv[c * 2], p.uv[c * 2 + 1], overlay, light, s[b + 3], s[b + 4], s[b + 5]);
		}
	}
}
