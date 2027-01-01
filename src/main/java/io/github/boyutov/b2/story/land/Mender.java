package io.github.boyutov.b2.story.land;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Puts land right that a battle has torn up: it is known exactly how it was. */
public final class Mender {
	private Mender() {
	}

	/** @param scars numbers of the chunks; empty afterwards */
	public static void mend(ServerLevel level, Set<Long> scars) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (long n : scars) {
			int cx = ChunkPos.getX(n), cz = ChunkPos.getZ(n);
			BlockState[] blocks = Plot.make(cx, cz);
			level.getChunk(cx, cz);
			for (int i = 0; i < blocks.length; i++) {
				BlockState wish = blocks[i] == null ? Ground.AIR : blocks[i];
				p.set((cx << 4) + (i & 15), i >> 8, (cz << 4) + (i >> 4 & 15));
				if (level.getBlockState(p) != wish) level.setBlock(p, wish, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
			}
		}
		scars.clear();
	}
}
