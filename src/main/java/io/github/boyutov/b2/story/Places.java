package io.github.boyutov.b2.story;

import io.github.boyutov.b2.story.land.Skala;
import net.minecraft.world.phys.Vec3;

/** Where things happen in the story. */
public final class Places {
	/** In front of the first hangar. */
	public static final Vec3 START = new Vec3(Skala.HANGAR_X + 12.5, Skala.F, Skala.HANGAR_Z[0] + 8.5);
	public static final float START_YAW = 90;

	private Places() {
	}
}
