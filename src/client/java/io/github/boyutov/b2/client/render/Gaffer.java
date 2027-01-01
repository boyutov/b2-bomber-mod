package io.github.boyutov.b2.client.render;

import io.github.boyutov.b2.client.model.Scenery;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.Stand;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Puts somebody into the right light. The game lights everybody from above and from everywhere; here the sun or the lamps of the room shine from where they
 * are, and in a scene there are also the lights of the film: one on the face from beside the camera, one from behind along his outline.
 */
public final class Gaffer {
	/** What falls on somebody: some lights from one direction each, and the rest from everywhere. */
	public static final class Light {
		private static final int MOST = 6;
		private final float[] to = new float[MOST * 3], tint = new float[MOST * 3], strength = new float[MOST], wrap = new float[MOST], lift = new float[MOST];
		private final float[] around = {0.62F, 0.64F, 0.67F};
		private int count;
		private float block, sky;

		void set(float block, float sky) {
			this.block = block;
			this.sky = sky;
		}

		/** What comes from everywhere. */
		void ambient(float r, float g, float b) {
			around[0] = r;
			around[1] = g;
			around[2] = b;
		}

		/** What {@link #fall} has found out. */
		public int colour = -1, coords = LightTexture.FULL_BRIGHT;

		/** @param to where it comes from, as the figure sees it, @param wrap how far it reaches around, @param lift levels of light that it adds to a dark place */
		void add(Vector3f to, float strength, float wrap, float lift, float r, float g, float b) {
			if (count == MOST || strength <= 0) return;
			int i = count++;
			this.to[i * 3] = to.x;
			this.to[i * 3 + 1] = to.y;
			this.to[i * 3 + 2] = to.z;
			this.strength[i] = strength;
			this.wrap[i] = wrap;
			this.lift[i] = lift;
			tint[i * 3] = r;
			tint[i * 3 + 1] = g;
			tint[i * 3 + 2] = b;
		}

		/** Light on a surface. @param shade how much of it arrives there */
		public void fall(Vector3f n, float shade) {
			float up = 0.09F * n.y, r = around[0] + up, g = around[1] + up, b = around[2] + up, more = 0;
			for (int i = 0; i < count; i++) {
				float k = n.x * to[i * 3] + n.y * to[i * 3 + 1] + n.z * to[i * 3 + 2];
				k = (k + wrap[i]) / (1 + wrap[i]);
				if (k <= 0) continue;
				more += k * lift[i];
				k *= strength[i];
				r += k * tint[i * 3];
				g += k * tint[i * 3 + 1];
				b += k * tint[i * 3 + 2];
			}
			colour = 0xFF000000 | byte_(r * shade) << 16 | byte_(g * shade) << 8 | byte_(b * shade);
			// in a dark place a light makes more than the colour brighter
			coords = pack(Math.min(15, Math.max(block, Math.min(block + more, 14))), sky);
		}

		/** For what shines in the light: eyes and tears. */
		public int bright() {
			return pack(Math.min(15, block + 4), sky);
		}

		private static int byte_(float v) {
			return Mth.clamp((int) (v * 255 + 0.5F), 0, 255);
		}

		private static int pack(float block, float sky) {
			return (int) (block * 16) | (int) (sky * 16) << 16;
		}
	}

	private Gaffer() {
	}

	/** @param at the middle of somebody, @param back turns directions of the world into what he sees, @param on the scenery in which he is, or null */
	static Light at(Vec3 at, Quaternionf back, float partial, @Nullable Stand on) {
		Light l = new Light();
		Minecraft game = Minecraft.getInstance();
		ClientLevel level = game.level;
		if (level == null) return l;
		if (on instanceof SetEntity set) {
			room(l, set, at, back, partial);
			return l;
		}
		// light in the blocks around him, without steps from block to block
		float x = (float) at.x, y = (float) at.y, z = (float) at.z;
		l.block = soft(level, LightLayer.BLOCK, at);
		// right beside a lamp a face would be nothing but white on film
		if (Director.active() && l.block > 11) l.block = 11 + (l.block - 11) * 0.35F;
		l.sky = soft(level, LightLayer.SKY, at);
		Vector3f lamp = new Vector3f(
				of(level, LightLayer.BLOCK, x + 2, y, z) - of(level, LightLayer.BLOCK, x - 2, y, z),
				1.4F * (of(level, LightLayer.BLOCK, x, y + 1.6F, z) - of(level, LightLayer.BLOCK, x, y - 1, z)) + 1.2F,
				of(level, LightLayer.BLOCK, x, y, z + 2) - of(level, LightLayer.BLOCK, x, y, z - 2)).normalize();
		float day = (level.getDayTime() + partial) / 24000F - 0.25F;
		day = Mth.frac(day);
		float eased = 0.5F - Mth.cos(day * Mth.PI) / 2, angle = (day * 2 + eased) / 3 * Mth.TWO_PI, high = Mth.cos(angle), open = Mth.clamp((l.sky - 6) / 8, 0, 1);
		Vector3f main;
		if (open > 0.1F && high > -0.12F) {
			main = new Vector3f(-Mth.sin(angle), Math.max(high, 0.12F), 0.25F).normalize();
			float low = Mth.clamp(1 - high * 2.2F, 0, 1), wet = 1 - 0.75F * level.getRainLevel(partial);
			l.add(turned(main, back), 0.44F * open * wet, 0.15F, 0, 1, Mth.lerp(low, 0.97F, 0.74F), Mth.lerp(low, 0.90F, 0.46F));
			l.around[0] -= 0.07F * open * low;
			l.around[1] -= 0.05F * open * low;
			if (l.block > l.sky) l.add(turned(lamp, back), 0.16F, 0.3F, 0, 1, 0.90F, 0.76F);
		} else {
			main = l.block > 2 ? lamp : new Vector3f(0.3F, 0.9F, 0.2F).normalize();
			l.add(turned(main, back), 0.36F, 0.25F, 0, 1, 0.93F, 0.82F);
		}
		if (Director.active()) film(l, game.gameRenderer.getMainCamera(), at, back, main, open * Mth.clamp(high * 4, 0, 1));
		if (on instanceof B2Entity a) {
			// in an aircraft the instruments shine up to him, and a fire behind him does as well
			float night = (1 - Mth.clamp(high * 3 + 0.35F, 0, 1)) * (1 - Mth.clamp((l.block - 2) / 7, 0, 1));
			l.add(new Vector3f(0, -0.42F, 0.9F).normalize(), 0.14F + 0.28F * night, 0.45F, 8.5F * night, 0.74F, 1, 0.88F);
			if (a.hull() < 45) {
				float blaze = 0.7F + 0.3F * Mth.sin((a.tickCount + partial) * 0.9F) * Mth.sin((a.tickCount + partial) * 0.37F);
				l.add(new Vector3f(0.5F, 0.2F, -0.85F).normalize(), 0.9F * blaze, 0.30F, 8 * blaze, 1, 0.52F, 0.20F);
			}
		}
		return l;
	}

	/** In a scenery only its own lamps count. */
	private static void room(Light l, SetEntity set, Vec3 at, Quaternionf back, float partial) {
		Scenery s = Scenery.of(set.kind());
		float current = SetRenderer.current(set, set.tickCount + partial);
		Quaternionf out = set.attitude(partial);
		Vector3f here = at.subtract(set.getPosition(partial)).toVector3f();
		out.conjugate(new Quaternionf()).transform(here);
		l.set(15, 15);
		l.ambient(s.around.x * 1.7F, s.around.y * 1.7F, s.around.z * 1.7F);
		for (Scenery.Lamp lamp : s.lamps) {
			Vector3f to = new Vector3f(lamp.x() - here.x, lamp.y() - here.y, lamp.z() - here.z);
			float far = to.length(), k = lamp.power() * 2 / (1 + far * far) * (lamp.main() ? current : 1);
			if (k < 0.02F) continue;
			l.add(back.transform(out.transform(to.div(Math.max(0.01F, far)))), k * 1.15F, 0.30F, 0, lamp.r(), lamp.g(), lamp.b());
		}
		Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		Vec3 way = camera.position().subtract(at);
		if (!Director.active() || way.lengthSqr() < 0.01 || way.lengthSqr() > 400) return;
		// only a little light along his outline: the rest is for the lamps
		Vector3f to = new Vector3f((float) way.x, 0, (float) way.z).normalize(), right = new Vector3f(-to.z, 0, to.x);
		Vector3f rim = new Vector3f(to).mul(-0.80F).add(new Vector3f(right).mul(-0.5F)).add(0, 0.45F, 0).normalize();
		l.add(back.transform(rim), 0.20F, -0.10F, 0, 0.74F, 0.84F, 1);
	}

	private static void film(Light l, Camera camera, Vec3 at, Quaternionf back, Vector3f main, float day) {
		Vec3 way = camera.position().subtract(at);
		if (way.lengthSqr() < 0.01 || way.lengthSqr() > 1600) return;
		Vector3f to = new Vector3f((float) way.x, 0, (float) way.z);
		if (to.lengthSquared() < 1e-4F) return;
		to.normalize();
		Vector3f right = new Vector3f(-to.z, 0, to.x);
		// on the side from which the light comes anyway
		film(l, to, right, right.dot(main) < 0 ? -1 : 1, back, 1 - day, Stage.alarm(), Stage.cold());
	}

	/** The lights that belong to the camera. @param to the way to it, @param right the other way across, @param dark how much they are needed, @param red an alarm, @param cold moonlight from behind */
	static void film(Light l, Vector3f to, Vector3f right, float side, Quaternionf back, float dark, float red, float cold) {
		Vector3f key = new Vector3f(to).mul(0.62F).add(new Vector3f(right).mul(0.62F * side)).add(0, 0.46F, 0).normalize();
		Vector3f rim = new Vector3f(to).mul(-0.86F).add(new Vector3f(right).mul(-0.42F * side)).add(0, 0.50F, 0).normalize();
		l.add(turned(key, back), 0.15F + 0.07F * dark, 0.35F, 2.2F * dark, 1, Mth.lerp(red, 0.94F, 0.46F), Mth.lerp(red, Mth.lerp(cold, 0.86F, 1.0F), 0.40F));
		l.add(turned(rim, back), 0.42F, -0.12F, 6.5F * dark, Mth.lerp(cold, 1, 0.72F), Mth.lerp(cold, 0.93F, 0.86F), Mth.lerp(cold, 0.80F, 1));
		for (int i = 0; i < 3; i++) l.around[i] *= 0.94F;
	}

	/** A direction of the world, as somebody sees it who faces somewhere. */
	private static Vector3f turned(Vector3f way, Quaternionf back) {
		return back.transform(way, new Vector3f());
	}

	private static float of(ClientLevel level, LightLayer layer, double x, double y, double z) {
		return level.getBrightness(layer, BlockPos.containing(x, y, z));
	}

	/** Between the middles of the blocks around a place. A block without any light is solid and does not count. */
	private static float soft(ClientLevel level, LightLayer layer, Vec3 at) {
		double x = at.x - 0.5, y = at.y, z = at.z - 0.5;
		int x0 = Mth.floor(x), z0 = Mth.floor(z);
		float fx = (float) (x - x0), fz = (float) (z - z0), sum = 0, weight = 0;
		for (int i = 0; i < 4; i++) {
			BlockPos p = new BlockPos(x0 + (i & 1), Mth.floor(y), z0 + (i >> 1));
			if (level.getBlockState(p).isSolidRender()) continue;
			float w = ((i & 1) == 0 ? 1 - fx : fx) * (i < 2 ? 1 - fz : fz);
			sum += w * level.getBrightness(layer, p);
			weight += w;
		}
		return weight < 0.01F ? of(level, layer, at.x, at.y, at.z) : sum / weight;
	}
}
