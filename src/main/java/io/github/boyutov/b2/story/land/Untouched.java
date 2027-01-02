package io.github.boyutov.b2.story.land;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;

/**
 * Land of the strait that nobody has changed is not written down. It can be made again at any time and always comes out the same. One long flight would fill
 * the disk with hundreds of megabytes of it, and the computer would be busy with them for half a minute when the world is closed.
 */
public final class Untouched {
	/** What is this close to the base or to the port is kept all the same, blocks: the story begins there, and reading is faster than making. */
	private static final double KEPT = 520;

	private Untouched() {
	}

	static void init() {
		// from here on every change counts, and whoever digs a hole finds it again
		ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
			if (again(level, chunk.getPos())) chunk.tryMarkSaved();
		});
	}

	/** Whether this land may be made once more when it is needed. */
	public static boolean again(LevelHeightAccessor level, ChunkPos at) {
		if (!(level instanceof ServerLevel server && StraitGenerator.of(server))) return false;
		double x = at.getMiddleBlockX(), z = at.getMiddleBlockZ();
		return Math.hypot(x - Strait.BASE_X, z - Strait.BASE_Z) > KEPT && Math.hypot(x - Port.X, z - Port.Z) > KEPT;
	}
}
