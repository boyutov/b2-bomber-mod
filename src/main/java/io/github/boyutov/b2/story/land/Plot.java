package io.github.boyutov.b2.story.land;

import net.minecraft.world.level.block.state.BlockState;

/** All blocks of one chunk as the map has them, before anything has happened there. */
public final class Plot {
	/** The land is this high at most, and this many blocks around the chunk are looked at for the slopes. */
	public static final int HIGH = 288;
	private static final int ROW = 18;

	private Plot() {
	}

	/** @return the blocks by height, z and x; null for air */
	public static BlockState[] make(int chunkX, int chunkZ) {
		BlockState[] blocks = new BlockState[HIGH << 8];
		int x0 = chunkX << 4, z0 = chunkZ << 4;
		Strait.Spot[] spots = new Strait.Spot[ROW * ROW];
		for (int k = 0; k < ROW; k++) for (int i = 0; i < ROW; i++) spots[k * ROW + i] = Strait.look(x0 + i - 1, z0 + k - 1, new Strait.Spot());
		for (int k = 0; k < 16; k++) {
			for (int i = 0; i < 16; i++) {
				int at = (k + 1) * ROW + i + 1, x = x0 + i, z = z0 + k, column = k << 4 | i;
				Strait.Spot s = spots[at];
				double slope = Math.hypot(spots[at + 1].height - spots[at - 1].height, spots[at + ROW].height - spots[at - ROW].height) / 2;
				int top = Math.min(HIGH - 1, (int) Math.floor(s.height));
				// below the soil everything is the same
				int soil = Math.max(0, top - (s.kind == Strait.Kind.CANYON || s.wild > 0.3 ? 40 : 9));
				for (int y = 1; y < soil; y++) blocks[y << 8 | column] = Ground.STONE;
				blocks[column] = Ground.BEDROCK;
				for (int y = Math.max(1, soil); y < top; y++) blocks[y << 8 | column] = Ground.at(s, x, y, z, top - 1 - y, slope);
				for (int y = top; y < Strait.SEA; y++) blocks[y << 8 | column] = Ground.WATER;
				if (top >= Strait.SEA && slope < 1.2 && !Sites.near(x, z, 0)) blocks[top << 8 | column] = Flora.plant(s, x, z, blocks[top - 1 << 8 | column]);
			}
		}
		Flora.Canvas canvas = (x, y, z, state) -> {
			if (x >> 4 != chunkX || z >> 4 != chunkZ || y < 1 || y >= HIGH) return;
			int at = y << 8 | (z & 15) << 4 | x & 15;
			if (blocks[at] == null || !blocks[at].isSolidRender()) blocks[at] = state;
		};
		Strait.Spot s = new Strait.Spot();
		for (int k = Math.floorDiv(z0 - Flora.REACH - 1, Flora.ROOM); k <= Math.floorDiv(z0 + 16 + Flora.REACH, Flora.ROOM); k++) {
			for (int i = Math.floorDiv(x0 - Flora.REACH - 1, Flora.ROOM); i <= Math.floorDiv(x0 + 16 + Flora.REACH, Flora.ROOM); i++) Flora.tree(i, k, canvas, s);
		}
		for (Site site : Sites.in(chunkX, chunkZ)) site.draft().into(chunkX, chunkZ, blocks);
		return blocks;
	}
}
