package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.story.Lines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The voices of the story: from the mouth of somebody who stands there, or out of the headphones. */
final class Speaker {
	/** What is left of engines, explosions and music while somebody speaks. */
	private static final float BACK = 0.42F;
	/** In a scene nobody is heard from farther away than this, blocks. */
	private static final double STEPS = 7;
	private static @Nullable SoundInstance speaking;
	private static float others = 1;
	/** The same, as the sounds that are running have been told. */
	private static float told = 1;

	private Speaker() {
	}

	static void say(Lines.Line line, int person) {
		hush();
		if (!Lines.known(line.key())) return;
		Minecraft game = Minecraft.getInstance();
		Entity mouth = game.level == null || person < 0 ? null : game.level.getEntity(person);
		// beside somebody who speaks into a microphone he is heard himself
		SoundEvent voice = B2Registry.sound("story." + line.key() + (mouth != null && line.radio() && line.near() ? ".near" : ""));
		speaking = line.radio() ? alone(voice, 1, 1) : of(voice, mouth);
		game.getSoundManager().play(speaking);
	}

	/** A laugh, a sob or a sigh. Whoever speaks meanwhile goes on. @param person whose it is, or -1 when the camera is beside him in an aircraft */
	static void breathe(String key, int person) {
		if (!Lines.known(key)) return;
		Minecraft game = Minecraft.getInstance();
		Entity mouth = game.level == null || person < 0 ? null : game.level.getEntity(person);
		game.getSoundManager().play(of(B2Registry.sound("story." + key), mouth));
	}

	/**
	 * Out of somebody's mouth. In an aircraft the camera flies along with him, and between two ticks both of them are some blocks apart: there his voice comes
	 * from nowhere, or it would tremble, and on a slow computer nobody would hear it at all.
	 */
	private static SoundInstance of(SoundEvent voice, @Nullable Entity mouth) {
		return of(voice, mouth, 1, 1);
	}

	static SoundInstance of(SoundEvent voice, @Nullable Entity mouth, float volume, float pitch) {
		return mouth == null || mouth instanceof PersonEntity p && p.carrier() != null ? alone(voice, volume, pitch) : new Mouth(voice, mouth, volume, pitch);
	}

	/** A voice that goes wherever somebody goes. In a scene the camera may look at something far away, or at a memory, and whoever speaks is heard all the same. */
	private static final class Mouth extends AbstractTickableSoundInstance {
		private final Entity of;

		Mouth(SoundEvent voice, Entity of, float volume, float pitch) {
			super(voice, SoundSource.VOICE, SoundInstance.createUnseededRandom());
			this.of = of;
			this.volume = volume;
			this.pitch = pitch;
			follow();
		}

		@Override
		public void tick() {
			if (of.isRemoved()) stop();
			else follow();
		}

		private void follow() {
			Vec3 at = of.getEyePosition();
			if (Director.active()) {
				Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().position(), way = at.subtract(eye);
				if (way.length() > STEPS) at = eye.add(way.normalize().scale(STEPS));
			}
			x = at.x;
			y = at.y;
			z = at.z;
		}
	}

	/** A voice that comes from nowhere: over the radio, or out of a memory. */
	static SoundInstance alone(SoundEvent voice, float volume, float pitch) {
		return new SimpleSoundInstance(voice.location(), SoundSource.VOICE, volume, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
	}

	/** Everything else steps back while somebody speaks, and returns softly. */
	static void tick(long now) {
		Stage.Speech s = Stage.speech();
		boolean talks = s != null && Lines.known(s.line().key()) && now - s.since() <= s.line().ticks();
		others = Mth.approach(others, talks ? BACK : 1, talks ? 0.15F : 0.04F);
		// the game asks for it only when a sound begins: an explosion would drown whoever speaks after it
		if (Math.abs(others - told) > 0.07F || others == 1 || others == BACK) tellOthers();
	}

	private static void tellOthers() {
		if (told == others) return;
		told = others;
		Minecraft.getInstance().getSoundManager().refreshCategoryVolume(SoundSource.MASTER);
	}

	static float others() {
		return others;
	}

	static void reset() {
		hush();
		others = 1;
		tellOthers();
	}

	/** Whether nobody can be heard, because this kind of sound has been turned down. */
	static boolean mute() {
		return Minecraft.getInstance().options.getFinalSoundSourceVolume(SoundSource.VOICE) < 0.03F;
	}

	static void unmute() {
		Options options = Minecraft.getInstance().options;
		if (options.getSoundSourceVolume(SoundSource.VOICE) < 0.03F) options.getSoundSourceOptionInstance(SoundSource.VOICE).set(1.0);
		if (options.getSoundSourceVolume(SoundSource.MASTER) < 0.03F) options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.5);
		options.save();
	}

	static void hush() {
		if (speaking != null) Minecraft.getInstance().getSoundManager().stop(speaking);
		speaking = null;
	}
}
