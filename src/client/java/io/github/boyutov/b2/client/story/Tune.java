package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Registry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** The music of the story. It comes and goes softly, and one piece gives way to the next. */
final class Tune extends AbstractTickableSoundInstance {
	private static final float LOUD = 0.55F;
	private static final List<Tune> PLAYING = new ArrayList<>();
	private static String wanted = "";

	private final String name;
	private float goal = LOUD, step;

	private Tune(String name, float step) {
		super(B2Registry.sound("music." + name), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
		this.name = name;
		this.step = step;
		volume = 0.001F;
		looping = true;
		delay = 0;
		relative = true;
		attenuation = Attenuation.NONE;
	}

	@Override
	public void tick() {
		volume = Mth.approach(volume, goal, step);
		if (goal == 0 && volume <= 0.001F) stop();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	/** @param name empty for silence */
	static void play(String name, double seconds) {
		if (name.equals(wanted)) return;
		wanted = name;
		float step = LOUD / Math.max(1, (float) seconds * 20);
		for (Tune t : PLAYING) {
			t.goal = 0;
			t.step = step;
		}
		if (name.isEmpty()) return;
		Tune t = new Tune(name, step);
		PLAYING.add(t);
		Minecraft.getInstance().getSoundManager().play(t);
	}

	static void sweep() {
		PLAYING.removeIf(Tune::isStopped);
	}

	static void clear() {
		for (Tune t : PLAYING) t.stop();
		PLAYING.clear();
		wanted = "";
	}

	/** For the test: what is playing. */
	static String wanted() {
		return wanted;
	}
}
