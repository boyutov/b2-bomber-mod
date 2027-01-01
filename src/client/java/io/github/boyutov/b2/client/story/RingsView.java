package io.github.boyutov.b2.client.story;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.client.render.Haze;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Rings of light through which the player flies. */
public final class RingsView {
	private static final Identifier FLARE = B2Mod.id("textures/effect/flare.png");
	private static final int PARTS = 48;

	private RingsView() {
	}

	public static void render(WorldRenderContext context) {
		List<Vec3> rings = Stage.rings();
		int next = Stage.ringNext();
		if (rings.isEmpty() || next >= rings.size() || Stage.scene()) return;
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		float time = (System.currentTimeMillis() % 100000L) / 1000F;
		PoseStack stack = context.matrices();
		// the three that come next, and the last one as it bursts
		for (int i = Math.max(0, next - 1); i < Math.min(rings.size(), next + 3); i++) {
			float gone = i < next ? Stage.ringFresh() / 14F : 0;
			if (gone > 1 || i < next && Stage.ringFresh() < 0) continue;
			Vec3 at = rings.get(i), out = facing(rings, i), side = Math.abs(out.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(-out.z, 0, out.x).normalize(), up = side.cross(out).normalize();
			float strong = i < next ? 1 - gone : i == next ? 0.95F + 0.05F * Mth.sin(time * 5) : i == next + 1 ? 0.42F : 0.2F, r = Stage.ringSize() * (1 + gone * 0.5F), distance = (float) camera.distanceTo(at);
			// thin ones would disappear in the distance
			float thick = Math.max(0.55F, distance * 0.0052F) * (i == next ? 1.7F : 1.1F);
			// the one that counts has the colour of the goals on the screen, and what is done is green there too
			int rgb = i < next ? 0x3DE08A : i == next ? 0xFFB020 : 0xD8ECFF, core = i < next ? 0xC8FFE0 : i == next ? 0xFFE7A8 : 0xFFFFFF;
			Vec3 eye = camera.subtract(at);
			stack.pushPose();
			stack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			// a little shade around it: light alone is lost against a bright sky. Both come before the glass of the cockpit
			context.commandQueue().submitCustomGeometry(stack, Haze.glow(FLARE), (pose, buffer) -> {
				for (int p = 0; p < PARTS; p++) ribbon(pose, buffer, point(side, up, r, p), point(side, up, r, p + 1.06), eye, thick * 1.7F, alpha(strong * 0.42F) | 0x06121C);
			});
			context.commandQueue().order(B2Renderer.GLOW).submitCustomGeometry(stack, Haze.glow(FLARE), (pose, buffer) -> {
				for (int p = 0; p < PARTS; p++) {
					Vec3 from = point(side, up, r, p), to = point(side, up, r, p + 1.06);
					// a light runs around
					float run = 0.78F + 0.22F * Mth.sin((float) (p * Math.PI * 6 / PARTS) - time * 4);
					ribbon(pose, buffer, from, to, eye, thick, alpha(strong * run) | rgb);
					ribbon(pose, buffer, from, to, eye, thick * 0.36F, alpha(strong) | core);
				}
			});
			stack.popPose();
		}
	}

	private static int alpha(float k) {
		return Mth.clamp((int) (k * 255), 0, 255) << 24;
	}

	private static Vec3 point(Vec3 side, Vec3 up, float r, double part) {
		double a = part * Math.PI * 2 / PARTS;
		return side.scale(Math.cos(a) * r).add(up.scale(Math.sin(a) * r));
	}

	private static Vec3 facing(List<Vec3> at, int i) {
		Vec3 a = at.get(Math.max(0, i - 1)), b = at.get(Math.min(at.size() - 1, i + 1));
		return a.equals(b) ? new Vec3(0, 0, 1) : b.subtract(a).normalize();
	}

	/** A strip that always turns its broad side to the camera; the picture is brightest along its middle. */
	static void ribbon(PoseStack.Pose pose, VertexConsumer out, Vec3 from, Vec3 to, Vec3 eye, float width, int colour) {
		Vec3 across = to.subtract(from).cross(eye.subtract(from)).normalize().scale(width);
		Vec3[] p = {from.subtract(across), from.add(across), to.add(across), to.subtract(across)};
		for (int k = 0; k < 4; k++) out.addVertex(pose, (float) p[k].x, (float) p[k].y, (float) p[k].z).setColor(colour).setUv(k == 0 || k == 3 ? 0 : 1, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
	}
}
