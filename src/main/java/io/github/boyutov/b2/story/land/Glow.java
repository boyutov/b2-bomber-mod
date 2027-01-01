package io.github.boyutov.b2.story.land;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Every lamp of the map, for somebody who sees the towns from far away at night. The game itself shows light only where the land is loaded. */
public final class Glow {
	/** @param rank from 0 to 1: the lower ones are still seen when there is no room for all, @param blinks a red one on top of a mast */
	public record Lamp(float x, float y, float z, int rgb, float rank, boolean blinks) {
	}

	private static volatile List<Lamp> lamps;
	private static boolean asked;

	private Glow() {
	}

	/** An empty list until all of them have been found; that happens aside and takes a moment. */
	public static List<Lamp> lamps() {
		List<Lamp> l = lamps;
		if (l != null) return l;
		synchronized (Glow.class) {
			if (!asked) {
				asked = true;
				Thread t = new Thread(() -> lamps = find(), "b2 lamps");
				t.setDaemon(true);
				t.setPriority(Thread.MIN_PRIORITY);
				t.start();
			}
		}
		return List.of();
	}

	private static List<Lamp> find() {
		List<Lamp> found = new ArrayList<>();
		LongOpenHashSet taken = new LongOpenHashSet();
		for (Site site : Sites.ALL) {
			// read once and forgotten: the drawing itself is only needed where somebody is
			site.fresh().each((x, y, z, state) -> {
				int rgb = colour(state);
				boolean mast = state.is(Blocks.REDSTONE_BLOCK) && y > Strait.SEA + 28;
				if (rgb == 0 && !mast) return;
				// two lamps side by side are one from here
				if (!taken.add(BlockPos.asLong(x >> 2, y >> 2, z >> 2))) return;
				found.add(new Lamp(x + 0.5F, y + 0.5F, z + 0.5F, mast ? 0xFF3A28 : rgb, (float) Noise.chance(x * 31 + y, z, 977), mast));
			});
		}
		return List.copyOf(found);
	}

	private static int colour(BlockState s) {
		Block b = s.getBlock();
		if (s.getLightEmission() < 10 || b == Blocks.LIGHT) return 0;
		return b == Blocks.OCHRE_FROGLIGHT ? 0xFFD08A : b == Blocks.PEARLESCENT_FROGLIGHT ? 0xF6E6F4 : b == Blocks.VERDANT_FROGLIGHT ? 0x9CFFB4 : b == Blocks.SEA_LANTERN ? 0xD8F2F6 : b == Blocks.END_ROD ? 0xF4EEFF : 0xFFBE74;
	}
}
