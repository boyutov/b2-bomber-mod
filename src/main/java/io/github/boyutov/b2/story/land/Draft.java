package io.github.boyutov.b2.story.land;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** A drawing of buildings, block by block. What is drawn later covers what was there. Drawings can be turned while they are made. */
final class Draft implements Flora.Canvas {
	/** The blocks of every chunk, by height, z and x. */
	private final Long2ObjectOpenHashMap<Int2ObjectOpenHashMap<BlockState>> chunks;
	private final int ox, oy, oz;
	private final Rotation turn;

	Draft() {
		this(new Long2ObjectOpenHashMap<>(), 0, 0, 0, Rotation.NONE);
	}

	private Draft(Long2ObjectOpenHashMap<Int2ObjectOpenHashMap<BlockState>> chunks, int ox, int oy, int oz, Rotation turn) {
		this.chunks = chunks;
		this.ox = ox;
		this.oy = oy;
		this.oz = oz;
		this.turn = turn;
	}

	/** The same drawing, seen from another corner: 0, 0, 0 lies at the given place, and everything is turned around it. */
	Draft at(int x, int y, int z, Rotation turn) {
		return new Draft(chunks, ox + goX(x, z), oy + y, oz + goZ(x, z), this.turn.getRotated(turn));
	}

	Draft at(int x, int y, int z) {
		return at(x, y, z, Rotation.NONE);
	}

	private int goX(int x, int z) {
		return switch (turn) {
			case NONE -> x;
			case CLOCKWISE_90 -> -z;
			case CLOCKWISE_180 -> -x;
			case COUNTERCLOCKWISE_90 -> z;
		};
	}

	private int goZ(int x, int z) {
		return switch (turn) {
			case NONE -> z;
			case CLOCKWISE_90 -> x;
			case CLOCKWISE_180 -> -z;
			case COUNTERCLOCKWISE_90 -> -x;
		};
	}

	static int key(int x, int y, int z) {
		return y << 8 | (z & 15) << 4 | x & 15;
	}

	@Override
	public void put(int x, int y, int z, BlockState state) {
		int wx = ox + goX(x, z), wy = oy + y, wz = oz + goZ(x, z);
		if (wy < 1 || wy >= Plot.HIGH) return;
		chunks.computeIfAbsent(ChunkPos.asLong(wx >> 4, wz >> 4), c -> new Int2ObjectOpenHashMap<>()).put(key(wx, wy, wz), turn == Rotation.NONE ? state : state.rotate(turn));
	}

	void put(int x, int y, int z, Block block) {
		put(x, y, z, block.defaultBlockState());
	}

	/** What has been drawn at a place, or null. */
	BlockState get(int x, int y, int z) {
		int wx = ox + goX(x, z), wy = oy + y, wz = oz + goZ(x, z);
		Int2ObjectOpenHashMap<BlockState> chunk = chunks.get(ChunkPos.asLong(wx >> 4, wz >> 4));
		return chunk == null ? null : chunk.get(key(wx, wy, wz));
	}

	/** Only where nothing has been drawn yet. */
	void add(int x, int y, int z, BlockState state) {
		if (get(x, y, z) == null) put(x, y, z, state);
	}

	/** A block full of blocks; the corners belong to it. */
	void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
		for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) put(x, y, z, state);
	}

	void box(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		box(x0, y0, z0, x1, y1, z1, block.defaultBlockState());
	}

	/** Four walls without floor and roof. */
	void walls(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
		box(x0, y0, z0, x1, y1, z0, state);
		box(x0, y0, z1, x1, y1, z1, state);
		box(x0, y0, z0, x0, y1, z1, state);
		box(x1, y0, z0, x1, y1, z1, state);
	}

	void walls(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		walls(x0, y0, z0, x1, y1, z1, block.defaultBlockState());
	}

	void clear(int x0, int y0, int z0, int x1, int y1, int z1) {
		box(x0, y0, z0, x1, y1, z1, Ground.AIR);
	}

	/** An upright round body. */
	void round(int cx, int cz, double r, int y0, int y1, BlockState state) {
		int n = (int) Math.ceil(r);
		for (int a = -n; a <= n; a++) for (int b = -n; b <= n; b++) if (a * a + b * b <= r * r) for (int y = y0; y <= y1; y++) put(cx + a, y, cz + b, state);
	}

	/** Only its wall. */
	void pipe(int cx, int cz, double r, int y0, int y1, BlockState state) {
		int n = (int) Math.ceil(r);
		for (int a = -n; a <= n; a++) {
			for (int b = -n; b <= n; b++) {
				double d = Math.sqrt(a * a + b * b);
				if (d <= r && d > r - 1.05) for (int y = y0; y <= y1; y++) put(cx + a, y, cz + b, state);
			}
		}
	}

	/** A ball, or the part of it above a height. */
	void ball(int cx, int cy, int cz, double r, int from, BlockState state) {
		int n = (int) Math.ceil(r);
		for (int y = Math.max(-n, from - cy); y <= n; y++) for (int a = -n; a <= n; a++) for (int b = -n; b <= n; b++) if (a * a + b * b + y * y <= r * r) put(cx + a, cy + y, cz + b, state);
	}

	/** Figures and letters of three times five blocks. */
	private static final String GLYPHS = "0123456789-";
	private static final int[] SHAPES = {0b111_101_101_101_111, 0b010_110_010_010_111, 0b111_001_111_100_111, 0b111_001_111_001_111, 0b101_101_111_001_001, 0b111_100_111_001_111, 0b111_100_111_101_111, 0b111_001_010_010_010, 0b111_101_111_101_111, 0b111_101_111_001_111, 0b000_000_111_000_000};

	/** Writes numbers on the ground or on a wall. @param dx, dy, dz one block to the right, @param ux, uy, uz one block up, as seen by the reader */
	void write(String text, int x, int y, int z, int dx, int dz, int ux, int uy, int uz, BlockState state) {
		for (int i = 0; i < text.length(); i++) {
			int shape = SHAPES[GLYPHS.indexOf(text.charAt(i))];
			for (int row = 0; row < 5; row++) {
				for (int c = 0; c < 3; c++) {
					if ((shape >> 14 - row * 3 - c & 1) == 0) continue;
					int r = i * 4 + c, up = 4 - row;
					put(x + dx * r + ux * up, y + uy * up, z + dz * r + uz * up, state);
				}
			}
		}
	}

	/** The part of the drawing that lies in a chunk goes into its blocks. */
	void into(int chunkX, int chunkZ, BlockState[] blocks) {
		Int2ObjectOpenHashMap<BlockState> chunk = chunks.get(ChunkPos.asLong(chunkX, chunkZ));
		if (chunk != null) for (Int2ObjectMap.Entry<BlockState> e : chunk.int2ObjectEntrySet()) blocks[e.getIntKey()] = e.getValue();
	}

	/** Calls for every block of the drawing. */
	void each(Flora.Canvas out) {
		chunks.long2ObjectEntrySet().fastForEach(c -> {
			int x = ChunkPos.getX(c.getLongKey()) << 4, z = ChunkPos.getZ(c.getLongKey()) << 4;
			c.getValue().int2ObjectEntrySet().fastForEach(e -> out.put(x + (e.getIntKey() & 15), e.getIntKey() >> 8, z + (e.getIntKey() >> 4 & 15), e.getValue()));
		});
	}

	int size() {
		int n = 0;
		for (Int2ObjectOpenHashMap<BlockState> c : chunks.values()) n += c.size();
		return n;
	}
}
