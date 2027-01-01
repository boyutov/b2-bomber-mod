package io.github.boyutov.b2.client.story;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.client.fx.Trails;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.client.render.Haze;
import io.github.boyutov.b2.story.land.Glow;
import io.github.boyutov.b2.story.land.Port;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The towns, the runways and the lighthouse at night, as points of light that are seen for miles. */
public final class Lamps {
	/** Nobody sees farther than this, blocks. */
	private static final double REACH = 7500;
	/** One turn of the lighthouse, seconds. */
	private static final double TURN = 9;

	private Lamps() {
	}

	public static void render(WorldRenderContext context) {
		if (!Stage.here()) return;
		Minecraft game = Minecraft.getInstance();
		ClientLevel level = game.level;
		float partial = game.getDeltaTracker().getGameTimeDeltaPartialTick(false), rain = level.getRainLevel(partial), dark = Mth.clamp((0.78F - Trails.daylight(level)) / 0.4F + rain * 0.35F, 0, 1);
		if (dark <= 0.02F) return;
		List<Glow.Lamp> lamps = Glow.lamps();
		Vec3 camera = context.worldState().cameraRenderState.pos;
		Quaternionf facing = new Quaternionf(context.worldState().cameraRenderState.orientation);
		// in the rain nothing is seen far away
		double clear = Mth.lerp(rain, 5200, 1700), time = (level.getGameTime() % 1000000L + partial) / 20;
		PoseStack stack = context.matrices();
		context.commandQueue().order(B2Renderer.HALOS).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, out) -> {
			for (Glow.Lamp l : lamps) {
				double x = l.x() - camera.x, y = l.y() - camera.y, z = l.z() - camera.z, far = Math.sqrt(x * x + y * y + z * z);
				if (far > REACH || far < 40) continue;
				// from far away many of them melt into one
				float share = far < 900 ? 1 : (float) Math.max(0.3, 900 / far * 1.15);
				if (l.rank() > share) continue;
				float k = dark * (float) (Math.exp(-far / clear) * Mth.clamp((far - 40) / 110, 0, 1));
				if (l.blinks()) k *= Mth.positiveModulo(time + l.rank() * 2, 2.0) < 0.9 ? 1.4F : 0.12F;
				else k *= 0.62F + 0.38F * l.rank() / share;
				if (k < 0.012F) continue;
				// a lamp behind a window is seen from outside
				double near = 1 - Math.min(24, far * 0.12) / far;
				B2Renderer.halo(pose, out, new Vector3f((float) (x * near), (float) (y * near), (float) (z * near)), facing, (float) (0.7 + far * (l.blinks() ? 0.0056 : 0.0044)) * (0.8F + 0.5F * l.rank()), l.rgb(), Math.min(1, k * 1.5F));
				// and where there are many, the air above the roofs glows as well
				if (l.rank() < 0.05F && !l.blinks() && far > 300) B2Renderer.halo(pose, out, new Vector3f((float) (x * near), (float) (y * near) + 6, (float) (z * near)), facing, (float) (22 + far * 0.016), l.rgb(), 0.10F * dark * (float) Math.exp(-far / (clear * 1.4)));
			}
			lighthouse(pose, out, camera, facing, time, dark, clear);
		});
	}

	/** Two beams that go round, and the flash when one of them meets the eye. */
	private static void lighthouse(PoseStack.Pose pose, VertexConsumer out, Vec3 camera, Quaternionf facing, double time, float dark, double clear) {
		Vec3 lamp = new Vec3(Port.LIGHT_X + 0.5, Port.LIGHT_Y + 0.5, Port.LIGHT_Z + 0.5), to = camera.subtract(lamp);
		double far = to.length();
		if (far > REACH || far < 8) return;
		double a = time / TURN * Math.PI * 2;
		Vector3f at = lamp.subtract(camera).scale(1 - Math.min(6, far * 0.1) / far).toVector3f();
		float flash = 0;
		for (int side = 0; side < 2; side++) {
			Vec3 beam = new Vec3(Math.cos(a + side * Math.PI), -0.012, Math.sin(a + side * Math.PI));
			flash += (float) Math.pow(Math.max(0, beam.dot(to) / far), 260);
			if (far < 2600) beam(pose, out, lamp, beam, camera, dark * 0.20F);
		}
		float k = dark * (float) Math.exp(-far / (clear * 1.9));
		B2Renderer.halo(pose, out, at, facing, (float) (1.6 + far * 0.0048), 0xFFF2CC, Math.min(1, k));
		if (flash > 0.02F) B2Renderer.halo(pose, out, at, facing, (float) (6 + far * 0.021) * flash, 0xFFF8E4, Math.min(1, flash * k * 1.5F));
	}

	/** A long strip of light that always turns its broad side to the camera and fades towards its end. */
	private static void beam(PoseStack.Pose pose, VertexConsumer out, Vec3 lamp, Vec3 way, Vec3 camera, float bright) {
		int parts = 6;
		double length = 420;
		for (int i = 0; i < parts; i++) {
			double s = i * length / parts, t = (i + 1) * length / parts;
			Vec3 from = lamp.add(way.scale(s)).subtract(camera), end = lamp.add(way.scale(t)).subtract(camera), across = way.cross(from);
			if (across.lengthSqr() < 1e-4) return;
			across = across.normalize();
			float a = bright * (1 - (float) i / parts), b = bright * (1 - (float) (i + 1) / parts);
			corner(pose, out, from.subtract(across.scale(0.9 + s * 0.045)), 0, a);
			corner(pose, out, from.add(across.scale(0.9 + s * 0.045)), 1, a);
			corner(pose, out, end.add(across.scale(0.9 + t * 0.045)), 1, b);
			corner(pose, out, end.subtract(across.scale(0.9 + t * 0.045)), 0, b);
		}
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer out, Vec3 p, float u, float alpha) {
		out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(Mth.clamp((int) (alpha * 255), 0, 255) << 24 | 0xFFF4D2).setUv(u, 0.5F).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
	}
}
