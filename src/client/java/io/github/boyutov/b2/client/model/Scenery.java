package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.entity.SetEntity;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The rooms in which scenes play while everybody is in the air. They are made of boxes with the pictures of blocks on them, and the light of their lamps is
 * worked out once for every corner. Blocks: x to the right, y up, z to the back.
 */
public final class Scenery {
	/** A lamp. @param main it goes out when the current fails, @param power how bright it is one block away */
	public record Lamp(float x, float y, float z, float r, float g, float b, float power, boolean main) {
	}

	/** Corners: place, picture, normal; light of the lamps that can fail and of those that cannot. */
	public static final class Mesh {
		private final List<float[]> corners = new ArrayList<>();
	}

	/** Edge of the pieces into which every side is cut, so that the light can change on it. */
	private static final float CELL = 0.25F;
	private static final Map<SetEntity.Kind, Scenery> ALL = new EnumMap<>(SetEntity.Kind.class);

	public final List<Lamp> lamps = new ArrayList<>();
	public final Vector3f around;
	private final Map<Identifier, Mesh> meshes = new LinkedHashMap<>();
	private Matrix4f at = new Matrix4f();

	private Scenery(float r, float g, float b) {
		around = new Vector3f(r, g, b);
	}

	public static Scenery of(SetEntity.Kind kind) {
		return ALL.computeIfAbsent(kind, k -> switch (k) {
			case CABIN -> cabin();
			case RADAR -> radar();
			case BOMBER -> bomber();
		});
	}

	public Map<Identifier, Mesh> meshes() {
		return meshes;
	}

	private static Identifier block(String name) {
		return Identifier.withDefaultNamespace("textures/block/" + name + ".png");
	}

	// ---- building ----------------------------------------------------------------------------------------------------------------------

	private Scenery lamp(double x, double y, double z, int colour, double power, boolean main) {
		lamps.add(new Lamp((float) x, (float) y, (float) z, (colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F, (colour & 255) / 255F, (float) power, main));
		return this;
	}

	/** Everything that follows is turned about a point, degrees. */
	private void turn(double x, double y, double z, double ax, double ay, double az) {
		at = new Matrix4f().translate((float) x, (float) y, (float) z).rotateY((float) Math.toRadians(ay)).rotateX((float) Math.toRadians(ax)).rotateZ((float) Math.toRadians(az)).translate((float) -x, (float) -y, (float) -z);
	}

	private void straight() {
		at = new Matrix4f();
	}

	/** @param colour tint of the picture, @param glow 0 lit by the lamps, 1 shines by itself */
	private void box(double x0, double y0, double z0, double x1, double y1, double z1, String picture, int colour, double glow) {
		Mesh m = meshes.computeIfAbsent(block(picture), k -> new Mesh());
		float[] a = {(float) x0, (float) y0, (float) z0}, b = {(float) x1, (float) y1, (float) z1};
		for (int axis = 0; axis < 3; axis++) for (int side = 0; side < 2; side++) {
			int u = axis == 0 ? 2 : 0, v = axis == 1 ? 2 : 1;
			float w = b[u] - a[u], h = b[v] - a[v];
			if (w < 1e-4F || h < 1e-4F) continue;
			int nu = Math.max(1, (int) Math.ceil(w / CELL - 1e-3)), nv = Math.max(1, (int) Math.ceil(h / CELL - 1e-3));
			for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
				float[][] c = new float[4][3];
				float[][] t = new float[4][2];
				float u0 = Mth.frac(a[u] + i * CELL + 64.001F), v0 = Mth.frac(a[v] + j * CELL + 64.001F);
				for (int k = 0; k < 4; k++) {
					int du = k == 1 || k == 2 ? 1 : 0, dv = k > 1 ? 1 : 0;
					c[k][axis] = side == 0 ? a[axis] : b[axis];
					c[k][u] = Math.min(b[u], a[u] + (i + du) * CELL);
					c[k][v] = Math.min(b[v], a[v] + (j + dv) * CELL);
					float pu = u0 + (c[k][u] - a[u] - i * CELL), pv = v0 + (c[k][v] - a[v] - j * CELL);
					t[k][0] = pu > 1 ? 2 - pu : pu;
					t[k][1] = 1 - (pv > 1 ? 2 - pv : pv);
				}
				Vector3f n = new Vector3f();
				n.setComponent(axis, side == 0 ? -1 : 1);
				piece(m, c, t, n, colour, (float) glow);
			}
		}
	}

	private void box(double x0, double y0, double z0, double x1, double y1, double z1, String picture, int colour) {
		box(x0, y0, z0, x1, y1, z1, picture, colour, 0);
	}

	private void piece(Mesh m, float[][] c, float[][] t, Vector3f normal, int colour, float glow) {
		Vector3f n = at.transformDirection(new Vector3f(normal)), p = new Vector3f();
		float r = (colour >> 16 & 255) / 255F, g = (colour >> 8 & 255) / 255F, b = (colour & 255) / 255F;
		for (int k = 0; k < 4; k++) {
			at.transformPosition(p.set(c[k][0], c[k][1], c[k][2]));
			Vector3f main = new Vector3f(), rest = new Vector3f(around).mul(1 + 0.18F * n.y);
			if (glow > 0) rest.set(1, 1, 1).mul(glow);
			else for (Lamp l : lamps) {
				float k2 = fall(l, p, n, 0.18F);
				(l.main ? main : rest).add(l.r * k2, l.g * k2, l.b * k2);
			}
			m.corners.add(new float[] {p.x, p.y, p.z, t[k][0], t[k][1], n.x, n.y, n.z, main.x * r, main.y * g, main.z * b, rest.x * r, rest.y * g, rest.z * b});
		}
	}

	/** How much of a lamp falls on a surface. @param wrap how far it reaches around */
	public static float fall(Lamp l, Vector3f p, Vector3f n, float wrap) {
		float x = l.x - p.x, y = l.y - p.y, z = l.z - p.z, far = (float) Math.sqrt(x * x + y * y + z * z) + 1e-3F, k = (x * n.x + y * n.y + z * n.z) / far;
		k = (k + wrap) / (1 + wrap);
		return k <= 0 ? 0 : k * l.power * 2 / (1 + far * far);
	}

	// ---- drawing ------------------------------------------------------------------------------------------------------------------------

	/** @param current how bright the lamps burn that can fail */
	public static void draw(PoseStack.Pose pose, VertexConsumer out, Mesh mesh, float current) {
		for (float[] c : mesh.corners) {
			int r = Mth.clamp((int) ((c[8] * current + c[11]) * 255), 0, 255), g = Mth.clamp((int) ((c[9] * current + c[12]) * 255), 0, 255), b = Mth.clamp((int) ((c[10] * current + c[13]) * 255), 0, 255);
			out.addVertex(pose, c[0], c[1], c[2]).setColor(0xFF000000 | r << 16 | g << 8 | b).setUv(c[3], c[4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, c[5], c[6], c[7]);
		}
	}

	// ---- the cabin of the airliner ---------------------------------------------------------------------------------------------------------

	/** Rows of seats, and the middle of the windows beside them. */
	public static final float PITCH = 1.15F, WINDOW_Y = 1.42F, WALL = -1.72F;

	private static Scenery cabin() {
		Scenery s = new Scenery(0.085F, 0.095F, 0.125F);
		// reading lamps over the third row, the strip along the ceiling, and a little moonlight from the windows
		s.lamp(-0.95, 1.98, -0.25, 0xFFD9A0, 0.85, true).lamp(-0.3, 2.25, -2.6, 0xFFE2B8, 0.34, true).lamp(-0.3, 2.25, 2.4, 0xFFE2B8, 0.34, true).lamp(1.7, 2.0, -1.0, 0xFFD9A0, 0.50, true).lamp(WALL + 0.1, 1.3, 0.3, 0x7FA0D8, 0.16, false).lamp(WALL + 0.1, 1.3, -1.6, 0x7FA0D8, 0.16, false);
		String wall = "white_concrete", dark = "gray_concrete";
		int plastic = 0xE8E4DA;
		// floor, ceiling, the other side
		s.box(-1.9, -0.06, -4.6, 2.9, 0, 4.2, "blue_wool", 0x8C93AE);
		s.box(-0.35, 0.001, -4.6, 0.35, 0.004, 4.2, "gray_wool", 0xB0B0BE);
		s.box(-1.9, 2.42, -4.6, 2.9, 2.5, 4.2, wall, plastic);
		s.box(-0.5, 2.38, -4.6, 0.5, 2.42, 4.2, wall, 0xFFF6E4, 0.42);
		for (int side = -1; side <= 1; side += 2) {
			double w = side < 0 ? WALL : 2.72;
			double x0 = side < 0 ? w - 0.16 : w, x1 = side < 0 ? w : w + 0.16;
			s.box(x0, 0, -4.6, x1, WINDOW_Y - 0.30, 4.2, wall, plastic);
			s.box(x0, WINDOW_Y + 0.30, -4.6, x1, 2.42, 4.2, wall, plastic);
			for (double z = -4 * PITCH + 0.05; z < 4.2; z += PITCH) {
				s.box(x0, WINDOW_Y - 0.30, z + 0.21, x1, WINDOW_Y + 0.30, z + PITCH - 0.21, wall, plastic);
				// a frame with round corners
				double in = side < 0 ? w : w - 0.03, to = side < 0 ? w + 0.03 : w;
				s.box(in, WINDOW_Y - 0.36, z - 0.27, to, WINDOW_Y - 0.28, z + 0.27, "quartz_block_bottom", 0xFFFFFF);
				s.box(in, WINDOW_Y + 0.28, z - 0.27, to, WINDOW_Y + 0.36, z + 0.27, "quartz_block_bottom", 0xFFFFFF);
				s.box(in, WINDOW_Y - 0.30, z - 0.27, to, WINDOW_Y + 0.30, z - 0.19, "quartz_block_bottom", 0xFFFFFF);
				s.box(in, WINDOW_Y - 0.30, z + 0.19, to, WINDOW_Y + 0.30, z + 0.27, "quartz_block_bottom", 0xFFFFFF);
				for (int cy = -1; cy <= 1; cy += 2) for (int cz = -1; cz <= 1; cz += 2) s.box(in, WINDOW_Y + cy * 0.24 - 0.05, z + cz * 0.155 - 0.045, to - 0.01 * side, WINDOW_Y + cy * 0.24 + 0.05, z + cz * 0.155 + 0.045, "quartz_block_bottom", 0xF4F4F4);
				// a shade that is half pulled down in one of them
				if (side > 0) s.box(w - 0.02, WINDOW_Y + 0.02, z - 0.2, w - 0.005, WINDOW_Y + 0.3, z + 0.2, wall, 0xD8D4C8);
			}
			// lockers, a rail for the hands, lamps in their underside
			double l0 = side < 0 ? w : w - 0.85, l1 = side < 0 ? w + 0.85 : w;
			s.box(l0, 1.96, -4.6, l1, 2.36, 4.2, wall, 0xF2EEE4);
			s.box(side < 0 ? l1 : l0 - 0.03, 1.98, -4.6, side < 0 ? l1 + 0.03 : l0, 2.04, 4.2, dark, 0xA8ACB4);
			for (double z = -4.6; z < 4.2; z += 1.5) s.box(side < 0 ? l1 - 0.004 : l0 - 0.004, 2.04, z, side < 0 ? l1 + 0.006 : l0 + 0.004, 2.36, z + 0.02, dark, 0x70747C);
			for (int row = -3; row <= 2; row++) s.box((l0 + l1) / 2 - 0.05, 1.945, row * PITCH - 0.05, (l0 + l1) / 2 + 0.05, 1.962, row * PITCH + 0.05, wall, 0xFFF0CC, row == 0 && side < 0 || row == -1 && side > 0 ? 1 : 0.20);
		}
		// nobody sits in front of her: there is a table instead
		for (int row = -3; row <= 2; row++) for (int i = 0; i < 4; i++) if (row != -1 || i > 1) s.seat(i < 2 ? -1.28 + i * 0.66 : 1.62 + (i - 2) * 0.66, row * PITCH + 0.12);
		// a table in front of her, with the treaty and a glass of tea
		s.box(-1.70, 0.72, -1.25, -0.72, 0.76, -0.44, "spruce_planks", 0xB49A80);
		s.box(-1.25, 0, -0.95, -1.15, 0.72, -0.78, "gray_concrete", 0x8A8E96);
		s.turn(-1.0, 0.77, -0.95, 0, -24, 0);
		for (int i = 0; i < 3; i++) s.box(-1.14 + i * 0.02, 0.76 + i * 0.012, -1.12 + i * 0.01, -0.90 + i * 0.02, 0.772 + i * 0.012, -0.80 + i * 0.01, "white_wool", 0xF8F4E8 - i * 0x080808);
		s.straight();
		s.turn(-1.34, 0.77, -0.62, 0, 12, 0);
		s.box(-1.46, 0.766, -0.77, -1.22, 0.79, -0.46, "white_wool", 0xFFFDF4);
		s.box(-1.43, 0.79, -0.73, -1.25, 0.7915, -0.72, "black_wool", 0x707070);
		for (int i = 0; i < 6; i++) s.box(-1.43, 0.79, -0.69 + i * 0.034, -1.25 - (i == 3 ? 0.06 : 0), 0.7915, -0.68 + i * 0.034, "black_wool", 0x909090);
		s.straight();
		s.box(-1.125, 0.765, -0.60, -1.055, 0.87, -0.53, "orange_stained_glass", 0xC46A1E, 0.34);
		s.box(-1.135, 0.765, -0.61, -1.045, 0.80, -0.52, "iron_block", 0xFFFFFF);
		s.box(-1.045, 0.78, -0.575, -1.015, 0.84, -0.555, "iron_block", 0xFFFFFF);
		// the wall in front with its door, and the curtain at the back
		s.box(-1.9, 0, -4.7, -0.55, 2.42, -4.6, wall, 0xDCD8CE);
		s.box(0.55, 0, -4.7, 2.9, 2.42, -4.6, wall, 0xDCD8CE);
		s.box(-0.55, 0, -4.72, 0.55, 2.42, -4.66, "stripped_dark_oak_log", 0x9A8A78);
		s.box(-0.16, 2.12, -4.655, 0.16, 2.24, -4.645, wall, 0x58E08A, 0.9);
		for (double x = -1.9; x < 2.9; x += 0.3) s.box(x, 0, 4.15 + ((int) Math.round(x * 10) & 1) * 0.05, x + 0.3, 2.42, 4.25, "blue_wool", 0x6A76A0);
		return s;
	}

	private void seat(double x, double z) {
		String cloth = "brown_wool";
		int c = 0xD9C6A6;
		turn(x, 0.42, z + 0.22, 9, 0, 0);
		box(x - 0.27, 0.40, z + 0.20, x + 0.27, 1.12, z + 0.34, cloth, c);
		box(x - 0.22, 1.10, z + 0.19, x + 0.22, 1.40, z + 0.32, cloth, c);
		box(x - 0.20, 1.16, z + 0.18, x + 0.20, 1.41, z + 0.195, "white_wool", 0xFFFFFF);
		straight();
		box(x - 0.27, 0.30, z - 0.30, x + 0.27, 0.45, z + 0.26, cloth, c);
		box(x - 0.24, 0, z - 0.24, x + 0.24, 0.30, z - 0.16, "gray_concrete", 0x8A8E96);
		box(x - 0.345, 0.30, z - 0.26, x - 0.285, 0.66, z + 0.30, "gray_concrete", 0xB0B4BC);
		box(x + 0.285, 0.30, z - 0.26, x + 0.345, 0.66, z + 0.30, "gray_concrete", 0xB0B4BC);
	}

	// ---- below the tower --------------------------------------------------------------------------------------------------------------------

	/** Middle and size of the screen, and how far it leans back, degrees. */
	public static final float SCREEN_Y = 0.98F, SCREEN_Z = -0.76F, SCREEN = 0.29F, LEAN = -34;

	private static Scenery radar() {
		Scenery s = new Scenery(0.042F, 0.050F, 0.066F);
		s.lamp(0, 1.14, -0.56, 0x5CFF9C, 0.40, true).lamp(1.15, 1.45, -0.75, 0xFFB45E, 0.30, true).lamp(-1.9, 1.7, 1.6, 0x6C8CD0, 0.30, false).lamp(-0.72, 1.12, -0.45, 0xFF8A4A, 0.05, false);
		String metal = "gray_concrete", wall = "light_gray_concrete";
		s.box(-2.6, -0.05, -2.4, 2.6, 0, 2.6, "polished_andesite", 0x9A9A9A);
		s.box(-2.6, 2.5, -2.4, 2.6, 2.6, 2.6, wall, 0x8A8E90);
		s.box(-2.7, 0, -2.5, 2.7, 2.5, -2.4, wall, 0x93989A);
		s.box(2.6, 0, -2.4, 2.7, 2.5, 2.6, wall, 0x93989A);
		// the wall behind her: a window with the storm in it, a map, shelves
		s.box(-2.7, 0, 2.5, -2.25, 2.5, 2.6, wall, 0x93989A);
		s.box(-2.25, 0, 2.5, -0.85, 1.05, 2.6, wall, 0x93989A);
		s.box(-2.25, 2.1, 2.5, -0.85, 2.5, 2.6, wall, 0x93989A);
		s.box(-0.85, 0, 2.5, 2.7, 2.5, 2.6, wall, 0x93989A);
		s.box(-2.7, 0, -2.4, -2.6, 2.5, 2.6, wall, 0x93989A);
		for (double x : new double[] {-2.27, -1.57, -0.87}) s.box(x, 1.05, 2.46, x + 0.05, 2.1, 2.5, metal, 0x888C90);
		for (double y : new double[] {1.02, 2.07}) s.box(-2.27, y, 2.44, -0.82, y + 0.05, 2.5, metal, 0x888C90);
		s.box(-0.35, 1.05, 2.48, 1.05, 2.05, 2.5, "white_wool", 0xC8D4CC);
		s.box(-0.25, 1.15, 2.475, 0.5, 1.55, 2.48, "light_blue_wool", 0x6C8CA0);
		s.box(0.1, 1.55, 2.475, 0.95, 1.95, 2.48, "green_wool", 0x7C9078);
		for (int shelf = 0; shelf < 4; shelf++) {
			double y = 0.45 + shelf * 0.5;
			s.box(1.35, y, 2.15, 2.5, y + 0.04, 2.5, "spruce_planks", 0xB0A090);
			for (int i = 0; i < 7; i++) {
				int c = new int[] {0x7A3A34, 0x34507A, 0x4A6A4A, 0xA08A50, 0x50545A, 0x34507A, 0x7A3A34}[(i + shelf * 2) % 7];
				s.box(1.40 + i * 0.15, y + 0.04, 2.2, 1.52 + i * 0.15, y + 0.32 + 0.05 * ((i + shelf) % 3), 2.46, "gray_wool", c | 0x202020);
			}
		}
		// the desk
		s.box(-1.5, 0.70, -1.15, 1.5, 0.76, -0.30, "spruce_planks", 0xA89880);
		s.box(-1.45, 0, -1.1, -1.35, 0.70, -0.4, metal, 0x80848A);
		s.box(1.35, 0, -1.1, 1.45, 0.70, -0.4, metal, 0x80848A);
		// the radar: a box with a leaning face
		s.box(-0.44, 0.76, -1.26, 0.44, 1.06, -0.96, metal, 0x9CA29C);
		s.turn(0, SCREEN_Y, SCREEN_Z, LEAN, 0, 0);
		s.box(-0.44, SCREEN_Y - 0.34, SCREEN_Z - 0.20, 0.44, SCREEN_Y + 0.35, SCREEN_Z - 0.03, metal, 0xA4AAA4);
		for (int i = 0; i < 24; i++) {
			// a ring of metal around the glass
			double a = i * Math.PI / 12, r = SCREEN + 0.03;
			s.box(Math.cos(a) * r - 0.05, SCREEN_Y + Math.sin(a) * r - 0.05, SCREEN_Z - 0.03, Math.cos(a) * r + 0.05, SCREEN_Y + Math.sin(a) * r + 0.05, SCREEN_Z - 0.005, metal, 0x6C726E);
		}
		for (int i = 0; i < 5; i++) {
			s.box(-0.41, SCREEN_Y - 0.26 + i * 0.11, SCREEN_Z - 0.03, -0.37, SCREEN_Y - 0.22 + i * 0.11, SCREEN_Z - 0.012, "white_concrete", new int[] {0x58E08A, 0xFFB040, 0x58E08A, 0x58E08A, 0xE04838}[i], i == 4 ? 0.25 : 0.8);
			s.box(0.36, SCREEN_Y - 0.26 + i * 0.11, SCREEN_Z - 0.03, 0.41, SCREEN_Y - 0.21 + i * 0.11, SCREEN_Z + 0.01, "black_concrete", 0x909090);
		}
		s.straight();
		// the old tape recorder; its reels are drawn apart
		s.box(-1.12, 0.76, -1.02, -0.62, 0.96, -0.46, "brown_concrete", 0xA8988C);
		s.box(-1.10, 0.96, -1.0, -0.64, 0.972, -0.48, "iron_block", 0xB8B8B4);
		s.box(-0.95, 0.80, -0.462, -0.80, 0.88, -0.45, "white_concrete", 0xFFB04A, 0.55);
		for (int i = 0; i < 4; i++) s.box(-1.08 + i * 0.05, 0.79, -0.462, -1.045 + i * 0.05, 0.825, -0.44, "black_concrete", i == 1 ? 0xE05040 : 0xB0B0B0, i == 1 ? 0.8 : 0);
		// a lamp, a cup, a red telephone, papers
		s.box(1.10, 0.76, -0.90, 1.26, 0.79, -0.74, metal, 0x50545A);
		s.box(1.165, 0.79, -0.835, 1.195, 1.36, -0.805, metal, 0x70747A);
		s.turn(1.15, 1.42, -0.78, 24, 0, 18);
		s.box(1.02, 1.36, -0.92, 1.28, 1.50, -0.64, "green_concrete", 0x9CC0A0);
		s.box(1.05, 1.350, -0.89, 1.25, 1.362, -0.67, "white_concrete", 0xFFE0A8, 1);
		s.straight();
		s.box(0.66, 0.76, -0.56, 0.74, 0.86, -0.48, "white_concrete", 0xE8ECF0);
		s.box(0.745, 0.785, -0.53, 0.77, 0.835, -0.51, "white_concrete", 0xE8ECF0);
		s.box(0.74, 0.76, -1.02, 1.0, 0.84, -0.80, "red_concrete", 0xFFFFFF);
		s.box(0.72, 0.84, -0.98, 1.02, 0.89, -0.92, "red_concrete", 0xE8E8E8);
		s.turn(0.3, 0.77, -0.45, 0, -14, 0);
		s.box(0.18, 0.76, -0.56, 0.42, 0.768, -0.34, "white_wool", 0xF0EEE4);
		s.straight();
		// her chair
		s.box(-0.28, 0.40, -0.05, 0.28, 0.48, 0.45, "black_wool", 0xB0B0B8);
		s.box(-0.26, 0.55, 0.42, 0.26, 1.08, 0.50, "black_wool", 0xB0B0B8);
		s.box(-0.04, 0.05, 0.16, 0.04, 0.40, 0.24, metal, 0x70747A);
		return s;
	}

	// ---- the nose of a bomber --------------------------------------------------------------------------------------------------------------------

	private static Scenery bomber() {
		Scenery s = new Scenery(0.15F, 0.13F, 0.13F);
		// the morning falls in from the front and from the left
		s.lamp(-1.6, 1.9, -2.4, 0xFFC08A, 0.85, false).lamp(1.2, 1.9, -2.2, 0xA8B8E0, 0.40, false).lamp(0, 0.95, -0.95, 0xFF6A4A, 0.20, true);
		String metal = "gray_concrete", green = "green_terracotta";
		s.box(-1.4, -0.05, -1.5, 1.4, 0, 2.2, metal, 0x70747A);
		s.box(-1.45, 0, 1.6, 1.45, 2.3, 1.7, green, 0xA0A898);
		s.box(-0.35, 0, 1.58, 0.35, 1.95, 1.605, metal, 0x8A8E90);
		for (int side = -1; side <= 1; side += 2) {
			double x0 = side < 0 ? -1.45 : 1.35;
			s.box(x0, 0, -1.5, x0 + 0.1, 0.95, 1.7, green, 0xA0A898);
			s.box(x0, 1.85, -1.3, x0 + 0.1, 2.3, 1.7, green, 0xA0A898);
			for (double z : new double[] {-1.32, -0.45, 0.45, 1.5}) s.box(x0, 0.95, z, x0 + 0.1, 1.9, z + 0.09, metal, 0x585C62);
			s.box(side < 0 ? -1.35 : 1.02, 0.55, -0.7, side < 0 ? -1.02 : 1.35, 0.70, 0.9, metal, 0x6C7076);
			for (int i = 0; i < 8; i++) s.box(side * 1.18 - 0.05, 0.70, -0.55 + i * 0.16, side * 1.18 + 0.02, 0.715, -0.47 + i * 0.16, "white_concrete", i % 3 == 0 ? 0xFFB040 : 0x8AC8A0, 0.55);
		}
		s.box(-1.4, 2.22, -1.2, 1.4, 2.3, 1.7, green, 0x8C9488);
		// panes in front: posts that lean back
		for (double x : new double[] {-1.40, -0.72, -0.04, 0.64, 1.32}) {
			s.turn(x, 1.0, -1.45, 20, 0, 0);
			s.box(x, 0.95, -1.49, x + 0.08, 2.35, -1.41, metal, 0x585C62);
			s.straight();
		}
		s.box(-1.4, 2.16, -1.16, 1.4, 2.26, -1.0, metal, 0x585C62);
		// the panel
		s.box(-1.35, 0.35, -1.48, 1.35, 1.02, -1.18, metal, 0x54585E);
		s.turn(0, 0.92, -1.15, -16, 0, 0);
		for (int i = 0; i < 9; i++) for (int j = 0; j < 2; j++) {
			double x = -1.2 + i * 0.30;
			if (i == 4) continue;
			s.box(x - 0.10, 0.60 + j * 0.24, -1.17, x + 0.10, 0.80 + j * 0.24, -1.15, "black_concrete", 0xFFFFFF);
			s.box(x - 0.012, 0.66 + j * 0.24, -1.15, x + 0.012, 0.77 + j * 0.24, -1.147, "white_concrete", 0xE8F0E0, 0.8);
			s.box(x - 0.08, 0.63 + j * 0.24, -1.15, x + 0.08, 0.64 + j * 0.24, -1.147, "white_concrete", 0xFFC070, 0.5);
		}
		s.box(-0.16, 0.56, -1.17, 0.16, 1.0, -1.15, "black_concrete", 0x909090);
		for (int i = 0; i < 6; i++) s.box(-0.11 + (i % 2) * 0.13, 0.62 + i / 2 * 0.12, -1.15, -0.02 + (i % 2) * 0.13, 0.69 + i / 2 * 0.12, -1.145, "white_concrete", i == 2 ? 0xFF5040 : i == 5 ? 0xFFB040 : 0x446050, i == 2 || i == 5 ? 0.9 : 0.3);
		s.straight();
		// throttles between the seats
		s.box(-0.20, 0, -0.95, 0.20, 0.62, 0.1, metal, 0x5C6066);
		for (int i = 0; i < 4; i++) s.box(-0.15 + i * 0.09, 0.62, -0.50, -0.11 + i * 0.09, 0.80, -0.46, "iron_block", 0xB0B0B0);
		for (int side = -1; side <= 1; side += 2) {
			double x = side * 0.68;
			s.turn(x, 0.45, 0.3, 8, 0, 0);
			s.box(x - 0.27, 0.45, 0.24, x + 0.27, 1.42, 0.38, "brown_wool", 0x9A8468);
			s.straight();
			s.box(x - 0.28, 0.32, -0.28, x + 0.28, 0.46, 0.34, "brown_wool", 0x9A8468);
			// a column with its wheel
			s.box(x - 0.03, 0, -0.72, x + 0.03, 0.98, -0.66, metal, 0x80848A);
			s.box(x - 0.20, 0.95, -0.72, x + 0.20, 1.0, -0.66, "black_concrete", 0xC0C0C0);
			s.box(x - 0.22, 0.95, -0.72, x - 0.17, 1.16, -0.66, "black_concrete", 0xC0C0C0);
			s.box(x + 0.17, 0.95, -0.72, x + 0.22, 1.16, -0.66, "black_concrete", 0xC0C0C0);
		}
		return s;
	}
}
