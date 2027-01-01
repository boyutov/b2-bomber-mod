package io.github.boyutov.b2.client.story;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.client.render.Haze;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Lightning over the whole strait: a bolt from the clouds to the sea, the sky that lights up, and the thunder that comes later. */
public final class Thunder {
	/** When the sky is bright after a bolt, ticks: it flickers. */
	private static final boolean[] BRIGHT = {true, true, true, false, true, true, false, false, true, true, true, false, true};

	private record Bolt(List<Vec3[]> strokes, long since) {
	}

	private static final List<Bolt> BOLTS = new ArrayList<>();

	private Thunder() {
	}

	static void clear() {
		BOLTS.clear();
	}

	/** @param foot where it meets the ground */
	static void strike(Vec3 foot) {
		Minecraft game = Minecraft.getInstance();
		if (game.level == null) return;
		Vec3 eye = game.gameRenderer.getMainCamera().position();
		Random random = new Random();
		double top = Math.max(eye.y + 170 + 160 * random.nextDouble(), 420);
		List<Vec3[]> strokes = new ArrayList<>();
		Vec3[] stem = stroke(random, new Vec3(foot.x + (random.nextDouble() - 0.5) * 190, top, foot.z + (random.nextDouble() - 0.5) * 190), foot, 30);
		strokes.add(stem);
		for (int i = 2 + random.nextInt(4); i > 0; i--) {
			Vec3 from = stem[3 + random.nextInt(20)];
			double a = random.nextDouble() * Math.PI * 2, far = (top - foot.y) * (0.08 + 0.17 * random.nextDouble());
			strokes.add(stroke(random, from, from.add(Math.cos(a) * far, -far * (0.7 + random.nextDouble()), Math.sin(a) * far), 9));
		}
		BOLTS.add(new Bolt(strokes, Stage.now()));
		// the nearer, the sharper
		double far = foot.subtract(eye).horizontalDistance();
		game.level.playLocalSound(foot.x, eye.y, foot.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, (float) Mth.clamp(far / 9, 12, 160), 0.72F + 0.2F * random.nextFloat() + (far < 300 ? 0.1F : 0), true);
	}

	/** A crooked line: the middle of every piece is moved to the side, again and again. */
	private static Vec3[] stroke(Random random, Vec3 from, Vec3 to, int parts) {
		Vec3[] p = new Vec3[parts + 1];
		double wide = from.distanceTo(to) / parts * 0.75;
		Vec3 off = Vec3.ZERO;
		for (int i = 0; i <= parts; i++) {
			double t = (double) i / parts;
			if (i > 0 && i < parts) off = off.scale(0.86).add((random.nextDouble() - 0.5) * wide * 1.7, (random.nextDouble() - 0.5) * wide * 0.5, (random.nextDouble() - 0.5) * wide * 1.7);
			p[i] = from.lerp(to, t).add(i == parts ? Vec3.ZERO : off);
		}
		return p;
	}

	static void tick(Minecraft game) {
		BOLTS.removeIf(b -> Stage.now() - b.since > BRIGHT.length);
		if (game.level == null) return;
		for (Bolt b : BOLTS) {
			int age = (int) (Stage.now() - b.since);
			if (age < BRIGHT.length && BRIGHT[age]) game.level.setSkyFlashTime(2);
		}
	}

	/** How much the whole sky lights up now, 0 to 1. */
	public static float light() {
		float most = 0;
		for (Bolt b : BOLTS) {
			int age = (int) (Stage.now() - b.since);
			if (age < BRIGHT.length && BRIGHT[age]) most = Math.max(most, 1 - (float) age / BRIGHT.length * 0.7F);
		}
		return most * (Minecraft.getInstance().options.hideLightningFlash().get() ? 0.3F : 1);
	}

	public static void render(WorldRenderContext context) {
		if (BOLTS.isEmpty()) return;
		boolean calm = Minecraft.getInstance().options.hideLightningFlash().get();
		Vec3 eye = context.worldState().cameraRenderState.pos;
		PoseStack stack = context.matrices();
		List<Bolt> bolts = List.copyOf(BOLTS);
		context.commandQueue().order(B2Renderer.FLASHES).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, out) -> {
			for (Bolt b : bolts) {
				int age = (int) (Stage.now() - b.since);
				if (age >= BRIGHT.length) continue;
				float k = (BRIGHT[age] ? 1 : 0.35F) * (1 - (float) age / BRIGHT.length * 0.6F) * (calm ? 0.5F : 1);
				for (int s = 0; s < b.strokes.size(); s++) draw(pose, out, b.strokes.get(s), eye, s == 0 ? 1 : 0.45F, k);
			}
		});
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer out, Vec3[] p, Vec3 eye, float thick, float k) {
		for (int i = 0; i + 1 < p.length; i++) {
			Vec3 a = p[i].subtract(eye), b = p[i + 1].subtract(eye), on = b.subtract(a).scale(0.06);
			float far = (float) a.length(), wide = thick * (0.5F + far * 0.0024F);
			RingsView.ribbon(pose, out, a.subtract(on), b.add(on), Vec3.ZERO, wide * 9, (int) (k * 70) << 24 | 0x8FA8FF);
			RingsView.ribbon(pose, out, a.subtract(on), b.add(on), Vec3.ZERO, wide * 1.6F, (int) (k * 255) << 24 | 0xE4ECFF);
		}
	}
}
