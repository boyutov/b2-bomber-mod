package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.story.Lines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** The voices of the story: from the mouth of somebody who stands there, or out of the headphones. */
final class Speaker {
	/** What is left of engines, explosions and music while somebody speaks. */
	private static final float BACK = 0.42F;
	private static @Nullable SoundInstance speaking;
	private static float others = 1;

	private Speaker() {
	}

	static void say(Lines.Line line, int person) {
		hush();
		if (!Lines.known(line.key())) return;
		Minecraft game = Minecraft.getInstance();
		Entity mouth = game.level == null || person < 0 ? null : game.level.getEntity(person);
		// beside somebody who speaks into a microphone he is heard himself
		SoundEvent voice = B2Registry.sound("story." + line.key() + (mouth != null && line.radio() && line.near() ? ".near" : ""));
		speaking = mouth == null || line.radio()
				? new SimpleSoundInstance(voice.location(), SoundSource.VOICE, 1, 1, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true)
				: new EntityBoundSoundInstance(voice, SoundSource.VOICE, 1, 1, mouth, 0);
		game.getSoundManager().play(speaking);
	}

	/** Everything else steps back while somebody speaks, and returns softly. */
	static void tick(long now) {
		Stage.Speech s = Stage.speech();
		boolean talks = s != null && Lines.known(s.line().key()) && now - s.since() <= s.line().ticks();
		others = Mth.approach(others, talks ? BACK : 1, talks ? 0.15F : 0.04F);
	}

	static float others() {
		return others;
	}

	static void reset() {
		hush();
		others = 1;
	}

	static void hush() {
		if (speaking != null) Minecraft.getInstance().getSoundManager().stop(speaking);
		speaking = null;
	}
}
