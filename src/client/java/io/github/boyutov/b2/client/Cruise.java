package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.flight.FlightModel;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The speed key: the engines hold the present speed by themselves, or the place beside another aircraft, until the pilot moves the throttle again. */
public final class Cruise {
	/** Within this distance another aircraft is taken for company, a locked one from farther; beyond the last it is lost. Blocks. */
	private static final double NEAR = 140, AIMED = 300, LOST = 450;
	/** Speed to hold, m/s, and that of the last tick. */
	private static double wish = Double.NaN, last;
	/** The other aircraft, or -1, how far it was ahead when it began, and how far it has moved from there; the last one is smoothed, because news from the network come in jerks. */
	private static int mate = -1;
	private static double place, drift;
	private static boolean brake;

	private Cruise() {
	}

	public static boolean active() {
		return !Double.isNaN(wish);
	}

	/** The engines follow another aircraft. */
	public static boolean beside() {
		return active() && mate >= 0;
	}

	static void stop() {
		wish = Double.NaN;
		mate = -1;
		brake = false;
	}

	static void begin(B2Entity a) {
		FlightModel f = a.flight;
		wish = Math.max(f.airspeed, f.frame.stall * 1.2);
		last = f.airspeed;
		brake = false;
		drift = 0;
		B2Entity other = neighbour(a);
		mate = other == null ? -1 : other.getId();
		if (other != null) {
			// who comes from behind and is faster needs a way to slow down, and ends up beside the other one if he has begun in time
			double extra = Math.max(0, f.airspeed - other.velocity().length()), now = ahead(a, other);
			place = Math.max(now - extra * extra / 7.4, Math.min(now, -25));
		}
		Voice.say(other == null ? "hold" : "beside", 20, null);
	}

	/** Every tick instead of the pilot's hand. @return thrust, 0..1 */
	static float throttle(B2Entity a) {
		FlightModel f = a.flight;
		double v = f.airspeed, change = (v - last) * 20;
		last = v;
		if (mate >= 0) {
			B2Entity other = Minecraft.getInstance().level.getEntity(mate) instanceof B2Entity b && flies(b) ? b : null;
			if (other == null || other.distanceToSqr(a) > LOST * LOST || turned(a, other) > 80) mate = -1;
			else {
				drift += (ahead(a, other) - place - drift) * 0.12;
				wish = Math.max(f.frame.stall * 1.15, other.velocity().length() + Mth.clamp(drift * 0.4, -14, 14));
			}
		}
		// what the air and a climb or a dive take away can be read from the change of the speed
		double full = Math.max(1.5, f.frame.thrust * (1 - v / f.frame.thrustEnds)), power = f.power + (Mth.clamp((wish - v) * 0.6, -4, 5) - change) / full;
		brake = v - wish > (brake ? 1 : 5) && power < 0.05;
		return (float) Mth.clamp(power, 0, 1);
	}

	/** Too fast even without thrust, as in a dive. */
	static boolean brake() {
		return brake;
	}

	private static boolean flies(B2Entity a) {
		return !a.isRemoved() && !a.has(B2Entity.GROUND) && !a.has(B2Entity.DYING);
	}

	/** Blocks by which another aircraft is ahead, along its own way. */
	private static double ahead(B2Entity a, B2Entity other) {
		Vec3 way = other.velocity();
		return way.lengthSqr() < 1 ? 0 : other.position().subtract(a.position()).dot(way.normalize());
	}

	/** Degrees between the ways of both. */
	private static double turned(B2Entity a, B2Entity other) {
		return Math.toDegrees(Math.acos(Mth.clamp(a.velocity().normalize().dot(other.velocity().normalize()), -1, 1)));
	}

	/** The locked aircraft or the nearest one, if it flies about the same way. */
	private static B2Entity neighbour(B2Entity a) {
		B2Entity best = null;
		double least = NEAR;
		for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
			if (!(e instanceof B2Entity b) || b == a || !flies(b) || turned(a, b) > 45 || Math.abs(b.velocity().length() - a.velocity().length()) > 60) continue;
			double distance = b.distanceTo(a);
			if (b.getId() == Sight.lockedId() && distance < AIMED) return b;
			if (distance < least) {
				least = distance;
				best = b;
			}
		}
		return best;
	}
}
