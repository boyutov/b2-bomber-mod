package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.Puppet;
import io.github.boyutov.b2.flight.FlightModel;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What the engines do while the pilot neither speeds up nor slows down: they hold the present speed and give it up little by little, until a
 * comfortable one is left. Beside a friend they keep his speed instead.
 */
public final class Cruise {
	/** Within this distance a friend is taken for company, a locked one from farther; beyond the last it is lost. Blocks. */
	private static final double NEAR = 90, AIMED = 220, LOST = 400;
	/** Seconds in which two thirds of the speed above the comfortable one are gone. */
	private static final double FADE = 22;
	/** Speed to hold, m/s, and that of the last tick. */
	private static double wish = Double.NaN, last;
	private static int age;
	/** The other aircraft, or -1, how far it was ahead when it began, and how far it has moved from there; the last one is smoothed, because news from the network come in jerks. */
	private static int mate = -1;
	private static double place, drift;
	/** Ticks since it began. */
	private static int since;
	private static boolean brake;

	private Cruise() {
	}

	/** The engines follow another aircraft. */
	public static boolean beside() {
		return mate >= 0;
	}

	/** The pilot has the thrust in his own hand again. */
	static void stop() {
		wish = Double.NaN;
		mate = -1;
		brake = false;
	}

	/** The slowest speed at which there is still some room above the stall. */
	static double least(B2Entity a) {
		return a.flight.frame.stall * (a.has(B2Entity.GEAR) ? 1.18 : 1.25);
	}

	/** The speed that is left in the end: that of the approach when the wheels are out. */
	private static double comfortable(B2Entity a) {
		return a.has(B2Entity.GEAR) ? a.flight.frame.approach + 3 : a.flight.frame.cruise;
	}

	private static void begin(B2Entity a) {
		FlightModel f = a.flight;
		// in the first tick aboard the air has not been felt yet
		wish = Math.max(f.airspeed, a.velocity().length());
		brake = false;
		drift = since = 0;
		B2Entity other = friend(a);
		mate = other == null ? -1 : other.getId();
		if (other == null) return;
		// who comes from behind and is faster needs a way to slow down, and ends up beside the other one if he has begun in time
		double extra = Math.max(0, wish - other.velocity().length()), now = ahead(a, other);
		place = Math.max(now - extra * extra / 7.4, Math.min(now, -25));
		Voice.say("beside", 900, null);
	}

	/** Every tick without a key for the thrust. @return thrust, 0..1 */
	static float coast(B2Entity a) {
		if (Double.isNaN(wish)) begin(a);
		FlightModel f = a.flight;
		double v = f.airspeed, rest = comfortable(a);
		boolean wheels = a.has(B2Entity.GEAR);
		if (mate >= 0) {
			B2Entity other = Minecraft.getInstance().level.getEntity(mate) instanceof B2Entity b && flies(b) ? b : null;
			since++;
			// somebody of the story flies beside him now, or both have begun at the same moment and would only follow each other: one of them has to lead
			boolean lead = other != null && other.has(B2Entity.BESIDE) && (other instanceof Puppet || since < 60 && a.getId() < other.getId());
			if (other == null || lead || other.distanceToSqr(a) > LOST * LOST || turned(a, other) > 60) {
				mate = -1;
				wish = v;
			} else {
				drift += (ahead(a, other) - place - drift) * 0.12;
				wish = other.velocity().length() + Mth.clamp(drift * 0.4, -14, 14);
			}
		} else {
			// a dive makes faster, and that stays; what a climb or a hard turn has cost comes back only as far as is comfortable
			if (v > wish && !wheels && f.vy < -0.05 * v) wish = v;
			if (wish > rest) wish = Math.max(rest, wish - (wish - rest + 3) * 0.05 / (v < wish - 3 ? FADE / 3 : FADE));
		}
		wish = Math.max(wish, least(a));
		return hold(a, wish);
	}

	/** Thrust that brings the aircraft to a speed and keeps it there. */
	static float hold(B2Entity a, double speed) {
		FlightModel f = a.flight;
		double v = f.airspeed, change = a.tickCount - age == 1 ? (v - last) * 20 : 0;
		last = v;
		age = a.tickCount;
		// what the air and a climb or a dive take away can be read from the change of the speed
		double full = Math.max(1.5, f.frame.thrust * (1 - v / f.frame.thrustEnds)), power = f.power + (Mth.clamp((speed - v) * 0.6, -4, 5) - change) / full;
		// too fast even without thrust: beside a friend or with the wheels out the brake helps
		brake = (mate >= 0 || a.has(B2Entity.GEAR)) && v - speed > (brake ? 1 : 5) && power < 0.05;
		// full thrust is for the pilot who asks for it, and for one who would fall out of the sky
		return (float) Mth.clamp(power, 0, v < least(a) || mate >= 0 ? 1 : 0.85);
	}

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

	/** The locked aircraft or the nearest one, if it flies about the same way and as fast. Whoever wants to shoot is no company, and who follows somebody himself cannot lead. */
	private static B2Entity friend(B2Entity a) {
		B2Entity best = null;
		double least = NEAR;
		for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
			if (!(e instanceof B2Entity b) || b == a || b instanceof FighterEntity || b.has(B2Entity.OPPONENT) || b.has(B2Entity.BESIDE) || !flies(b) || turned(a, b) > 25 || Math.abs(b.velocity().length() - a.velocity().length()) > 25) continue;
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
