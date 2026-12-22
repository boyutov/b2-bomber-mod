package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.RocketEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Watches the rockets that are after the own aircraft and raises the alarm. */
public final class Threats {
	/** Rockets on the way, the nearest first. */
	public static List<RocketEntity> rockets = List.of();
	private static Set<Integer> known = new HashSet<>();
	private static int beep;

	private Threats() {
	}

	public static void clear() {
		rockets = List.of();
		known.clear();
	}

	public static void tick(ClientLevel level, LocalPlayer player, B2Entity aircraft) {
		List<RocketEntity> now = new ArrayList<>();
		Set<Integer> ids = new HashSet<>();
		for (Entity e : level.entitiesForRendering()) {
			if (e instanceof RocketEntity r && r.prey() == aircraft.getId()) {
				now.add(r);
				ids.add(r.getId());
			}
		}
		now.sort((a, b) -> Double.compare(a.distanceToSqr(aircraft), b.distanceToSqr(aircraft)));
		boolean fresh = false, shaken = false;
		for (int id : ids) fresh |= !known.contains(id);
		// still flying, but no longer after us
		for (int id : known) shaken |= !ids.contains(id) && level.getEntity(id) instanceof RocketEntity;
		known = ids;
		rockets = now;
		if (fresh) Voice.say("rocket", 40, null);
		else if (shaken && now.isEmpty()) Voice.say("dodged", 40, null);
		if (now.isEmpty()) {
			beep = 0;
			return;
		}
		double distance = Math.sqrt(now.getFirst().distanceToSqr(aircraft));
		if (distance < 150 && aircraft.decoys() > 0) Voice.say("use_decoys", 90, null);
		// the nearer, the faster
		if (--beep <= 0) {
			beep = Mth.clamp((int) (distance / 14), 3, 14);
			Audio.play("alarm", player.position(), 1, 1, 0);
		}
	}
}
