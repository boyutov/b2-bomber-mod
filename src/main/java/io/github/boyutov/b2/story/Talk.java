package io.github.boyutov.b2.story;

import io.github.boyutov.b2.entity.PersonEntity;
import java.util.ArrayDeque;
import net.minecraft.nbt.CompoundTag;

/** Everybody waits until the one before him has finished. */
final class Talk {
	/** Ticks between two speakers, and after somebody who was cut short. */
	private static final int BREATH = 7;

	private record Said(int number, Lines.Line line, PersonEntity person, int breath) {
	}

	private final Play play;
	private final ArrayDeque<Said> queue = new ArrayDeque<>();
	private int count, over, left;
	/** What is being said, and how many ticks of {@link #left} are only the silence after it. */
	private Said now;

	Talk(Play play) {
		this.play = play;
	}

	/** @return the number of the line, for {@link #heard} */
	int add(String key, PersonEntity person, int breath) {
		queue.add(new Said(++count, Lines.of(key), person, breath < 0 ? BREATH : breath));
		return count;
	}

	/** @return whether a line has been spoken to its end */
	boolean heard(int number) {
		return over >= number;
	}

	/** For how many ticks a line has been spoken, or -1 while somebody else speaks before it. */
	int since(int number) {
		return now == null || now.number < number ? -1 : now.number > number ? Integer.MAX_VALUE : now.line.ticks() + now.breath - left;
	}

	boolean silent() {
		return over >= count;
	}

	/** Nobody says anything any more. */
	void hush() {
		boolean speaking = !silent();
		queue.clear();
		over = count;
		left = 0;
		now = null;
		if (speaking) play.cue("hush", new CompoundTag());
	}

	void tick() {
		if (left > 0 && --left > 0) return;
		Said next = queue.peek();
		if (next == null) {
			over = count;
			return;
		}
		over = next.number - 1;
		queue.poll();
		CompoundTag t = new CompoundTag();
		t.putString("key", next.line.key());
		if (next.person != null && !next.person.isRemoved()) {
			t.putInt("person", next.person.getId());
			next.person.speak(next.line.ticks());
		}
		play.cue("line", t);
		left = next.line.ticks() + next.breath;
		now = next;
	}

	/** A scene waits for its speakers: as long as one of them needs more time than was planned for him, pauses are longer, and cuts stay at the same words. */
	double pace() {
		return now == null || left <= now.breath ? 1 : now.line.pace();
	}
}
