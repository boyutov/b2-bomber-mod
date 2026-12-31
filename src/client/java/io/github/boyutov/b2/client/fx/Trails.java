package io.github.boyutov.b2.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.client.render.Haze;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Long ribbons in the air: condensation trails and the vortices of the wing tips. Also the flashes and shock rings of explosions. */
public final class Trails {
	private static final Identifier TRAIL = B2Mod.id("textures/effect/trail.png"), SHOCK = B2Mod.id("textures/effect/shock.png");
	private static final int SKY_LIGHT = 15 << 20;
	/** Half the width of a line compared with its distance, at least: anything smaller falls between the pixels. Flashes do not get smaller than at this distance. */
	private static final float THREAD = 0.00075F, SPARK = 1500;

	private record Node(Vec3 at, long born, float strength) {
	}

	/** One ribbon; keeps fading after its aircraft is gone. */
	public static final class Ribbon {
		private final ArrayDeque<Node> nodes = new ArrayDeque<>();
		private final int life;
		private final float width, growth, alpha;
		private long touched;

		/** @param growth blocks per tick by which the ribbon widens with age */
		public Ribbon(int life, float width, float growth, float alpha) {
			this.life = life;
			this.width = width;
			this.growth = growth;
			this.alpha = alpha;
			ALL.add(this);
		}

		public void add(Vec3 at, float strength) {
			touched = now;
			Node last = nodes.peekLast();
			if (last != null && last.at.distanceToSqr(at) < 0.3) return;
			nodes.add(new Node(at, now, strength));
		}
	}

	private record Flash(Vec3 at, long born, int life, float size, int rgb, boolean ring) {
	}

	private static final List<Ribbon> ALL = new ArrayList<>();
	private static final List<Flash> FLASHES = new ArrayList<>();
	private static long now;

	private Trails() {
	}

	public static void flash(Vec3 at, float size, int life, int rgb) {
		FLASHES.add(new Flash(at, now, life, size, rgb, false));
	}

	/** A pressure wave that runs over the ground. */
	public static void ring(Vec3 at, float size, int life) {
		FLASHES.add(new Flash(at, now, life, size, 0xFFFFFF, true));
	}

	public static void tick() {
		now++;
		for (Iterator<Ribbon> it = ALL.iterator(); it.hasNext(); ) {
			Ribbon r = it.next();
			while (!r.nodes.isEmpty() && now - r.nodes.peekFirst().born > r.life) r.nodes.removeFirst();
			if (r.nodes.isEmpty() && now - r.touched > 200) it.remove();
		}
		FLASHES.removeIf(f -> now - f.born > f.life);
	}

	public static void clear() {
		ALL.clear();
		FLASHES.clear();
	}

	/** A ribbon that was dropped after a long pause has to be registered again. */
	public static boolean alive(Ribbon ribbon) {
		return ALL.contains(ribbon);
	}

	/** Brightness of the sky, 0.2 at night to 1 by day. */
	public static float daylight(Level level) {
		if (level == null) return 1;
		double t = Mth.positiveModulo(level.getDayTime() / 24000.0 - 0.25, 1.0), angle = (t * 2 + 0.5 - Math.cos(t * Math.PI) / 2) / 3;
		return Mth.clamp((float) Math.cos(angle * Math.PI * 2) * 2 + 0.5F, 0.2F, 1);
	}

	public static void render(WorldRenderContext context) {
		if (ALL.isEmpty() && FLASHES.isEmpty() && !Shots.any()) return;
		Vec3 camera = context.worldState().cameraRenderState.pos;
		Quaternionf facing = new Quaternionf(context.worldState().cameraRenderState.orientation);
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack stack = context.matrices();
		int g = (int) (255 * daylight(Minecraft.getInstance().level)), white = g << 16 | g << 8 | g;
		for (Ribbon r : ALL) {
			if (r.nodes.size() < 2) continue;
			List<Node> nodes = List.copyOf(r.nodes);
			context.commandQueue().order(B2Renderer.RIBBONS).submitCustomGeometry(stack, Haze.trail(TRAIL), (pose, out) -> ribbon(pose, out, r, nodes, camera, partial, white));
		}
		if (Shots.any()) context.commandQueue().order(B2Renderer.FLASHES).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, out) -> Shots.draw(pose, out, camera, facing, partial));
		if (FLASHES.isEmpty()) return;
		List<Flash> flashes = List.copyOf(FLASHES);
		context.commandQueue().order(B2Renderer.FLASHES).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, out) -> {
			for (Flash f : flashes) {
				if (f.ring) continue;
				float t = (now - f.born + partial) / f.life, k = Math.max(0, 1 - t);
				Vector3f p = f.at.subtract(camera).toVector3f();
				B2Renderer.halo(pose, out, p, facing, f.size * Math.max(1, p.length() / SPARK) * (0.55F + 0.6F * Mth.sqrt(Math.max(0, t))), f.rgb, k * k);
			}
		});
		context.commandQueue().order(B2Renderer.RIBBONS).submitCustomGeometry(stack, Haze.trail(SHOCK), (pose, out) -> {
			for (Flash f : flashes) {
				if (!f.ring) continue;
				float t = (now - f.born + partial) / f.life, r = f.size * (1 - (1 - t) * (1 - t)), k = Math.max(0, 1 - t) * 0.7F;
				Vector3f p = f.at.subtract(camera).toVector3f();
				int c = (int) (k * 255) << 24 | white;
				for (int side = 0; side < 2; side++) {
					for (int i = 0; i < 4; i++) {
						int n = side == 0 ? i : 3 - i;
						float a = n == 0 || n == 3 ? -1 : 1, b = n < 2 ? -1 : 1;
						vertex(pose, out, p.x + a * r, p.y + 0.4F, p.z + b * r, c, (a + 1) / 2, (b + 1) / 2, SKY_LIGHT | 0xF0);
					}
				}
			}
		});
	}

	private static void ribbon(PoseStack.Pose pose, VertexConsumer out, Ribbon r, List<Node> nodes, Vec3 camera, float partial, int white) {
		float run = 0, px = 0, py = 0, pz = 0, qx = 0, qy = 0, qz = 0, pu = 0;
		int pc = 0;
		Vector3f side = new Vector3f();
		for (int i = 0; i < nodes.size(); i++) {
			Node n = nodes.get(i);
			Vector3f p = n.at.subtract(camera).toVector3f();
			Vector3f along = (i + 1 < nodes.size() ? nodes.get(i + 1).at.subtract(n.at) : n.at.subtract(nodes.get(i - 1).at)).toVector3f();
			if (i > 0) run += (float) n.at.distanceTo(nodes.get(i - 1).at);
			float age = now - n.born + partial, t = age / r.life, thin = r.width + r.growth * age, w = Math.max(thin, p.length() * THREAD);
			along.cross(p, side);
			if (side.lengthSquared() < 1e-6F) side.set(0, 1, 0);
			side.normalize(w);
			float a = r.alpha * n.strength * Mth.clamp(age / 3F, 0, 1) * (1 - t) * Mth.clamp((p.length() - 2) / 14F, 0, 1) * Mth.sqrt(thin / w);
			int c = Mth.clamp((int) (a * 255), 0, 255) << 24 | white;
			float ax = p.x + side.x, ay = p.y + side.y, az = p.z + side.z, bx = p.x - side.x, by = p.y - side.y, bz = p.z - side.z, u = run / 22;
			if (i > 0 && (pc >>> 24 | c >>> 24) != 0) {
				vertex(pose, out, px, py, pz, pc, pu, 0, SKY_LIGHT);
				vertex(pose, out, qx, qy, qz, pc, pu, 1, SKY_LIGHT);
				vertex(pose, out, bx, by, bz, c, u, 1, SKY_LIGHT);
				vertex(pose, out, ax, ay, az, c, u, 0, SKY_LIGHT);
			}
			px = ax;
			py = ay;
			pz = az;
			qx = bx;
			qy = by;
			qz = bz;
			pc = c;
			pu = u;
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, int colour, float u, float v, int light) {
		out.addVertex(pose, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
	}
}
