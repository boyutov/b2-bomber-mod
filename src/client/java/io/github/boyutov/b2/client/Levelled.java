package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.model.OutpostModel;
import io.github.boyutov.b2.entity.OutpostEntity;
import io.github.boyutov.b2.world.BasePlan;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/**
 * Tells mods that draw far land where the ground has been levelled for the enemy base, so that no wood and no hill stands there in their picture.
 * Nobody has to listen: the list lies in the object share of the loader.
 */
final class Levelled {
	/** For each base: west, north, east and south end, the height of the first free block and the colour of the ground. */
	private static final String KEY = "backdrop:levelled";
	private static List<OutpostEntity> last = List.of();
	private static int pause;

	private Levelled() {
	}

	static void tick(ClientLevel level) {
		if (pause-- > 0) return;
		pause = 20;
		List<OutpostEntity> now = new ArrayList<>();
		for (Entity e : level.entitiesForRendering()) if (e instanceof OutpostEntity o && !o.origin().equals(BlockPos.ZERO)) now.add(o);
		if (now.equals(last)) return;
		last = now;
		List<int[]> places = new ArrayList<>();
		for (OutpostEntity o : now) {
			BlockPos a = BasePlan.place(o.origin(), o.along(), -BasePlan.HALF, BasePlan.FRONT, 0), b = BasePlan.place(o.origin(), o.along(), BasePlan.HALF, BasePlan.BACK, 0);
			places.add(new int[] {Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()), o.origin().getY() + 1, OutpostModel.ground(o)});
		}
		FabricLoader.getInstance().getObjectShare().put(KEY, places);
	}

	static void clear() {
		if (last.isEmpty()) return;
		last = List.of();
		FabricLoader.getInstance().getObjectShare().put(KEY, List.of());
	}
}
