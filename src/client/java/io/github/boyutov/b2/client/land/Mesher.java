package io.github.boyutov.b2.client.land;

import io.github.boyutov.b2.story.land.Patch;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;

/** Turns cells into faces. Every cell is a flat top at its height with walls down to its lower neighbours; equal cells beside each other become one face. */
final class Mesher {
	/** Position as three numbers and a colour. */
	static final int VERTEX = 16, FACE = VERTEX * 4;
	/** The game darkens the sides of its blocks by the direction they look to. */
	private static final float ALONG_Z = 0.8F, ALONG_X = 0.6F;
	/** Water is a little lower than that of the game, which may be drawn over it. */
	private static final float SURFACE = 0.25F, HIDDEN = 0.3F, OVERLAP = 0.01F, INSIDE = 0.05F, DEEP = 56, SOIL = 4, TRUNK = 4;

	/**
	 * @param data the faces, to be freed after use, or null if there is nothing to see
	 * @param groups first face of every group of faces that look to the same side, in the order of {@link #ORDER}, then the tops, then the end
	 * @param filled share of the cells about which something is known
	 * @param edged whether there are walls at the borders of all chunks
	 */
	record Shape(ByteBuffer data, int[] groups, float lowest, float highest, float filled, boolean edged) {
	}

	/** North, west, south, east: whatever is to be seen of a piece lies together in the buffer as far as possible. */
	static final int[] ORDER = {0, 2, 1, 3};

	/** Colour deep under the ground. */
	private static final int DARK = 0x0A0A0C;

	private final int[] begin = new int[Patch.CELLS], end = new int[Patch.CELLS], since = new int[Patch.CELLS], height = new int[Patch.CELLS], color = new int[Patch.CELLS], kind = new int[Patch.CELLS];
	private ByteBuffer out = MemoryUtil.memAlloc(1 << 18);
	private int size, rock;
	private boolean edged;
	private float lowest, highest;

	/**
	 * @param rock colour of the stone below the soil
	 * @param edged whether the game may draw a chunk inside of this piece or beside it: then every chunk needs its own walls
	 */
	Shape build(Cells cells, int rock, boolean edged) {
		this.rock = rock;
		this.edged = edged;
		out.clear();
		size = Patch.cell(cells.level);
		lowest = Float.MAX_VALUE;
		highest = -Float.MAX_VALUE;
		// the tops come last: far away the upper edge of a wall and the top above it have the same depth, and then the last one stays
		int[] groups = new int[6];
		for (int i = 0; i < 4; i++) {
			walls(cells, ORDER[i]);
			groups[i + 1] = out.position() / FACE;
		}
		tops(cells);
		out.flip();
		int faces = groups[5] = out.remaining() / FACE;
		int known = 0;
		for (int k = 0; k < Patch.CELLS; k++) for (int i = 0; i < Patch.CELLS; i++) if (cells.height[Patch.index(i, k)] != Cells.UNKNOWN) known++;
		float filled = (float) known / (Patch.CELLS * Patch.CELLS);
		if (faces == 0) return new Shape(null, groups, 0, 0, filled, edged);
		ByteBuffer data = MemoryUtil.memAlloc(out.remaining());
		data.put(out).flip();
		return new Shape(data, groups, lowest, highest, filled, edged);
	}

	void close() { MemoryUtil.memFree(out); }

	private static boolean land(int height) { return height != Cells.UNKNOWN && height != Patch.NOTHING; }

	/** Runs of equal cells in a row are joined with the same run in the rows before. */
	private void tops(Cells cells) {
		int open = 0;
		for (int k = 0; k <= Patch.CELLS; k++) {
			int before = open, found = 0;
			int[] b = new int[Patch.CELLS], e = new int[Patch.CELLS], s = new int[Patch.CELLS], h = new int[Patch.CELLS], c = new int[Patch.CELLS], w = new int[Patch.CELLS];
			if (k < Patch.CELLS) {
				for (int i = 0; i < Patch.CELLS; ) {
					int at = Patch.index(i, k), first = i;
					while (++i < Patch.CELLS && cells.height[Patch.index(i, k)] == cells.height[at] && cells.top[Patch.index(i, k)] == cells.top[at] && cells.kind[Patch.index(i, k)] == cells.kind[at]) { }
					if (!land(cells.height[at])) continue;
					b[found] = first;
					e[found] = i;
					s[found] = k;
					h[found] = cells.height[at];
					c[found] = cells.top[at];
					w[found++] = cells.kind[at];
				}
			}
			int j = 0;
			for (int n = 0; n < before; n++) {
				while (j < found && b[j] < begin[n]) j++;
				if (j < found && b[j] == begin[n] && e[j] == end[n] && h[j] == height[n] && c[j] == color[n] && w[j] == kind[n]) s[j] = since[n];
				else top(begin[n], since[n], end[n], k, height[n], color[n], kind[n]);
			}
			System.arraycopy(b, 0, begin, 0, found);
			System.arraycopy(e, 0, end, 0, found);
			System.arraycopy(s, 0, since, 0, found);
			System.arraycopy(h, 0, height, 0, found);
			System.arraycopy(c, 0, color, 0, found);
			System.arraycopy(w, 0, kind, 0, found);
			open = found;
		}
	}

	private void top(int i0, int k0, int i1, int k1, int h, int rgb, int kind) {
		float y = (kind & Cells.WATER) != 0 ? h - SURFACE : h;
		// all faces are a little larger than they are, or single points of the sky would shine through between two of different width
		float x0 = i0 * size - OVERLAP, x1 = i1 * size + OVERLAP, z0 = k0 * size - OVERLAP, z1 = k1 * size + OVERLAP;
		room();
		vertex(x0, y, z0, rgb, 0);
		vertex(x0, y, z1, rgb, 0);
		vertex(x1, y, z1, rgb, 0);
		vertex(x1, y, z0, rgb, 0);
		highest = Math.max(highest, y);
		lowest = Math.min(lowest, y);
	}

	private static float surface(Cells cells, int at) { return (cells.kind[at] & Cells.WATER) != 0 ? cells.height[at] - SURFACE : cells.height[at]; }

	/** All walls that look to one side: 0 north, 1 south, 2 west, 3 east. */
	private void walls(Cells cells, int side) {
		boolean alongX = side < 2;
		int di = side == 2 ? -1 : side == 3 ? 1 : 0, dk = side == 0 ? -1 : side == 1 ? 1 : 0;
		for (int row = 0; row < Patch.CELLS; row++) {
			int from = -1, rgb = 0;
			float low = 0, high = 0;
			int below = 0;
			for (int n = 0; n <= Patch.CELLS; n++) {
				float bottom = 0, top = 0;
				int now = 0;
				boolean wall = false;
				int foot = 0;
				if (n < Patch.CELLS) {
					int i = alongX ? n : row, k = alongX ? row : n, at = Patch.index(i, k), next = Patch.index(i + di, k + dk);
					if (land(cells.height[at])) {
						boolean edge = edge(i, k, di, dk), known = land(cells.height[next]);
						top = surface(cells, at);
						if (!known) bottom = top - (cells.height[next] == Patch.NOTHING ? 24 : 6) - size;
						else bottom = surface(cells, next);
						// at the borders of chunks and pieces something else may be drawn on the other side, so the wall goes on into the ground
						if (known && edge) {
							if (bottom >= top) {
								bottom = top;
								top -= 0.03F;
							}
							// where the chunks of the game end, one can look out of their caves and through their water, so there it has to be deep
							bottom -= edged ? DEEP : 8 + size * 3;
						}
						wall = bottom < top;
						// a little below the neighbour, or the sky would shine through the joint
						bottom -= HIDDEN;
						now = cells.side[at];
						foot = cells.kind[at] == Cells.TREE && (cells.kind[next] == Cells.TREE || size > 8) ? 0 : cells.kind[at];
					}
				}
				if (from >= 0 && (!wall || bottom != low || top != high || now != rgb || foot != below)) {
					wall(side, row, from, n, low, high, rgb, below);
					from = -1;
				}
				if (wall && from < 0) {
					from = n;
					low = bottom;
					high = top;
					rgb = now;
					below = foot;
				}
			}
		}
	}

	private boolean edge(int i, int k, int di, int dk) { return border(di != 0 ? i + (di > 0 ? 1 : 0) : k + (dk > 0 ? 1 : 0)); }

	/** Whether something else may be drawn on the other side of a line between cells: another piece, or a chunk of the game. */
	private boolean border(int line) { return edged ? line * size % 16 == 0 : line == 0 || line == Patch.CELLS; }

	private void wall(int side, int row, int from, int to, float low, float high, int rgb, int kind) {
		float shade = side < 2 ? ALONG_Z : ALONG_X, border = low;
		// what goes deep into the ground gets darker on the way
		boolean deep = edged && border(side == 0 || side == 2 ? row : row + 1);
		float seen = deep ? high - low - DEEP : high - low;
		int foot = 0;
		if (kind == Cells.SOIL && seen > SOIL + 2) {
			// there are a few blocks of soil only, a high wall is rock below them
			border = high - SOIL;
			foot = Tint.shade(rock, shade);
		} else if (kind == Cells.TREE && seen > 3) {
			// under the crown there is the trunk in its shadow
			border = high - seen + Math.min(TRUNK, seen * 0.4F);
			foot = Tint.shade(rgb, shade * 0.55F);
		}
		int color = Tint.shade(rgb, shade);
		quad(side, row, from, to, border, high, color, deep && border == low ? DARK : color);
		if (border > low) quad(side, row, from, to, low, border, foot, deep ? DARK : foot);
		lowest = Math.min(lowest, low);
	}

	private void quad(int side, int row, int from, int to, float low, float high, int rgb, int below) {
		boolean before = side == 0 || side == 2;
		float a = from * size - OVERLAP - INSIDE, b = to * size + OVERLAP + INSIDE, at = (before ? row : row + 1) * size;
		// what is drawn on the other side may be lower than the neighbour here, so the wall goes up to the top, but a little behind its edge
		if (border(before ? row : row + 1)) at += before ? INSIDE : -INSIDE;
		room();
		switch (side) {
			case 0 -> quad(b, at, a, at, low, high, rgb, below, 1);
			case 1 -> quad(a, at, b, at, low, high, rgb, below, 2);
			case 2 -> quad(at, a, at, b, low, high, rgb, below, 3);
			default -> quad(at, b, at, a, low, high, rgb, below, 4);
		}
	}

	private void quad(float x0, float z0, float x1, float z1, float low, float high, int rgb, int below, int face) {
		vertex(x0, high, z0, rgb, face);
		vertex(x0, low, z0, below, face);
		vertex(x1, low, z1, below, face);
		vertex(x1, high, z1, rgb, face);
	}

	/** The last number tells the shader to which side a face looks: a wall stands on the border of two chunks and belongs to the one behind it. */
	private void vertex(float x, float y, float z, int rgb, int face) {
		out.putFloat(x).putFloat(y).putFloat(z).put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) face);
	}

	private void room() {
		if (out.remaining() >= FACE) return;
		ByteBuffer larger = MemoryUtil.memAlloc(out.capacity() * 2);
		out.flip();
		larger.put(out);
		MemoryUtil.memFree(out);
		out = larger;
	}
}
