package io.github.boyutov.b2.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Where the players are in the story, and everything that it has to remember. It is saved with the world. */
public final class StoryState {
	/** Changes when the map changes, so that a later version can tell old land from new. */
	static final int MAP = 1;
	public static final Codec<StoryState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("episode").forGetter(s -> s.episode),
			Codec.STRING.fieldOf("mark").forGetter(s -> s.mark),
			Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("facts").forGetter(s -> s.facts),
			Codec.STRING.listOf().fieldOf("done").forGetter(s -> s.done),
			Codec.INT.optionalFieldOf("map", MAP).forGetter(s -> s.map),
			Codec.LONG.optionalFieldOf("played", 0L).forGetter(s -> s.played),
			Codec.LONG.listOf().optionalFieldOf("scars", List.of()).forGetter(s -> List.copyOf(s.scars)),
			Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.INT)).optionalFieldOf("marks", Map.of()).forGetter(s -> s.marks)).apply(i, StoryState::new));

	/** The running episode and the last place in it from which it can go on. */
	String episode, mark;
	/** Decisions, clues, how somebody feels about the player, best results: whatever a number can say. */
	final Map<String, Integer> facts;
	/** Episodes that have been finished. */
	final List<String> done;
	final int map;
	/** Ticks spent in the story. */
	long played;
	/** Chunks with craters. */
	final Set<Long> scars;
	/** What had been decided when the players came to a place for the last time, "episode/mark". Whoever goes back there forgets the rest. */
	final Map<String, Map<String, Integer>> marks;

	StoryState() {
		this("", "", Map.of(), List.of(), MAP, 0, List.of(), Map.of());
	}

	private StoryState(String episode, String mark, Map<String, Integer> facts, List<String> done, int map, long played, List<Long> scars, Map<String, Map<String, Integer>> marks) {
		this.episode = episode;
		this.mark = mark;
		this.facts = new HashMap<>(facts);
		this.done = new ArrayList<>(done);
		this.map = map;
		this.played = played;
		this.scars = new HashSet<>(scars);
		this.marks = new HashMap<>(marks);
	}

	/** Where the players are, "episode/mark". */
	public String place() {
		return episode + "/" + mark;
	}

	/** All places that they have come to, "episode/mark". */
	public Set<String> places() {
		return Set.copyOf(marks.keySet());
	}

	StoryState copy() {
		return new StoryState(episode, mark, facts, done, map, played, List.copyOf(scars), marks);
	}
}
