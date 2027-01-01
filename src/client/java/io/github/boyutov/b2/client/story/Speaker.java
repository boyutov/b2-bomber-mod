package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.story.Lines;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** The voices of the story: from the mouth of somebody who stands there, or out of the headphones. */
final class Speaker {
	private static @Nullable SoundInstance speaking;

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

	static void hush() {
		if (speaking != null) Minecraft.getInstance().getSoundManager().stop(speaking);
		speaking = null;
	}
}
