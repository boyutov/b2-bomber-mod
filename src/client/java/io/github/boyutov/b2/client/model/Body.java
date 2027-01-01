package io.github.boyutov.b2.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.client.render.Gaffer;
import io.github.boyutov.b2.client.render.PersonState;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws somebody: the parts of a skin, but in one piece at elbows, knees and waist, with both layers, a face, and what he wears. */
public final class Body {
	/** The plane of the face. */
	static final float FACE = 4.03F;
	/** Half of the part of a limb that bends. */
	private static final float JOINT = 1.7F;

	private final PersonState s;
	private final Pose.Bones bones;
	private final Gaffer.Light light;
	private final boolean slim;
	private PoseStack.Pose pose;
	private VertexConsumer out;
	private Matrix4f at = new Matrix4f();
	private final Vector3f point = new Vector3f(), normal = new Vector3f();

	/** Corners of one ring around a limb. */
	private record Ring(Matrix4f frame, float y, float v, float thick, float shade) {
	}

	public Body(PersonState s, Pose p, Gaffer.Light light) {
		this.s = s;
		this.light = light;
		bones = new Pose.Bones(p);
		slim = s.slim;
		bend = p;
	}

	private final Pose bend;

	/** Where the hand holds something. */
	public Matrix4f hand(int side) {
		return new Matrix4f(bones.fore[side]).translate(side == Pose.RIGHT ? -bend.wide : bend.wide, 22, 0);
	}

	// ---- everything of one picture ------------------------------------------------------------------------------------------------

	/** What the picture of the person shows. @param head without it when the head comes from another picture */
	public void draw(PoseStack.Pose pose, VertexConsumer out, Look look, boolean head) {
		this.pose = pose;
		this.out = out;
		if (s.gesture == Gesture.COVERED) {
			// a tarpaulin, and boots that it does not reach
			for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 2; i++) leg(i, layer);
			for (Look.Box b : look.boxes) if (b.when().equals("COVERED")) box(b);
			return;
		}
		for (int layer = 0; layer < 2; layer++) {
			trunk(layer);
			for (int i = 0; i < 2; i++) {
				arm(i, layer, head ? 12 : 13.2F);
				leg(i, layer);
			}
			if (head) head(layer);
		}
		for (Look.Box b : look.boxes) if (b.there(s.gesture.name(), s.base().name())) box(b);
		if (head && look.face) {
			at = bones.head;
			Face.draw(this, s, look);
		}
	}

	/** Head and hands of a player, out of his own picture. */
	public void drawSkin(PoseStack.Pose pose, VertexConsumer out) {
		if (s.gesture == Gesture.COVERED) return;
		this.pose = pose;
		this.out = out;
		head(0);
		head(1);
		for (int i = 0; i < 2; i++) palm(i);
	}

	/** Eyes, lids and brows over the face that a player has painted. The picture is white: everything has a colour of its own. */
	public void drawMask(PoseStack.Pose pose, VertexConsumer out, Mask mask) {
		if (s.gesture == Gesture.COVERED) return;
		this.pose = pose;
		this.out = out;
		at = bones.head;
		Face.mask(this, s, mask);
	}

	// ---- parts ------------------------------------------------------------------------------------------------------------------------

	private Matrix4f half(Matrix4f first, float x, float y, Quaternionf turn) {
		return new Matrix4f(first).translate(x, y, 0).rotate(new Quaternionf().slerp(turn, 0.5F)).translate(-x, -y, 0);
	}

	private void head(int layer) {
		Ring[] r = {new Ring(bones.head, 32, 0, 1, 0.97F), new Ring(bones.head, 28, 4, 1, 1), new Ring(bones.head, 24, 8, 1, 0.84F)};
		tube(r, 0, 8, 8, layer == 0 ? 0 : 0.5F, layer == 0 ? 0 : 32, 0, 1, 1);
	}

	private void trunk(int layer) {
		Matrix4f mid = half(bones.hips, 0, Pose.WAIST, bend.chest);
		Ring[] r = {new Ring(bones.chest, 24, 0, 1, 0.90F), new Ring(bones.chest, 22, 2, 1, 1), new Ring(bones.chest, Pose.WAIST + 2.4F, 4.6F, 1, 0.98F), new Ring(mid, Pose.WAIST, 7, 1, 0.94F), new Ring(bones.hips, Pose.WAIST - 2.4F, 9.4F, 1, 0.92F), new Ring(bones.hips, 12, 12, 1, 0.80F)};
		tube(r, 0, 8, 4, layer * 0.27F, 16, 16 + layer * 16, 1, 1);
	}

	private void arm(int i, int layer, float end) {
		float x = i == Pose.RIGHT ? -bend.wide : bend.wide, b = bend.elbow[i];
		Matrix4f mid = half(bones.upper[i], x, Pose.ELBOW, new Quaternionf().rotationX(-b));
		Ring[] r = {new Ring(bones.upper[i], 24, 0, 1, 1), new Ring(bones.upper[i], Pose.ELBOW + JOINT, 6 - JOINT, 1, 0.97F), new Ring(mid, Pose.ELBOW, 6, thick(b), 0.93F), new Ring(bones.fore[i], Pose.ELBOW - JOINT, 6 + JOINT, 1, 0.96F), new Ring(bones.fore[i], end, 24 - end, 1, 0.98F)};
		int u = i == Pose.RIGHT ? 40 : layer == 0 ? 32 : 48, v = i == Pose.RIGHT ? 16 + layer * 16 : 48;
		tube(r, x, slim ? 3 : 4, 4, layer * 0.25F, u, v, i == Pose.RIGHT ? 1 : 0.84F, i == Pose.RIGHT ? 0.84F : 1);
	}

	private void palm(int i) {
		float x = i == Pose.RIGHT ? -bend.wide : bend.wide;
		Ring[] r = {new Ring(bones.fore[i], 13.3F, 10.7F, 1, 0.95F), new Ring(bones.fore[i], 12, 12, 1, 0.98F)};
		tube(r, x, slim ? 3 : 4, 4, -0.02F, i == Pose.RIGHT ? 40 : 32, i == Pose.RIGHT ? 16 : 48, 1, 1);
	}

	private void leg(int i, int layer) {
		float x = i == Pose.RIGHT ? -Pose.HIPS : Pose.HIPS, b = bend.knee[i], low = -bend.longer[i];
		Matrix4f top = half(bones.hips, x, Pose.HIP, bend.leg[i]), mid = half(bones.thigh[i], x, Pose.KNEE, new Quaternionf().rotationX(b));
		Ring[] r = {new Ring(top, 12, 0, 1, 0.84F), new Ring(bones.thigh[i], 10, 2, 1, 0.94F), new Ring(bones.thigh[i], Pose.KNEE + JOINT, 6 - JOINT, 1, 1), new Ring(mid, Pose.KNEE, 6, thick(b), 0.96F), new Ring(bones.shin[i], Pose.KNEE - JOINT, 6 + JOINT, 1, 0.94F), new Ring(bones.shin[i], low, 12, 1, 0.86F)};
		int u = i == Pose.RIGHT ? 0 : layer == 0 ? 16 : 0, v = i == Pose.RIGHT ? 16 + layer * 16 : 48;
		// two legs beside each other must not share a side
		tube(r, x + (i == Pose.RIGHT ? -0.02F : 0.02F), 4, 4, layer * (i == Pose.RIGHT ? 0.24F : 0.26F), u, v, i == Pose.RIGHT ? 1 : 0.72F, i == Pose.RIGHT ? 0.72F : 1);
	}

	/** In the middle of a joint a limb gets thicker, or it would look as if it was folded. */
	private static float thick(float bend) {
		return Math.min(1.34F, 1 / Mth.cos(Math.min(bend, 2) / 2));
	}

	/**
	 * A box of several rings, with the picture of a part wrapped around it.
	 *
	 * @param x middle, @param w from side to side, @param d from front to back, @param grow how much larger the outer layer is, @param u corner of the part
	 *          in the picture, @param right shade of his right side, @param left shade of his left side
	 */
	private void tube(Ring[] r, float x, float w, float d, float grow, int u, int v, float right, float left) {
		int n = r.length;
		Vector3f[][] p = new Vector3f[n][4];
		float hw = w / 2 + grow, hd = d / 2 + grow;
		for (int i = 0; i < n; i++) {
			float y = r[i].y + (i == 0 ? grow : i == n - 1 ? -grow : 0), z = hd * r[i].thick;
			p[i][0] = r[i].frame.transformPosition(new Vector3f(x - hw, y, -z));
			p[i][1] = r[i].frame.transformPosition(new Vector3f(x - hw, y, z));
			p[i][2] = r[i].frame.transformPosition(new Vector3f(x + hw, y, z));
			p[i][3] = r[i].frame.transformPosition(new Vector3f(x + hw, y, -z));
		}
		float[] us = {u, u + d, u + d + w, u + 2 * d + w, u + 2 * d + 2 * w};
		Vector3f a = new Vector3f(), b = new Vector3f();
		for (int side = 0; side < 4; side++) {
			int c0 = side, c1 = (side + 1) & 3;
			float shade = side == 0 ? right : side == 2 ? left : side == 3 ? 0.95F : 1, u0 = us[side] / 64, u1 = us[side + 1] / 64;
			for (int i = 0; i + 1 < n; i++) {
				side(r[i].frame, side, a);
				side(r[i + 1].frame, side, b);
				float v0 = (v + d + r[i].v) / 64, v1 = (v + d + r[i + 1].v) / 64;
				vertex(p[i][c0], u0, v0, a, r[i].shade * shade);
				vertex(p[i + 1][c0], u0, v1, b, r[i + 1].shade * shade);
				vertex(p[i + 1][c1], u1, v1, b, r[i + 1].shade * shade);
				vertex(p[i][c1], u1, v0, a, r[i].shade * shade);
			}
		}
		// the two ends
		float y0 = v / 64F, y1 = (v + d) / 64F;
		r[0].frame.transformDirection(a.set(0, 1, 0));
		vertex(p[0][0], us[1] / 64, y0, a, 1);
		vertex(p[0][1], us[1] / 64, y1, a, 1);
		vertex(p[0][2], us[2] / 64, y1, a, 1);
		vertex(p[0][3], us[2] / 64, y0, a, 1);
		r[n - 1].frame.transformDirection(a.set(0, -1, 0));
		vertex(p[n - 1][1], us[2] / 64, y1, a, 0.8F);
		vertex(p[n - 1][0], us[2] / 64, y0, a, 0.8F);
		vertex(p[n - 1][3], (us[2] + w) / 64, y0, a, 0.8F);
		vertex(p[n - 1][2], (us[2] + w) / 64, y1, a, 0.8F);
	}

	private static void side(Matrix4f frame, int side, Vector3f to) {
		switch (side) {
			case 0 -> to.set(-1, 0, 0);
			case 1 -> to.set(0, 0, 1);
			case 2 -> to.set(1, 0, 0);
			default -> to.set(0, 0, -1);
		}
		frame.transformDirection(to);
	}

	private void vertex(Vector3f at, float u, float v, Vector3f normal, float shade) {
		light.fall(normal, shade);
		out.addVertex(pose, at.x, at.y, at.z).setColor(light.colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light.coords).setNormal(pose, normal.x, normal.y, normal.z);
	}

	private Matrix4f frame(int part) {
		return switch (part) {
			case 0 -> bones.head;
			case 1 -> bones.chest;
			case 2 -> bones.hips;
			case 3, 4 -> bones.upper[part - 3];
			case 5, 6 -> bones.fore[part - 5];
			case 7, 8 -> bones.thigh[part - 7];
			default -> bones.shin[part - 9];
		};
	}

	private static final int[][] SIDES = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {1, 5, 7, 3}, {0, 2, 6, 4}};
	private static final float[][] OUT = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, -1}};

	/** Hair, a cap, a pocket. */
	private void box(Look.Box b) {
		Matrix4f m = new Matrix4f(frame(b.on()));
		if (b.sway() != 0) m.translate(b.x(), b.y() + b.h() / 2, b.z()).rotateX(s.sway * b.sway()).translate(-b.x(), -b.y() - b.h() / 2, -b.z());
		m.translate(b.x(), b.y(), b.z()).rotate(b.turn());
		Vector3f[] p = new Vector3f[8];
		for (int i = 0; i < 8; i++) p[i] = m.transformPosition(new Vector3f(((i & 4) == 0 ? -0.5F : 0.5F) * b.w(), ((i & 2) == 0 ? -0.5F : 0.5F) * b.h(), ((i & 1) == 0 ? -0.5F : 0.5F) * b.d()));
		for (int f = 0; f < 6; f++) {
			m.transformDirection(normal.set(OUT[f][0], OUT[f][1], OUT[f][2]));
			int[] c = SIDES[f];
			float[] uv = b.uv();
			for (int i = 0; i < 4; i++) {
				boolean low = (c[i] & 2) == 0;
				float u = i == 0 || i == 3 ? uv[0] : uv[2], v = f == 2 || f == 3 ? i < 2 ? uv[1] : uv[3] : low ? uv[3] : uv[1];
				if (f != 2 && f != 3) u = (f < 2 ? (c[i] & 1) == 0 : (c[i] & 4) == 0) ? uv[0] : uv[2];
				vertex(p[c[i]], u, v, normal, low ? 0.86F : 1);
			}
		}
	}

	// ---- the face --------------------------------------------------------------------------------------------------------------------------

	/** A plane in front of the face. @param bright 1 in the light of everything else, 2 it shines */
	void plane(float x0, float y0, float x1, float y1, float z, float[] uv, int bright) {
		quad(x0, y0, x1, y0, x1, y1, x0, y1, z, uv, bright == 2);
	}

	/** One that goes up or down. */
	void slant(float x0, float y0, float x1, float y1, float high0, float high1, float z, float[] uv) {
		quad(x0, y0 - high0 / 2, x1, y1 - high1 / 2, x1, y1 + high1 / 2, x0, y0 + high0 / 2, z, uv, false);
	}

	void strip(float x0, float x1, float low0, float low1, float high0, float high1, float z, float[] uv) {
		quad(x0, low0, x1, low1, x1, high1, x0, high0, z, uv, false);
	}

	/** A plane with one colour: its lower and its upper edge go from one end to the other. */
	void paint(float x0, float x1, float low0, float low1, float high0, float high1, float z, int colour, boolean shine) {
		// the head is a little darker towards the chin and the crown, see head()
		float y = (low0 + low1 + high0 + high1) / 4, shade = y > 28 ? 1 - 0.03F * (y - 28) / 4 : 1 - 0.16F * (28 - y) / 4;
		// behind the second layer, where hair may hang over it
		float lift = Math.min((z - FACE) * s.apart + FACE, 4.46F);
		at.transformDirection(normal.set(0, 0, 1));
		light.fall(normal, shade);
		int c = shine ? 0xFFFFFFFF : light.colour, coords = shine ? light.bright() : light.coords;
		int tint = 0xFF000000 | (c >> 16 & 255) * (colour >> 16 & 255) / 255 << 16 | (c >> 8 & 255) * (colour >> 8 & 255) / 255 << 8 | (c & 255) * (colour & 255) / 255;
		float[] xs = {x0, x1, x1, x0}, ys = {low0, low1, high1, high0};
		for (int i = 0; i < 4; i++) {
			at.transformPosition(point.set(xs[i], ys[i], lift));
			out.addVertex(pose, point.x, point.y, point.z).setColor(tint).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(coords).setNormal(pose, normal.x, normal.y, normal.z);
		}
	}

	private void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, float z, float[] uv, boolean shine) {
		// farther away the planes need more room between them
		float lift = (z - FACE) * s.apart + FACE;
		at.transformDirection(normal.set(0, 0, 1));
		light.fall(normal, 1);
		int colour = shine ? 0xFFFFFFFF : light.colour, coords = shine ? light.bright() : light.coords;
		float[] xs = {ax, bx, cx, dx}, ys = {ay, by, cy, dy};
		for (int i = 0; i < 4; i++) {
			at.transformPosition(point.set(xs[i], ys[i], lift));
			out.addVertex(pose, point.x, point.y, point.z).setColor(colour).setUv(uv[0], uv[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(coords).setNormal(pose, normal.x, normal.y, normal.z);
		}
	}
}
