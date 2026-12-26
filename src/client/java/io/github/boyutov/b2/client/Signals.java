package io.github.boyutov.b2.client;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.Vectors;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.net.RadarPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Signs that pilots give each other with the aircraft itself: rocking the wings, nodding with the nose, putting the wheels out. Whoever flies near is told about them. */
final class Signals {
	/** A swing must be this wide, radians, that of the heavy bomber's nose only so much, and follow the one before within so many ticks. */
	private static final double BANK = 0.21, NOD = 0.09, HEAVY_NOD = 0.055;
	private static final int TIME = 40;

	/** The side to which the aircraft has leaned last, ticks since then, and how often that has changed. */
	private static int side, sideAge, swings;
	/** Whether the nose goes up or down, ticks since it has turned round, how often that was, and the ends of the present swing. */
	private static int way, wayAge, nods;
	private static double highest, lowest;
	/** The way ahead when it began: somebody who flies a turn gives no sign. */
	private static double[] course = {0, 0, 1};
	private static int pause;

	private Signals() {
	}

	static void reset() {
		side = swings = way = nods = pause = 0;
		highest = -2;
		lowest = 2;
	}

	/** Every tick after the physics. */
	static void watch(B2Entity a) {
		FlightModel f = a.flight;
		if (pause > 0) pause--;
		double[] path = f.path();
		if (f.onGround || a.has(B2Entity.DYING) || Math.abs(path[1]) > 0.6) {
			reset();
			return;
		}
		if (Stunts.rearing()) {
			// the cobra swings the nose as well, and what follows is only the way out of it
			reset();
			pause = 60;
			return;
		}
		double[] ahead = {path[0], 0, path[2]};
		if (swings == 0 && nods == 0) course = ahead;
		else if (Vectors.angle(course, ahead) > 0.42) swings = nods = 0;

		double bank = f.roll();
		int now = bank > BANK ? 1 : bank < -BANK ? -1 : 0;
		// a roll goes from one side to the other as well, but over the back
		if (++sideAge > TIME || Math.abs(bank) > 1.8) side = swings = 0;
		if (now != 0 && Math.abs(bank) <= 1.8) {
			if (now != side) {
				if (side != 0) swings++;
				side = now;
				if (swings == 2 || swings == 1 && Stunts.swings() > 1) give(ActionPayload.WINGS, "wings", a);
			}
			sideAge = 0;
		}

		double pitch = Math.asin(Mth.clamp(f.axis(2)[1], -1, 1));
		if (++wayAge > TIME || Math.abs(bank) > 0.6) {
			way = nods = 0;
			if (Math.abs(bank) > 0.6 || wayAge == TIME + 1) highest = lowest = pitch;
		}
		highest = Math.max(highest, pitch);
		lowest = Math.min(lowest, pitch);
		double enough = f.frame.nimble() ? NOD : HEAVY_NOD;
		int next = way >= 0 && highest - pitch > enough ? -1 : way <= 0 && pitch - lowest > enough ? 1 : 0;
		if (next == 0) return;
		if (way != 0) nods++;
		way = next;
		wayAge = 0;
		highest = lowest = pitch;
		if (nods == 2) give(ActionPayload.NOSE, "nose", a);
	}

	/** The wheels go out high above the ground. */
	static void wheels(B2Entity a) {
		if (PilotController.height(a) > 40 && !fights(a)) send(ActionPayload.WHEELS);
	}

	private static void give(int sign, String name, B2Entity a) {
		if (pause > 0 || fights(a)) return;
		pause = 60;
		Stunts.name(Component.translatable("b2.figure." + name));
		send(sign);
	}

	/** In a fight the same moves only mean that somebody dodges. */
	private static boolean fights(B2Entity a) {
		for (RadarPayload.Contact c : Sight.contacts) if (c.kind() == RadarPayload.FIGHTER && c.distance(a.position()) < 400) return true;
		return !Threats.rockets.isEmpty();
	}

	private static void send(int sign) {
		ClientPlayNetworking.send(new ActionPayload(ActionPayload.SIGN, sign, 0, 0, 0));
	}
}
