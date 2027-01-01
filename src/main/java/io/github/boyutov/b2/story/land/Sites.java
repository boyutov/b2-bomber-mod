package io.github.boyutov.b2.story.land;

import java.util.ArrayList;
import java.util.List;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

/** All built-up places of the map, found quickly by their chunk. */
final class Sites {
	private static final int CELL = 6;
	private static final Long2ObjectOpenHashMap<List<Site>> INDEX = new Long2ObjectOpenHashMap<>();
	private static final List<Site> NONE = List.of();
	static final List<Site> ALL;

	static {
		List<Site> all = new ArrayList<>();
		Skala.sites(all);
		Port.sites(all);
		Range.sites(all);
		Nine.sites(all);
		Town.sites(all, false, 20, -3140, 660, -2596, Strait.SEA + 17, 402, 333, -2870, 22, -1);
		Town.sites(all, true, -190, 2350, 460, 2894, Strait.SEA + 13, 403, 130, 2620, 17, -1);
		ALL = List.copyOf(all);
		for (Site s : all) {
			for (int x = s.x0 - 8 >> CELL; x <= s.x1 + 8 >> CELL; x++) for (int z = s.z0 - 8 >> CELL; z <= s.z1 + 8 >> CELL; z++) INDEX.computeIfAbsent(key(x, z), k -> new ArrayList<>()).add(s);
		}
	}

	private Sites() {
	}

	private static long key(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	/** Whatever may stand at a place or within a few blocks of it. */
	static List<Site> around(int x, int z) {
		return INDEX.getOrDefault(key(x >> CELL, z >> CELL), NONE);
	}

	/** Whether something is built here, or within so many blocks. */
	static boolean near(int x, int z, int margin) {
		for (Site s : around(x, z)) if (s.contains(x, z, margin)) return true;
		return false;
	}

	/** Everything that reaches into a chunk. */
	static List<Site> in(int chunkX, int chunkZ) {
		List<Site> list = null;
		int x0 = chunkX << 4, z0 = chunkZ << 4;
		for (Site s : around(x0, z0)) {
			if (s.x0 > x0 + 15 || s.x1 < x0 || s.z0 > z0 + 15 || s.z1 < z0) continue;
			if (list == null) list = new ArrayList<>();
			list.add(s);
		}
		return list == null ? NONE : list;
	}
}
