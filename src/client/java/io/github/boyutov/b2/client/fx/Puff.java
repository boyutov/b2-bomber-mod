package io.github.boyutov.b2.client.fx;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.Haze;
import io.github.boyutov.b2.flight.LevelTerrain;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.QuadParticleRenderState;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/** One particle of smoke, fire, vapour or sparks with its own growth, drift and colour. */
public final class Puff extends SingleQuadParticle {
	/** Where the kinds of puffs lie on the picture: corner and size of the first cell, cells in a row, number of cells. */
	public enum Sheet {
		FIRE(0, 0, 192, 8, 32), SMOKE(0, 768, 256, 8, 8), VAPOR(1536, 0, 256, 2, 2), SPARK(1536, 256, 64, 1, 1);

		private static final float WIDTH = 2048, HEIGHT = 1024;
		final int x, y, size, row, count;

		Sheet(int x, int y, int size, int row, int count) {
			this.x = x;
			this.y = y;
			this.size = size;
			this.row = row;
			this.count = count;
		}

		float u(int cell, boolean end) {
			return (x + cell % row * size + (end ? size - 0.5F : 0.5F)) / WIDTH;
		}

		float v(int cell, boolean end) {
			return (y + cell / row * size + (end ? size - 0.5F : 0.5F)) / HEIGHT;
		}
	}

	/** A smooth picture of its own: the sprites of the game are small and drawn with hard pixels. */
	private static final Identifier PICTURE = B2Mod.id("textures/effect/puffs.png");
	private static Layer layer;

	private final Sheet sheet;
	private int cell;
	private final boolean flipbook, glows, dense;
	private final float from, to, strength, rise, turn;
	private final int delay;
	/** Distance in front of the camera in the current frame. */
	float depth;

	private Puff(Builder b, ClientLevel level, Vec3 at) {
		super(level, at.x, at.y, at.z, Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES).missingSprite());
		this.sheet = b.sheet;
		this.flipbook = b.flipbook;
		this.glows = b.glows;
		this.dense = b.dense;
		this.from = b.from;
		this.to = b.to;
		this.strength = b.alpha;
		this.rise = b.rise;
		this.delay = b.delay;
		this.friction = b.friction;
		this.gravity = 0;
		this.hasPhysics = false;
		this.lifetime = Math.max(1, (int) (b.life * (0.8F + random.nextFloat() * 0.4F))) + delay;
		this.xd = b.velocity.x / 20;
		this.yd = b.velocity.y / 20;
		this.zd = b.velocity.z / 20;
		float shade = 1 - b.vary * random.nextFloat();
		setColor((b.rgb >> 16 & 255) / 255F * shade, (b.rgb >> 8 & 255) / 255F * shade, (b.rgb & 255) / 255F * shade);
		this.turn = (random.nextFloat() - 0.5F) * b.turn;
		this.roll = this.oRoll = b.turn == 0 ? 0 : random.nextFloat() * 6.283F;
		this.quadSize = from;
		this.alpha = 0;
		this.cell = flipbook ? 0 : random.nextInt(sheet.count);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		oRoll = roll;
		if (age++ >= lifetime) {
			remove();
			return;
		}
		if (age <= delay) return;
		float t = life(0);
		if (flipbook) {
			cell = Math.min(sheet.count - 1, (int) (t * sheet.count));
			alpha = strength;
		} else {
			alpha = strength * (dense ? 1 : Math.min(1, t * 9)) * (t < 0.35F ? 1 : 1 - (t - 0.35F) / 0.65F);
		}
		yd += rise / 400;
		move(xd, yd, zd);
		xd *= friction;
		yd *= friction;
		zd *= friction;
		roll += turn * (1 - t * 0.6F);
	}

	private float life(float partial) {
		return Math.clamp((age - delay + partial) / (float) (lifetime - delay), 0, 1);
	}

	@Override
	public float getQuadSize(float partial) {
		if (age <= delay) return 0;
		float t = life(partial);
		return from + (to - from) * (1 - (1 - t) * (1 - t));
	}

	@Override
	protected int getLightColor(float partial) {
		if (glows) return 0xF000F0;
		// far away and above land that has not arrived there is nothing but the sky
		return depth < 300 && LevelTerrain.loaded(level, Mth.floor(x), Mth.floor(z)) ? super.getLightColor(partial) : 0xF00000;
	}

	/** @return whether the puff is in the picture at all */
	boolean prepare(Frustum frustum, Camera camera, float partial) {
		float size = getQuadSize(partial);
		if (size <= 0 || alpha <= 0) return false;
		double px = Mth.lerp(partial, xo, x), py = Mth.lerp(partial, yo, y), pz = Mth.lerp(partial, zo, z);
		Vec3 eye = camera.position();
		Vector3fc ahead = camera.forwardVector();
		depth = (float) ((px - eye.x) * ahead.x() + (py - eye.y) * ahead.y() + (pz - eye.z) * ahead.z());
		return depth > 0.05F && frustum.isVisible(new AABB(px - size, py - size, pz - size, px + size, py + size, pz + size));
	}

	/** Thins out right in front of the camera instead of popping. */
	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partial) {
		float full = alpha;
		alpha *= Mth.clamp((depth - 0.4F) / (1.5F + quadSize), 0, 1);
		super.extract(state, camera, partial);
		alpha = full;
	}

	@Override
	public ParticleRenderType getGroup() {
		return PuffGroup.TYPE;
	}

	/** Reads the picture ahead of time: the game asks for it while it draws the particles, when nothing may be loaded any more. */
	public static void load() {
		Minecraft.getInstance().getTextureManager().getTexture(PICTURE);
	}

	@Override
	public Layer getLayer() {
		if (layer == null || layer.pipeline() != Haze.puff()) layer = new Layer(true, PICTURE, Haze.puff());
		return layer;
	}

	@Override
	protected float getU0() {
		return sheet.u(cell, false);
	}

	@Override
	protected float getU1() {
		return sheet.u(cell, true);
	}

	@Override
	protected float getV0() {
		return sheet.v(cell, false);
	}

	@Override
	protected float getV1() {
		return sheet.v(cell, true);
	}

	/** Describes a kind of puff; every setter returns the builder. */
	public static final class Builder {
		private final Sheet sheet;
		private boolean flipbook, glows, dense;
		private float from = 0.5F, to = 2, alpha = 0.8F, rise, turn = 0.08F, friction = 0.95F, vary = 0.18F;
		private int life = 40, delay, rgb = 0xFFFFFF;
		private Vec3 velocity = Vec3.ZERO;

		public Builder(Sheet sheet) {
			this.sheet = sheet;
		}

		public Builder flipbook() {
			flipbook = true;
			vary = 0;
			return this;
		}

		public Builder glow() {
			glows = true;
			return this;
		}

		/** Visible from the first moment, for the trail right behind something fast. */
		public Builder dense() {
			dense = true;
			return this;
		}

		public Builder size(double a, double b) {
			from = (float) a;
			to = (float) b;
			return this;
		}

		/** @param least size at the end at least */
		Builder enlarge(double times, double least) {
			double k = Math.max(times, least / Math.max(0.01F, Math.max(from, to)));
			from *= (float) k;
			to *= (float) k;
			return this;
		}

		public Builder life(int ticks) {
			life = ticks;
			return this;
		}

		public Builder delay(int ticks) {
			delay = ticks;
			return this;
		}

		public Builder colour(int value) {
			rgb = value;
			return this;
		}

		public Builder alpha(double a) {
			alpha = (float) a;
			return this;
		}

		/** Upward acceleration in blocks per second squared. */
		public Builder rise(double a) {
			rise = (float) a;
			return this;
		}

		public Builder drag(double keep) {
			friction = (float) keep;
			return this;
		}

		public Builder still() {
			turn = 0;
			return this;
		}

		/** Blocks per second. */
		public Builder velocity(Vec3 v) {
			velocity = v;
			return this;
		}

		public Puff at(ClientLevel level, Vec3 position) {
			return new Puff(this, level, position);
		}
	}
}
