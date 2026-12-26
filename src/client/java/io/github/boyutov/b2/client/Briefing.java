package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.world.Mission;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** What this player knows about the mission. */
public final class Briefing {
	private static final Mission.Stage[] STAGES = Mission.Stage.values();
	/** Seconds that the siren of the base wails, and the length of its sound in ticks. */
	private static final int WAIL = 70, SOUND = 160;

	private static MissionPayload state = MissionPayload.NONE;
	private static int age, alarmFor;
	private static boolean near;

	private Briefing() {
	}

	/** Null when there is no mission. */
	public static MissionPayload mission() {
		return state.stage() < 0 ? null : state;
	}

	public static Mission.Stage stage() {
		return state.stage() < 0 ? null : STAGES[state.stage()];
	}

	public static void clear() {
		state = MissionPayload.NONE;
		alarmFor = 0;
		near = false;
	}

	public static void receive(MissionPayload payload) {
		// a target that was destroyed is no longer worth a bomb
		for (MissionPayload.Target t : payload.targets()) if (!t.standing()) Sight.forget(middle(t));
		// the siren also wails when somebody comes back and the fighters take off again
		if (!payload.alarm() || payload.stage() < 0 || payload.hunters() > 0 && state.hunters() == 0) alarmFor = 0;
		if (payload.stage() < 0 || payload.stage() == Mission.Stage.PLANNING.ordinal()) near = false;
		state = payload;
		age = 0;
	}

	public static Vec3 middle(MissionPayload.Target t) {
		return new Vec3(t.x(), t.y(), t.z());
	}

	public static Vec3 base() {
		return state.base().getCenter();
	}

	public static Vec3 home() {
		return state.home().getCenter();
	}

	/** Buildings that still have to be destroyed. */
	public static List<MissionPayload.Target> targets() {
		List<MissionPayload.Target> list = new ArrayList<>();
		Mission.Stage stage = stage();
		if (stage == Mission.Stage.APPROACH || stage == Mission.Stage.STRIKE) for (MissionPayload.Target t : state.targets()) if (t.standing()) list.add(t);
		return list;
	}

	static void tick(Minecraft game) {
		if (state.stage() < 0) return;
		if (++age > 20 * 12) {
			clear();
			return;
		}
		Vec3 eye = game.player.position(), base = base();
		double distance = eye.subtract(base).horizontalDistance();
		if (state.alarm()) {
			if (alarmFor++ % SOUND == 0 && alarmFor < WAIL * 20 && distance < 520) Audio.play("siren", base.add(0, 8, 0), 1, 1, (int) (distance / 340 * 20));
		} else if (stage() == Mission.Stage.APPROACH && !near && distance < 520 && game.player.getVehicle() instanceof B2Entity) {
			near = true;
			Voice.say("target_near", 200, null);
		}
	}
}
