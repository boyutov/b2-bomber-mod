package io.github.boyutov.b2.story;

import io.github.boyutov.b2.entity.B2Entity;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Rings in the air through which the player has to fly. */
public final class Rings {
	private final Story story;
	private final List<Vec3> at;
	private final double radius;
	private int next;
	private @Nullable Vec3 before;

	Rings(Story story, double radius, List<Vec3> at) {
		this.story = story;
		this.at = List.copyOf(at);
		this.radius = radius;
		send();
	}

	/** Rings that the player has passed. */
	public int passed() {
		return next;
	}

	public boolean done() {
		return next >= at.size();
	}

	private void send() {
		CompoundTag t = new CompoundTag();
		ListTag list = new ListTag();
		for (Vec3 p : at) for (double v : new double[] {p.x, p.y, p.z}) list.add(FloatTag.valueOf((float) v));
		t.put("at", list);
		t.putFloat("r", (float) radius);
		t.putInt("n", next);
		story.stand("rings", t);
	}

	/** Which way a ring faces: along the course from the one before it to the one after it. */
	static Vec3 facing(List<Vec3> at, int i) {
		Vec3 a = at.get(Math.max(0, i - 1)), b = at.get(Math.min(at.size() - 1, i + 1));
		return a.equals(b) ? new Vec3(0, 0, 1) : b.subtract(a).normalize();
	}

	void tick(@Nullable B2Entity plane) {
		if (plane == null || done()) return;
		Vec3 now = plane.position().add(0, 3, 0), from = before == null || before.distanceToSqr(now) > 400 ? now : before;
		before = now;
		// a wide berth counts as well: this is a lesson and not an exam
		for (int i = next; i < Math.min(at.size(), next + 2); i++) {
			Vec3 middle = at.get(i), out = facing(at, i);
			double a = from.subtract(middle).dot(out), b = now.subtract(middle).dot(out);
			boolean crossed = a * b <= 0 && a != b;
			Vec3 where = crossed ? from.lerp(now, a / (a - b)) : now;
			if (crossed && where.distanceTo(middle) < radius * 1.35 || now.distanceTo(middle) < radius * 0.7) {
				next = i + 1;
				send();
				CompoundTag t = new CompoundTag();
				t.putInt("n", next);
				t.putInt("of", at.size());
				story.cue("ring", t);
				return;
			}
		}
	}
}
