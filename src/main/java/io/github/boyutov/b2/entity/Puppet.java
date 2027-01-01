package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.story.Who;
import org.jspecify.annotations.Nullable;

/** An aircraft of the story that is flown by the script. */
public interface Puppet {
	Autopilot auto();

	/** Who sits in it, or null when nobody has to know. */
	@Nullable Who sign();

	/** Nothing can harm it. */
	void spare(boolean safe);

	/** It is hit, burns and falls. */
	void doom();
}
