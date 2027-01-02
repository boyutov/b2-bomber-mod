package io.github.boyutov.b2.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.Cannon;
import io.github.boyutov.b2.flight.LevelTerrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Rounds of the cannons on their way, as streaks of light, and what is heard of them. Only the picture: what they hit is decided by the server. */
public final class Shots {
	private static final class Shot {
		Vec3 at;
		final Vec3 step;
		final boolean mine;
		int age;

		Shot(Vec3 at, Vec3 step, boolean mine) {
			this.at = at;
			this.step = step;
			this.mine = mine;
		}
	}

	private static final List<Shot> ALL = new ArrayList<>();
	/** Rounds that come closer than this to the ear crack, because they are faster than sound, and those within the second distance hiss as well; blocks. */
	private static final double CRACK = 26, HISS = 6;
	/** Where the ear is, and its way of a tick. */
	private static Vec3 ear = Vec3.ZERO, drift = Vec3.ZERO;
	/** How many more may be heard now: a burst is not a single noise, but it is not hundreds of them either. */
	private static float room;

	private Shots() {
	}

	/** @param step way of a tick, @param mine fired by this player, who hears nothing of them */
	public static void add(Vec3 at, Vec3 step, boolean mine) {
		if (ALL.size() < 400) ALL.add(new Shot(at, step, mine));
	}

	static void clear() {
		ALL.clear();
	}

	static void tick(ClientLevel level) {
		Vec3 now = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		drift = now.distanceToSqr(ear) < 20 * 20 ? now.subtract(ear) : Vec3.ZERO;
		ear = now;
		room = Math.min(2, room + 0.6F);
		ALL.removeIf(s -> fly(level, s));
	}

	/** One goes past the ear in this tick: a clap first, and close to it the torn air. @param part of its way in this tick after which it has gone */
	private static void pass(Shot s, Vec3 from, double part) {
		Vec3 way = s.step.subtract(drift);
		double at = ear.subtract(from).dot(way) / way.lengthSqr();
		if (at < 0 || at >= 1 || at > part) return;
		Vec3 nearest = from.add(way.scale(at));
		double off = nearest.distanceTo(ear);
		if (off > CRACK || room < 1) return;
		room--;
		boolean glass = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() instanceof B2Entity && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		float loud = (float) (1 - off / CRACK * 0.75) * (glass ? 0.3F : 1), any = (float) Math.random() * 0.16F - 0.08F;
		// what has passed farther away has lost its edge
		if (off > 0.5) Audio.play("shot_crack", nearest, loud, (glass ? 0.72F : (float) (1.06 - off / CRACK * 0.3)) + any, 0);
		if (off < HISS && !glass) Audio.play("shot_whiz", nearest, 0.9F, 1 + any * 2, 0);
	}

	/** @return whether its way has ended */
	private static boolean fly(ClientLevel level, Shot s) {
		if (s.age++ > Cannon.LIFE) return true;
		Vec3 from = s.at, to = from.add(s.step);
		s.at = to;
		if (!LevelTerrain.loaded(level, Mth.floor(to.x), Mth.floor(to.z))) return true;
		Vec3 way = s.step.normalize();
		double length = s.step.length();
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof B2Entity a) || a.distanceToSqr(from) > 60 * 60) continue;
			// it begins inside the aircraft that has fired it
			double at = a.pick(from, way, length);
			if (at < (s.age == 1 ? 7 : 0)) continue;
			if (!s.mine) pass(s, from, at / length);
			return true;
		}
		BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
		if (!s.mine) pass(s, from, hit.getType() == HitResult.Type.MISS ? 1 : hit.getLocation().distanceTo(from) / length);
		if (hit.getType() == HitResult.Type.MISS) return false;
		Effects.dirt(level, hit, way);
		return true;
	}

	static boolean any() {
		return !ALL.isEmpty();
	}

	/** Each one as a short line of light with a glow: the one who has fired sees only its end. */
	static void draw(PoseStack.Pose pose, VertexConsumer out, Vec3 camera, Quaternionf facing, float partial) {
		for (Shot s : ALL) {
			Vector3f head = s.at.add(s.step.scale(partial - 1)).subtract(camera).toVector3f(), tail = s.step.toVector3f().mul(s.age > 1 ? -0.42F : -Math.min(0.42F, partial)).add(head);
			float distance = Math.max(1, head.length()), width = 0.09F + distance * 0.0016F, k = Mth.clamp(1.15F - (float) s.age / Cannon.LIFE, 0.25F, 1) * Mth.clamp((distance - 1.5F) / 5, 0, 1);
			streak(pose, out, tail, head, width * 2.6F, 0xFF8A2A, 0.55F * k);
			streak(pose, out, tail, head, width, 0xFFF0C0, k);
			float glow = 0.45F + distance * 0.021F;
			B2Renderer.halo(pose, out, tail, facing, glow, 0xFF5A14, k);
			B2Renderer.halo(pose, out, tail, facing, glow * 0.45F, 0xFFF2C8, k);
		}
	}

	/** A line of light between two points, turned to the camera in the origin. */
	private static void streak(PoseStack.Pose pose, VertexConsumer out, Vector3f tail, Vector3f head, float width, int rgb, float alpha) {
		Vector3f side = new Vector3f(head).sub(tail).cross(head);
		if (side.lengthSquared() < 1e-6F) return;
		// only the front of a face is drawn
		side.normalize(-width);
		int colour = Mth.clamp((int) (alpha * 255), 0, 255) << 24 | rgb;
		vertex(pose, out, tail.x - side.x, tail.y - side.y, tail.z - side.z, colour, 0, 0);
		vertex(pose, out, tail.x + side.x, tail.y + side.y, tail.z + side.z, colour, 1, 0);
		vertex(pose, out, head.x + side.x, head.y + side.y, head.z + side.z, colour, 1, 1);
		vertex(pose, out, head.x - side.x, head.y - side.y, head.z - side.z, colour, 0, 1);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, int colour, float u, float v) {
		out.addVertex(pose, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
	}
}
