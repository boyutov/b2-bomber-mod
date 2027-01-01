package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.model.Scenery;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.entity.SetEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws the rooms in which scenes play high above the sea, and what moves in them: the beam of the radar, the reels of the tape, rain on the windows. */
public final class SetRenderer extends EntityRenderer<SetEntity, SetState> {
	private static final Identifier PLAIN = B2Mod.id("textures/effect/plain.png");

	public SetRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public SetState createRenderState() {
		return new SetState();
	}

	@Override
	protected boolean affectedByCulling(SetEntity e) {
		return false;
	}

	/** How bright the lamps burn at the moment. */
	public static float current(SetEntity e, float t) {
		float f = e.flicker();
		if (f <= 0) return 1;
		float n = Mth.floor(t / 2.3F), a = Mth.frac(Mth.sin(n * 12.9898F + e.getId()) * 43758.547F), b = Mth.frac(Mth.sin(n * 78.233F) * 12543.1F);
		return f >= 1 ? 0.03F : a < f * 0.75F ? 0.12F + 0.5F * b : 1 - 0.25F * f * b;
	}

	@Override
	public void extractRenderState(SetEntity e, SetState s, float partial) {
		super.extractRenderState(e, s, partial);
		s.kind = e.kind();
		s.state = e.state();
		s.since = e.tickCount - e.since + partial;
		s.turn = e.attitude(partial);
		s.current = current(e, s.ageInTicks);
		s.rain = e.level().getRainLevel(partial);
	}

	@Override
	public void submit(SetState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (!Director.active()) return;
		stack.pushPose();
		stack.mulPose(s.turn);
		Scenery scenery = Scenery.of(s.kind);
		scenery.meshes().forEach((picture, mesh) -> out.submitCustomGeometry(stack, Haze.actor(picture), (pose, buffer) -> Scenery.draw(pose, buffer, mesh, s.current)));
		switch (s.kind) {
			case RADAR -> {
				out.submitCustomGeometry(stack, Haze.actor(PLAIN), (pose, buffer) -> reels(pose, buffer, s));
				out.order(1).submitCustomGeometry(stack, Haze.glow(PLAIN), (pose, buffer) -> screen(pose, buffer, s));
				if (s.rain > 0.02F) out.order(1).submitCustomGeometry(stack, Haze.glow(PLAIN), (pose, buffer) -> drops(pose, buffer, s, -1.55F, 1.58F, 2.52F, 1.3F, 1.0F, false));
			}
			case CABIN -> {
				if (s.rain > 0.02F) out.order(1).submitCustomGeometry(stack, Haze.glow(PLAIN), (pose, buffer) -> {
					for (int i = 0; i < 7; i++) drops(pose, buffer, s, -4 * Scenery.PITCH + 0.05F + i * Scenery.PITCH, Scenery.WINDOW_Y, Scenery.WALL - 0.08F, 0.38F, 0.56F, true);
				});
			}
			default -> { }
		}
		stack.popPose();
		super.submit(s, stack, out, camera);
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer out, Matrix4f at, float[] p, int colour) {
		Vector3f v = new Vector3f(), n = at.transformDirection(new Vector3f(0, 0, 1));
		for (int i = 0; i < 4; i++) {
			at.transformPosition(v.set(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]));
			out.addVertex(pose, v.x, v.y, v.z).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, n.x, n.y, n.z);
		}
	}

	private static void rect(PoseStack.Pose pose, VertexConsumer out, Matrix4f at, float x0, float y0, float x1, float y1, float z, int colour) {
		quad(pose, out, at, new float[] {x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z}, colour);
	}

	private static int alpha(int rgb, float a) {
		return rgb & 0xFFFFFF | Mth.clamp((int) (a * 255), 0, 255) << 24;
	}

	// ---- the radar --------------------------------------------------------------------------------------------------------------------

	private static final int GREEN = 0x58FF9A, RED = 0xFF6A4E;
	/** Where the marks are on the screen, parts of its radius; the third one is the one that should not be there. */
	private static final float[][] MARKS = {{0.10F, 0.22F}, {0.25F, 0.16F}, {0.16F, 0.10F}, {-0.06F, 0.30F}};

	/** State: how many marks there are, and 16 when nothing but snow is to be seen. */
	private static void screen(PoseStack.Pose pose, VertexConsumer out, SetState s) {
		Matrix4f at = new Matrix4f().translate(0, Scenery.SCREEN_Y, Scenery.SCREEN_Z).rotateX(Scenery.LEAN * Mth.DEG_TO_RAD);
		float r = Scenery.SCREEN, on = 0.35F + 0.65F * s.current;
		int n = 40;
		// the glass, rings and a cross
		for (int i = 0; i < n; i++) {
			float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
			quad(pose, out, at, new float[] {0, 0, 0, Mth.cos(a) * r, Mth.sin(a) * r, 0, Mth.cos(b) * r, Mth.sin(b) * r, 0, 0, 0, 0}, alpha(0x0E4A2C, 0.75F * on));
			for (int k = 1; k <= 4; k++) {
				float o = r * k / 4, w = 0.0035F;
				quad(pose, out, at, new float[] {Mth.cos(a) * (o - w), Mth.sin(a) * (o - w), 0.002F, Mth.cos(a) * o, Mth.sin(a) * o, 0.002F, Mth.cos(b) * o, Mth.sin(b) * o, 0.002F, Mth.cos(b) * (o - w), Mth.sin(b) * (o - w), 0.002F}, alpha(GREEN, 0.34F * on));
			}
		}
		rect(pose, out, at, -r, -0.0015F, r, 0.0015F, 0.002F, alpha(GREEN, 0.3F * on));
		rect(pose, out, at, -0.0015F, -r, 0.0015F, r, 0.002F, alpha(GREEN, 0.3F * on));
		// the beam, with a tail that fades
		float beam = -s.ageInTicks * 0.105F;
		for (int i = 0; i < 26; i++) {
			float a = beam + i * 0.045F, b = a + 0.046F, k = 1 - i / 26F;
			quad(pose, out, at, new float[] {0, 0, 0.003F, Mth.cos(a) * r, Mth.sin(a) * r, 0.003F, Mth.cos(b) * r, Mth.sin(b) * r, 0.003F, 0, 0, 0.003F}, alpha(GREEN, 0.42F * k * k * on));
		}
		int marks = s.state & 15;
		for (int i = 0; i < Math.min(marks, MARKS.length); i++) {
			float x = MARKS[i][0] * r * 2, y = MARKS[i][1] * r * 2, behind = Mth.positiveModulo((float) Mth.atan2(y, x) - beam, Mth.TWO_PI) / Mth.TWO_PI, k = 0.35F + 0.65F * (1 - behind);
			boolean odd = i == 2;
			float grow = odd ? 1 + 0.35F * Mth.sin(s.ageInTicks * 0.9F) : 1, w = 0.016F * grow;
			rect(pose, out, at, x - w, y - w, x + w, y + w, 0.004F, alpha(odd ? RED : 0xD8FFE8, odd ? on : k * on));
			rect(pose, out, at, x - w * 2.4F, y - w * 2.4F, x + w * 2.4F, y + w * 2.4F, 0.0035F, alpha(odd ? RED : GREEN, (odd ? 0.5F : 0.28F * k) * on));
		}
		if (s.state >= 16) for (int i = 0; i < 260; i++) {
			// snow
			float k = Mth.floor(s.ageInTicks / 1.5F) * 0.37F + i, a = Mth.frac(Mth.sin(k * 12.9898F) * 43758.547F) * Mth.TWO_PI, d = (float) Math.sqrt(Mth.frac(Mth.sin(k * 78.233F) * 12543.1F)) * r, x = Mth.cos(a) * d, y = Mth.sin(a) * d;
			rect(pose, out, at, x - 0.006F, y - 0.004F, x + 0.008F, y + 0.004F, 0.005F, alpha(0xC8FFE0, 0.55F * Mth.frac(Mth.sin(k * 3.17F) * 917.1F)));
		}
	}

	/** The reels of the tape recorder: they turn as long as it records. */
	private static void reels(PoseStack.Pose pose, VertexConsumer out, SetState s) {
		for (int i = 0; i < 2; i++) {
			Matrix4f at = new Matrix4f().translate(-0.98F + i * 0.22F, 0.985F, -0.78F).rotateX(-Mth.HALF_PI).rotateZ(-s.ageInTicks * (i == 0 ? 0.06F : 0.075F));
			int n = 16;
			for (int k = 0; k < n; k++) {
				float a = k * Mth.TWO_PI / n, b = (k + 1) * Mth.TWO_PI / n, tape = i == 0 ? 0.078F : 0.06F;
				quad(pose, out, at, new float[] {0, 0, 0, Mth.cos(a) * tape, Mth.sin(a) * tape, 0, Mth.cos(b) * tape, Mth.sin(b) * tape, 0, 0, 0, 0}, 0xFF2A1C14);
				if (k % 5 < 2) quad(pose, out, at, new float[] {0, 0, 0.004F, Mth.cos(a) * 0.10F, Mth.sin(a) * 0.10F, 0.004F, Mth.cos(b) * 0.10F, Mth.sin(b) * 0.10F, 0.004F, 0, 0, 0.004F}, 0xFF8A8C88);
			}
		}
	}

	/** Water that runs over a pane. @param side the pane looks to the side, and the wind drives the water back; otherwise to the back, and it runs down */
	private static void drops(PoseStack.Pose pose, VertexConsumer out, SetState s, float cx, float cy, float z, float wide, float high, boolean side) {
		Matrix4f at = side ? new Matrix4f().translate(z, 0, cx).rotateY(Mth.HALF_PI) : new Matrix4f().translate(cx, 0, z).rotateY(Mth.PI);
		for (int i = 0; i < 16; i++) {
			float a = Mth.frac(Mth.sin(i * 12.9898F + cx * 7) * 43758.547F), b = Mth.frac(Mth.sin(i * 78.233F + cx * 3) * 12543.1F), run = Mth.frac(s.ageInTicks * (side ? 0.045F : 0.016F) * (0.6F + b) + a);
			if (side) {
				float x = (0.5F - run) * wide, y = cy + (b - 0.5F) * high * 0.95F - 0.05F * run, l = 0.03F + 0.05F * a;
				if (x + l > wide / 2) continue;
				rect(pose, out, at, x, y, x + l, y + 0.006F, 0, alpha(0xC8DCF8, 0.34F));
			} else {
				float x = (a - 0.5F) * wide, y = cy + (0.5F - run) * high, l = 0.05F + 0.06F * b;
				if (y - l < cy - high / 2) continue;
				rect(pose, out, at, x, y - l, x + 0.008F, y, 0, alpha(0xC8DCF8, 0.30F));
			}
		}
	}
}
