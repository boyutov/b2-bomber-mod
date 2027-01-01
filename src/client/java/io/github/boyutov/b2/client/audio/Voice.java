package io.github.boyutov.b2.client.audio;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.story.Stage;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;

/** The warning voice of the cockpit. Speaks Russian or English like the game, one line at a time, the urgent ones first. */
public final class Voice {
	/** Every line: length in ticks and urgency. The most urgent ones interrupt the others. */
	private static final Map<String, int[]> LINES = Map.ofEntries(
			line("eject", 44, 3), line("control_lost", 31, 3), line("pull_up", 33, 3), line("stall", 37, 3), line("critical", 34, 2), line("fire_left", 33, 2), line("fire_right", 32, 2),
			line("engine_left", 32, 2), line("engine_right", 34, 2), line("low_speed", 25, 2), line("bank", 23, 1), line("gear", 24, 1), line("damage", 30, 1), line("gear_broken", 31, 1), line("ground_bad", 31, 1),
			line("gear_down", 20, 0), line("gear_up", 16, 0), line("bay_open", 20, 0), line("bay_closed", 21, 0), line("lock", 18, 0), line("lost", 16, 0), line("in_range", 30, 0), line("bomb_away", 16, 0),
			line("hit", 21, 0), line("no_bombs", 19, 0), line("contact", 22, 0), line("ground_ok", 24, 0), line("engines", 24, 0), line("repaired", 19, 0),
			line("rocket", 31, 3), line("use_decoys", 33, 2), line("aimed", 30, 2), line("dodged", 24, 1), line("splash", 17, 1), line("rocket_away", 19, 0), line("no_rockets", 22, 0), line("no_decoys", 29, 1), line("rearmed", 29, 0),
			line("recover", 37, 3),
			line("order", 21, 0), line("target_marked", 32, 0), line("target_near", 23, 0), line("spotted", 49, 3), line("flak", 34, 2), line("target_down", 23, 0), line("all_down", 54, 1), line("clear", 31, 1), line("sky_clear", 20, 1), line("cannon", 12, 0), line("bombs", 12, 0), line("no_rounds", 23, 0), line("beside", 24, 0), line("sign", 28, 1), line("clear_home", 36, 1), line("mission_done", 43, 1), line("mission_failed", 29, 1));

	private static Map.Entry<String, int[]> line(String id, int ticks, int urgency) {
		return Map.entry(id, new int[] {ticks, urgency});
	}

	private record Line(String id, int urgency, Integer count, long born) {
	}

	private static final ArrayDeque<Line> QUEUE = new ArrayDeque<>();
	private static final Map<String, Long> SAID = new HashMap<>();
	private static long now, busyUntil;
	private static SoundInstance speaking;
	private static Line shown;
	private static int speakingUrgency;

	private Voice() {
	}

	public static void clear() {
		QUEUE.clear();
		SAID.clear();
		shown = null;
		busyUntil = 0;
	}

	public static void say(String id) {
		say(id, 60, null);
	}

	/** @param pause ticks before the same line may be spoken again */
	public static void say(String id, int pause, Integer count) {
		if (!LINES.containsKey(id) || Stage.scene()) return;
		Long last = SAID.get(id);
		if (last != null && now - last < pause) return;
		SAID.put(id, now);
		int urgency = LINES.get(id)[1];
		Line line = new Line(id, urgency, count, now);
		if (urgency == 3) {
			// nothing is more important: interrupt
			if (speaking != null && speakingUrgency < 3) {
				Minecraft.getInstance().getSoundManager().stop(speaking);
				busyUntil = 0;
			}
			QUEUE.removeIf(l -> l.urgency < 2);
			QUEUE.addFirst(line);
		} else {
			if (QUEUE.size() > 3) QUEUE.removeIf(l -> l.urgency < urgency || l.urgency == 0);
			QUEUE.addLast(line);
		}
	}

	public static void tick() {
		now++;
		if (Stage.scene()) {
			// the camera is somewhere else, and others are speaking
			if (speaking != null) Minecraft.getInstance().getSoundManager().stop(speaking);
			speaking = null;
			shown = null;
			QUEUE.clear();
			return;
		}
		if (now < busyUntil || QUEUE.isEmpty()) return;
		Line line = QUEUE.pollFirst();
		// old news is not worth telling
		while (line != null && now - line.born > (line.urgency == 0 ? 26 : 60)) line = QUEUE.pollFirst();
		if (line == null) return;
		if (line.urgency < 3 && Stage.speech() != null) {
			// somebody in the story is speaking: a warning waits a moment, and everything else only stands on the screen
			if (line.urgency == 2 && now - line.born < 50) {
				QUEUE.addFirst(line);
				return;
			}
			shown = line;
			busyUntil = now + 14;
			return;
		}
		// the voice speaks the language of the texts
		boolean russian = Component.translatable("b2.voice.eject").getString().codePoints().anyMatch(c -> c >= 0x400 && c < 0x530);
		speaking = SimpleSoundInstance.forUI(B2Registry.sound("voice." + line.id + (russian ? ".ru" : ".en")), 1, 1);
		speakingUrgency = line.urgency;
		shown = line;
		busyUntil = now + LINES.get(line.id)[0] + 5;
		Minecraft.getInstance().getSoundManager().play(speaking);
	}

	/** The spoken line as text for the display, or null. */
	public static Component caption() {
		if (shown == null || now > busyUntil + 14) return null;
		return shown.count == null || shown.count == 0 ? Component.translatable("b2.voice." + shown.id) : Component.translatable("b2.voice." + shown.id + ".count", shown.count);
	}

	public static int captionUrgency() {
		return shown == null ? 0 : shown.urgency;
	}
}
