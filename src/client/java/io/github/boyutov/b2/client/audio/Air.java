package io.github.boyutov.b2.client.audio;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.mixin.SoundEngineAccessor;
import io.github.boyutov.b2.client.mixin.SoundManagerAccessor;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.RocketEntity;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;

/** Everything that flies outside, as one voice of the game: this tells {@link AirSynth} where it is and where the camera is, and plays what comes out. */
public final class Air {
	/** Nothing is heard from farther away, blocks. */
	private static final double AIRCRAFT = 1500, ROCKETS = 700;
	/** Blocks of sound in one buffer. The game always keeps four of them waiting, so that nothing breaks off when a picture takes long. */
	private static final int PIECE = 6;
	private static final double WAITING = 3.5 * PIECE * AirSynth.BLOCK / AirSynth.RATE;
	private static final Map<Integer, Craft> ALL = new HashMap<>();
	private static @Nullable CompletableFuture<AirSynth> making;
	private static @Nullable AirSynth synth;
	private static @Nullable Sound sound;
	private static volatile ChannelAccess.@Nullable ChannelHandle handle;
	private static @Nullable Thread feeder;
	/** Ticks that this game has seen, and since when nothing can be heard. */
	private static long ticks;
	private static int quiet, place;
	/** Where the camera was in the last pictures, and how much of the sky is above it. */
	private static double[] now, before;
	private static float open = 1;

	/** Something that flies, and what the game has to remember about it. */
	private static final class Craft {
		final AirSynth.Body body;
		/** How fast its turbine runs and how strong the fire behind it is: both come after the thrust. */
		float spin = -1, push;
		/** Where its sound came from in the last tick, and how far this is from where it is, on an average. */
		@Nullable Vec3 path;
		Vec3 off = Vec3.ZERO;

		Craft(AirSynth.Body body) {
			this.body = body;
		}

		/**
		 * What others fly comes over the network, and now and then a tick too late: then it stands still for the blink of an eye and jumps after that. Nobody sees
		 * this, but everybody would hear it, because every change of speed changes the pitch. So the sound goes its own way with the speed that the server tells,
		 * and only comes back slowly to where it should be.
		 *
		 * @param way of this tick, as the server says, @param haste how fast it comes back
		 */
		Vec3 even(Vec3 at, Vec3 way, double haste) {
			if (path != null) {
				Vec3 next = path.add(way), now = at.subtract(next);
				if (now.lengthSqr() < 30 * 30) {
					off = off.add(now.subtract(off).scale(Math.min(1, 4 * haste)));
					at = next.add(off.scale(Math.min(1, haste + 0.004 * off.length())));
				} else off = Vec3.ZERO;
			}
			path = at;
			return at;
		}
	}

	private Air() {
	}

	/** Whether it can be heard. If it cannot, the aircraft have their old sounds. */
	static boolean works() {
		return synth != null && sound != null && !sound.isStopped() && handle != null;
	}

	/** How loud it is outside now, 0 to about 0.5. */
	public static float strength() {
		return works() ? synth.strength() : 0;
	}

	static void clear() {
		ALL.clear();
		if (synth != null) synth.clear();
		handle = null;
		if (sound != null) sound.end();
		sound = null;
		now = before = null;
	}

	static void tick(ClientLevel level) {
		ticks++;
		if (synth == null) {
			if (making == null) making = CompletableFuture.supplyAsync(Air::make, Util.backgroundExecutor());
			if (making.isDone()) synth = making.getNow(null);
			if (synth == null) return;
		}
		Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		ALL.entrySet().removeIf(e -> {
			Entity entity = level.getEntity(e.getKey());
			boolean gone = !(entity instanceof B2Entity || entity instanceof RocketEntity) || entity.isRemoved() || entity.position().distanceToSqr(ear) > Mth.square(AIRCRAFT + 300);
			if (gone) e.getValue().body.end(ticks * 0.05);
			return gone;
		});
		for (Entity e : level.entitiesForRendering()) {
			if (e instanceof B2Entity a) {
				if (a.position().distanceToSqr(ear) < Mth.square(AIRCRAFT)) aircraft(a);
			} else if (e instanceof RocketEntity r && r.position().distanceToSqr(ear) < Mth.square(ROCKETS)) rocket(r);
		}
		sky(level, ear);
		voice();
	}

	private static Craft craft(Entity e, AirSynth.Kind kind, double key) {
		return ALL.computeIfAbsent(e.getId(), id -> {
			AirSynth.Body body = new AirSynth.Body(kind, key * (0.97 + 0.06 * Math.random()), Math.random() * 6);
			synth.add(body);
			return new Craft(body);
		});
	}

	private static void aircraft(B2Entity a) {
		boolean big = a.size() > 0.5, dying = a.has(B2Entity.DYING);
		float p = a.power() * (0.5F * a.engine(true) + 0.5F * a.engine(false));
		double v = a.velocity().length(), rush = v / 115, runs = Math.max(Mth.clamp(p / 0.06, 0, 1), Mth.clamp((v - 30) / 30, 0, 1));
		if (runs <= 0 && !ALL.containsKey(a.getId())) return;
		Craft craft = craft(a, big ? AirSynth.Kind.BIG : AirSynth.Kind.FIGHTER, a.size() > 0.3 && a.size() < 0.5 ? 1 : 0.95);
		boolean own = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() == a;
		AirSynth.Body body = craft.body;
		// whoever sits in it hears it from inside, see LoopSound
		body.share += ((inside(a) ? 0 : own && !Director.active() ? 0.5F : 1) - body.share) * 0.35F;
		// a turbine needs its time until it runs faster or slower, and the fire behind it does not
		if (craft.spin < 0) craft.spin = craft.push = p;
		float spin = craft.spin += (p - craft.spin) * 0.035F, push = craft.push += (p - craft.push) * 0.14F;
		// at full thrust a fighter burns behind the engine as well; the air around a fast aircraft is heard without any thrust
		double roar = runs * Mth.clamp(0.08 + 0.92 * push + 0.22 * rush * rush, 0, 1.1), burner = big || dying ? 0 : Mth.clamp((push - 0.62) / 0.3, 0, 1);
		Vec3 at = a.toWorld(0, 2, 3), nose = a.toWorld(0, 2, -7).subtract(at).scale(0.1);
		// the one that takes the ear along has to stay with it, however that moves
		if (own || Director.active() && Director.ride() == a) {
			craft.path = at;
			craft.off = Vec3.ZERO;
		} else at = craft.even(at, a.velocity().scale(0.05), 0.016);
		body.add(ticks, at.x, at.y, at.z, nose.x, nose.y, nose.z, runs * (0.45 + 0.55 * spin), dying ? 0.5 : roar, burner, !dying && a.has(B2Entity.FIRE) && a.rounds() > 0 ? 1 : 0, 0.66 + 0.46 * spin, 0.92 + 0.12 * push);
	}

	private static void rocket(RocketEntity r) {
		Vec3 v = new Vec3(r.getX() - r.xo, r.getY() - r.yo, r.getZ() - r.zo), nose = v.lengthSqr() < 1e-4 ? r.getLookAngle() : v.normalize();
		Craft craft = craft(r, AirSynth.Kind.ROCKET, 1);
		Vec3 at = craft.even(r.position(), r.getDeltaMovement().lengthSqr() > 0.01 ? r.getDeltaMovement() : v, 0.12);
		craft.body.add(ticks, at.x, at.y, at.z, nose.x, nose.y, nose.z, 1, 1, 0, 0, 1, 1);
	}

	/** Sitting in the cockpit, with the camera inside. */
	public static boolean inside(B2Entity a) {
		Minecraft game = Minecraft.getInstance();
		return game.player != null && game.player.getVehicle() == a && !Director.active() && (game.options.getCameraType().isFirstPerson() || Sight.active());
	}

	/** Under a roof everything from outside is duller. */
	private static void sky(ClientLevel level, Vec3 ear) {
		int free = 0;
		if (Director.indoors()) free = -2;
		else for (int i = 0; i < 5; i++) {
			int x = Mth.floor(ear.x) + (i == 1 ? 4 : i == 2 ? -4 : 0), z = Mth.floor(ear.z) + (i == 3 ? 4 : i == 4 ? -4 : 0);
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) <= ear.y + 1) free += i == 0 ? 4 : 1;
		}
		open += (Math.max(0, free) / 8F - open) * 0.25F;
	}

	/** Starts and ends the voice, and hands it to the one that feeds it. */
	private static void voice() {
		var sounds = Minecraft.getInstance().getSoundManager();
		quiet = ALL.isEmpty() && synth.silent() ? quiet + 1 : 0;
		ChannelAccess.ChannelHandle had = handle;
		if (sound != null && (sound.isStopped() || had != null && had.isStopped() || sound.age > 30 && !sounds.isActive(sound))) {
			sound = null;
			handle = null;
		}
		if (sound == null) {
			if (quiet > 0) return;
			sound = new Sound();
			sounds.play(sound);
		} else if (quiet > 100) {
			handle = null;
			sound.end();
			return;
		}
		handle = ((SoundEngineAccessor) ((SoundManagerAccessor) sounds).b2$engine()).b2$channels().get(sound);
		if (feeder == null) {
			feeder = new Thread(Air::feed, "Strike Wing air");
			feeder.setDaemon(true);
			feeder.start();
		}
	}

	/** The game fills up the buffers twenty times a second at most, and not at all while a picture takes long. That is too seldom for short ones. */
	private static void feed() {
		while (true) {
			ChannelAccess.ChannelHandle h = handle;
			if (h != null && !h.isStopped()) h.execute(channel -> {
				channel.updateStream();
				// it had nothing left to play, because the whole computer was busy
				if (channel.stopped() && handle == h) channel.play();
			});
			try {
				Thread.sleep(h == null ? 50 : 9);
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	/** For every picture: where the camera is now. */
	public static void look(Camera camera, float partial) {
		if (synth == null) return;
		Minecraft game = Minecraft.getInstance();
		ClientLevel level = game.level;
		boolean still = game.isPaused() || level == null;
		synth.pause(still);
		if (still) return;
		Vec3 p = camera.position();
		// what is seen is always a tick behind what is known
		double time = (ticks - 1 + partial) * 0.05;
		if (now != null && time < now[0]) return;
		double[] v = new double[3];
		if (now != null) {
			double t = Math.max(1e-3, time - now[0]);
			if (now.length > 4) for (int i = 0; i < 3; i++) v[i] = now[i + 4];
			double off = Math.abs(p.x - now[1] - v[0] * t) + Math.abs(p.y - now[2] - v[1] * t) + Math.abs(p.z - now[3] - v[2] * t);
			if (off > 7 + 60 * t) {
				// a cut, or a journey without a way. Only what it is fixed to tells how fast it is now
				place++;
				now = before = null;
				B2Entity ride = Director.active() ? Director.ride() : game.player != null && game.player.getVehicle() instanceof B2Entity a ? a : null;
				Vec3 way = ride == null ? Vec3.ZERO : ride.velocity();
				v = new double[] {way.x, way.y, way.z};
			}
		}
		if (before == null) before = new double[] {time, p.x, p.y, p.z};
		else if (time - before[0] > 0.045) for (int i = 0; i < 3; i++) v[i] = ((i == 0 ? p.x : i == 1 ? p.y : p.z) - before[i + 1]) / (time - before[0]);
		if (now == null || time - before[0] > 0.11) before = now == null ? before : now;
		now = new double[] {time, p.x, p.y, p.z, v[0], v[1], v[2]};
		Vector3fc left = camera.leftVector();
		boolean glass = game.player != null && game.player.getVehicle() instanceof B2Entity a && inside(a);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z));
		synth.listen(new AirSynth.Ear(System.nanoTime(), time, place, p.x, p.y, p.z, v[0], v[1], v[2], -left.x(), -left.y(), -left.z(), ground > p.y ? p.y - 1.6 : ground, glass ? 1 : open, glass));
	}

	// ---- what it is made of ------------------------------------------------------------------------------------------------------------------------

	private static @Nullable AirSynth make() {
		try {
			return new AirSynth(new AirSynth.Loops(32000, loop("air/whine"), loop("air/roar"), loop("air/crackle"), loop("air/whine_big"), loop("air/roar_big"), loop("air/rocket"), loop("cannon"), loop("shot/cannon_far")), WAITING);
		} catch (IOException | RuntimeException e) {
			B2Mod.LOG.warn("No sound of aircraft that fly past", e);
			return null;
		}
	}

	private static float[] loop(String name) throws IOException {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(B2Mod.id("sounds/" + name + ".ogg")); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			ByteBuffer pcm = ogg.readAll();
			float[] out = new float[pcm.remaining() / 2];
			for (int i = 0; i < out.length; i++) out[i] = pcm.getShort() / 32768F;
			return AirSynth.even(out);
		}
	}

	private static final class Sound extends AbstractTickableSoundInstance {
		private int age;

		Sound() {
			super(B2Registry.sound("air"), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			relative = true;
			attenuation = Attenuation.NONE;
		}

		@Override
		public void tick() {
			age++;
		}

		void end() {
			stop();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean repeat) {
			return CompletableFuture.completedFuture(new Stream(synth));
		}
	}

	private static final class Stream implements AudioStream {
		private final AudioFormat format = new AudioFormat(AirSynth.RATE, 16, 2, true, false);
		private final ByteBuffer pcm = BufferUtils.createByteBuffer(PIECE * AirSynth.BLOCK * 4);
		private final AirSynth synth;

		Stream(AirSynth synth) {
			this.synth = synth;
		}

		@Override
		public AudioFormat getFormat() {
			return format;
		}

		@Override
		public ByteBuffer read(int size) {
			pcm.clear();
			synth.render(pcm, PIECE);
			return pcm.flip();
		}

		@Override
		public void close() {
		}
	}
}
