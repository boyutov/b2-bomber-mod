package io.github.boyutov.b2.flight;

import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** What the host has told the pilot about land on the course that has not arrived yet: one height for a chunk. Belongs to the main thread of the pilot's game. */
public final class Unseen {
	public static final int NOTHING = Integer.MIN_VALUE;
	private static final int MOST = 4096;
	private static final Long2IntLinkedOpenHashMap HEIGHTS = new Long2IntLinkedOpenHashMap();
	private static @Nullable Level level;

	static {
		HEIGHTS.defaultReturnValue(NOTHING);
	}

	private Unseen() {
	}

	public static void learn(Level of, long[] chunks, int[] heights) {
		if (level != of) clear();
		level = of;
		for (int i = 0; i < chunks.length; i++) {
			if (HEIGHTS.size() >= MOST) HEIGHTS.removeFirstInt();
			HEIGHTS.putAndMoveToLast(chunks[i], heights[i]);
		}
	}

	/** Height of the ground in a chunk, or {@link #NOTHING}. */
	static int height(Level of, int chunkX, int chunkZ) {
		return of == level ? HEIGHTS.get(ChunkPos.asLong(chunkX, chunkZ)) : NOTHING;
	}

	public static void clear() {
		HEIGHTS.clear();
		level = null;
	}
}
