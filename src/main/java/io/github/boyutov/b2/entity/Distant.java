package io.github.boyutov.b2.entity;

/** Something that is seen from far beyond the loaded land: aircraft, and what they fire, drop or lose. */
public interface Distant {
	/** Nobody can make it out from farther away than this, blocks. */
	default double farthest() {
		return Double.MAX_VALUE;
	}
}
