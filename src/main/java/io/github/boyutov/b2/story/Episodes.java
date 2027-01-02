package io.github.boyutov.b2.story;

import io.github.boyutov.b2.story.episode.Alarm;
import io.github.boyutov.b2.story.episode.Eleven;
import io.github.boyutov.b2.story.episode.Free;
import io.github.boyutov.b2.story.episode.Peace;
import java.util.List;

/** All episodes by their names. */
public final class Episodes {
	/** Every part of the story in the order in which they follow each other. */
	public static final List<String> PARTS = List.of(
			"peace/dawn", "peace/hangar", "peace/start", "peace/steer", "peace/tricks", "peace/signs", "peace/range", "peace/barge", "peace/decoys", "peace/landing", "peace/evening", "peace/ida",
			"eleven/brief", "eleven/rain", "eleven/night", "eleven/third", "eleven/alone", "eleven/dark", "eleven/nine", "eleven/home", "eleven/after",
			"alarm/siren", "alarm/scramble", "alarm/raid", "alarm/fighters", "alarm/ram", "alarm/return", "alarm/ashes", "alarm/tape", "alarm/veil");

	private Episodes() {
	}

	static String first() {
		return "peace";
	}

	static Play make(Story story, String id) {
		return switch (id) {
			case "eleven" -> new Eleven(story);
			case "alarm" -> new Alarm(story);
			case Free.ID -> new Free(story);
			default -> new Peace(story);
		};
	}
}
