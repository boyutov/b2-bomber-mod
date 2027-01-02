package io.github.boyutov.b2.story.land;

import java.util.Iterator;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Puts land right that a battle has torn up: it is known exactly how it was. */
public final class Mender {
	private Mender() {
	}

	/**
	 * Only where the land is there; nobody waits for the rest.
	 *
	 * @param scars numbers of the chunks; those that are whole again are taken out
	 * @param most how many of them at once
	 * @return whether some that are there have to wait for the next time
	 */
	public static boolean mend(ServerLevel level, Set<Long> scars, int most) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (Iterator<Long> i = scars.iterator(); i.hasNext(); ) {
			long n = i.next();
			int cx = ChunkPos.getX(n), cz = ChunkPos.getZ(n);
			LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
			if (chunk == null) continue;
			if (most-- == 0) return true;
			i.remove();
			BlockState[] blocks = Plot.make(cx, cz);
			for (int k = 0; k < blocks.length; k++) {
				BlockState wish = blocks[k] == null ? Ground.AIR : blocks[k];
				p.set((cx << 4) + (k & 15), k >> 8, (cz << 4) + (k >> 4 & 15));
				if (chunk.getBlockState(p) != wish) level.setBlock(p, wish, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
			}
		}
		return false;
	}
}
