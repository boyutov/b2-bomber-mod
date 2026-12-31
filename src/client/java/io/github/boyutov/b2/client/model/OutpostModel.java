package io.github.boyutov.b2.client.model;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.entity.OutpostEntity;
import io.github.boyutov.b2.world.BasePlan;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * The enemy base as it is seen from far away: every block in the average colour of its texture, and equal neighbours put together into large
 * faces. It is cut into the chunks of the world, because each of them is left out as soon as the game draws the real one.
 */
public final class OutpostModel {
	/** Numbers of a face: its corners x0 y0 z0 x1 y1 z1 from the origin of the base, its direction and its colour. */
	public static final int SIZE = 8;
	/** Marks the colour of a face that shines at night, and in the grid every colour, so that black is not nothing. */
	public static final int SHINES = 1 << 24;
	private static final int THERE = 1 << 31;
	/** How bright the faces of a block are: down, up, north, south, west, east. */
	private static final float[] SHADE = {0.5F, 1, 0.8F, 0.8F, 0.6F, 0.6F};
	private static final Direction[] SEEN = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
	private static final int SOOT = 0x6A625C;

	/** What there is of the base in one chunk. */
	public record Piece(int chunkX, int chunkZ, int[] faces) {
	}

	private record Key(BlockPos origin, Direction along, int fallen, BlockState turf, int grass) {
	}

	private static Key key, wanted;
	private static OutpostModel ready;
	private static CompletableFuture<OutpostModel> work;

	public final List<Piece> pieces = new ArrayList<>();
	/** Middles of the lamps, from the origin of the base. */
	public final List<Vector3f> lamps = new ArrayList<>();

	/** The grid of all blocks: a colour for each top and each side, 0 where there is nothing. */
	private int x0, z0, wide, high, deep;
	private int[] tops, sides;

	private OutpostModel() {
	}

	/** Null until it has been made. There is hardly ever more than one base. */
	public static OutpostModel of(OutpostEntity e) {
		Key now = new Key(e.origin(), e.along(), e.fallen(), e.turf(), e.grass());
		if (!now.equals(wanted)) {
			wanted = now;
			if (ready != null && !key.origin.equals(now.origin)) ready = null;
			work = CompletableFuture.supplyAsync(() -> make(now), Util.backgroundExecutor());
		}
		if (work != null && work.isDone()) {
			key = wanted;
			try {
				ready = work.join();
			} catch (RuntimeException failure) {
				B2Mod.LOG.error("The base cannot be drawn from afar", failure);
				ready = null;
			}
			work = null;
		}
		return ready;
	}

	/** Colour of the levelled ground. */
	public static int ground(OutpostEntity e) {
		return Shades.of(e.turf(), Direction.UP, e.grass());
	}

	public static void forget() {
		Shades.forget();
		key = wanted = null;
		ready = null;
		work = null;
	}

	public int faces() {
		int n = 0;
		for (Piece p : pieces) n += p.faces.length / SIZE;
		return n;
	}

	// ---- how it is made --------------------------------------------------------------------------------------------------------

	private static OutpostModel make(Key key) {
		OutpostModel m = new OutpostModel();
		List<BasePlan.Cell> cells = BasePlan.outline();
		int half = BasePlan.HALF + 2, reach = Math.max(half, BasePlan.BACK + 2);
		m.x0 = m.z0 = -reach;
		m.wide = m.deep = reach * 2 + 1;
		m.high = 2;
		int[] roofs = new int[32];
		for (BasePlan.Cell c : cells) {
			m.high = Math.max(m.high, c.y() + 2);
			if (c.part() >= 0) roofs[c.part()] = Math.max(roofs[c.part()], c.y());
		}
		m.tops = new int[m.wide * m.high * m.deep];
		m.sides = new int[m.tops.length];
		int turf = Shades.of(key.turf, Direction.UP, key.grass) | THERE;
		for (int a = -BasePlan.HALF; a <= BasePlan.HALF; a++) for (int b = BasePlan.FRONT; b <= BasePlan.BACK; b++) m.put(BasePlan.place(BlockPos.ZERO, key.along, a, b, 0), turf, turf);
		for (BasePlan.Cell c : cells) {
			boolean fallen = c.part() >= 0 && (key.fallen >> c.part() & 1) != 0;
			if (thin(c) || fallen && torn(c, roofs[c.part()])) continue;
			int top = Shades.of(c.state(), Direction.UP, -1), side = Shades.of(c.state(), Direction.NORTH, -1), shines = c.state().getLightEmission() >= 12 && !fallen ? SHINES : 0;
			if (fallen && c.y() > 0) {
				top = Shades.mix(top, SOOT, 1);
				side = Shades.mix(side, SOOT, 1);
			}
			BlockPos p = BasePlan.place(BlockPos.ZERO, key.along, c.a(), c.b(), c.y());
			m.put(p, top | THERE | shines, side | THERE | shines);
			if (shines != 0) m.lamps.add(new Vector3f(p.getX() + 0.5F, p.getY() + (c.y() == 0 ? 1.1F : 0.5F), p.getZ() + 0.5F));
		}
		int minX = key.origin.getX() + m.x0 >> 4, maxX = key.origin.getX() + m.x0 + m.wide - 1 >> 4, minZ = key.origin.getZ() + m.z0 >> 4, maxZ = key.origin.getZ() + m.z0 + m.deep - 1 >> 4;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				int[] faces = m.cut(x * 16 - key.origin.getX(), z * 16 - key.origin.getZ());
				if (faces.length > 0) m.pieces.add(new Piece(x, z, faces));
			}
		}
		m.tops = m.sides = null;
		return m;
	}

	/** What nobody can see from far away. */
	private static boolean thin(BasePlan.Cell c) {
		return c.state().getBlock() instanceof SlabBlock || c.state().getBlock() instanceof LadderBlock || c.part() < 0 && c.state().getBlock() instanceof IronBarsBlock && c.state().is(Blocks.IRON_BARS);
	}

	/** About what is missing in a building that has collapsed: the higher, the more. */
	private static boolean torn(BasePlan.Cell c, int roof) {
		int n = c.part();
		for (int y = 1; y <= c.y(); y++) {
			double hole = Math.sin(c.a() * 0.52 + n * 1.7) + Math.sin(c.b() * 0.47 + n * 2.9) + 0.6 * Math.sin(y * 0.9 + n) + 0.25;
			if (hole > 1.3 - 2.6 * y / Math.max(1, roof)) return true;
		}
		return false;
	}

	private void put(BlockPos p, int top, int side) {
		int i = index(p.getX() - x0, p.getY(), p.getZ() - z0);
		tops[i] = top;
		sides[i] = side;
	}

	private int index(int x, int y, int z) {
		return (y * deep + z) * wide + x;
	}

	private boolean empty(int x, int y, int z) {
		return x < 0 || y < 0 || z < 0 || x >= wide || y >= high || z >= deep || tops[index(x, y, z)] == 0;
	}

	/** All faces in one chunk. @param fromX its corner, from the origin of the base */
	private int[] cut(int fromX, int fromZ) {
		int[] out = new int[256 * SIZE];
		int n = 0;
		int[] mask = new int[16 * Math.max(16, high)];
		for (Direction d : SEEN) {
			boolean up = d == Direction.UP;
			int layers = up ? high : 16, tall = up ? 16 : high;
			for (int layer = 0; layer < layers; layer++) {
				boolean any = false;
				for (int v = 0; v < tall; v++) {
					for (int u = 0; u < 16; u++) {
						int x = (d.getAxis() == Direction.Axis.X ? layer : u) + fromX - x0, y = up ? layer : v, z = (up ? v : d.getAxis() == Direction.Axis.Z ? layer : u) + fromZ - z0;
						// the sides of the ground are in the ground
						boolean open = !empty(x, y, z) && (up || y > 0) && empty(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
						mask[v * 16 + u] = open ? (up ? tops : sides)[index(x, y, z)] : 0;
						any |= open;
					}
				}
				if (!any) continue;
				for (int v = 0; v < tall; v++) {
					for (int u = 0; u < 16; u++) {
						int colour = mask[v * 16 + u];
						if (colour == 0) continue;
						int u1 = u + 1, v1 = v + 1;
						while (u1 < 16 && mask[v * 16 + u1] == colour) u1++;
						grow:
						while (v1 < tall) {
							for (int i = u; i < u1; i++) if (mask[v1 * 16 + i] != colour) break grow;
							v1++;
						}
						for (int j = v; j < v1; j++) Arrays.fill(mask, j * 16 + u, j * 16 + u1, 0);
						if ((n + 1) * SIZE > out.length) out = Arrays.copyOf(out, out.length * 2);
						int o = n++ * SIZE;
						switch (d.getAxis()) {
							case Y -> corners(out, o, u + fromX, layer, v + fromZ, u1 + fromX, layer + 1, v1 + fromZ);
							case Z -> corners(out, o, u + fromX, v, layer + fromZ, u1 + fromX, v1, layer + 1 + fromZ);
							default -> corners(out, o, layer + fromX, v, u + fromZ, layer + 1 + fromX, v1, u1 + fromZ);
						}
						out[o + 6] = d.ordinal();
						int shines = colour & SHINES;
						out[o + 7] = Shades.mix(colour, 0xFFFFFF, shines != 0 ? 1 : SHADE[d.ordinal()]) | shines;
					}
				}
			}
		}
		return Arrays.copyOf(out, n * SIZE);
	}

	private static void corners(int[] out, int o, int x0, int y0, int z0, int x1, int y1, int z1) {
		out[o] = x0;
		out[o + 1] = y0;
		out[o + 2] = z0;
		out[o + 3] = x1;
		out[o + 4] = y1;
		out[o + 5] = z1;
	}
}
