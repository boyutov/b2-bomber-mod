package io.github.boyutov.b2.client;

import io.github.boyutov.b2.net.FleetPayload;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The own aircraft that stand somewhere in this world. */
public final class Fleet {
	private static final String[] NAMES = {"entity.b2.b2", "entity.b2.jet", "entity.b2.su57"};
	private static List<FleetPayload.Craft> crafts = List.of();

	private Fleet() {
	}

	static void receive(FleetPayload payload) {
		crafts = payload.crafts();
	}

	static void clear() {
		crafts = List.of();
	}

	public static List<FleetPayload.Craft> crafts() {
		return crafts;
	}

	public static FleetPayload.@Nullable Craft nearest(Vec3 from) {
		FleetPayload.Craft best = null;
		for (FleetPayload.Craft c : crafts) if (best == null || distance(c, from) < distance(best, from)) best = c;
		return best;
	}

	/** Over the ground, blocks. */
	public static double distance(FleetPayload.Craft craft, Vec3 from) {
		return craft.at().getCenter().subtract(from).horizontalDistance();
	}

	static Component name(FleetPayload.Craft craft) {
		return Component.translatable(NAMES[Mth.clamp(craft.kind(), 0, NAMES.length - 1)]);
	}

	/** In which of the eight directions it lies, north first, then to the east. */
	static Component side(FleetPayload.Craft craft, Vec3 from) {
		Vec3 to = craft.at().getCenter().subtract(from);
		return Component.translatable("b2.side" + Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(to.x, -to.z)) / 45), 8));
	}
}
