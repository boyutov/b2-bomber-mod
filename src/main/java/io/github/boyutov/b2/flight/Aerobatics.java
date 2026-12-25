package io.github.boyutov.b2.flight;

import static io.github.boyutov.b2.flight.Vectors.*;

/**
 * Flight without limits: what the pilot wants, as a direction to fly to and a direction for the roof, in any attitude. The wish comes
 * from mouse and keys, from a ready-made figure, or leads back to level flight. {@link FlightModel} does the flying.
 *
 * <p>Knows nothing about Minecraft, so every figure can be tried out on its own, also by the game before it begins.
 */
public final class Aerobatics {
	/** Ready-made figures; the training opponent flies them. */
	public enum Figure {ROLL_LEFT, ROLL_RIGHT, LOOP, TURN_BACK, CLIMB}

	public enum Mode {OFF, BY_HAND, FIGURE, LEVELLING}

	/** Height of the ground, or negative infinity where it is not known. */
	public interface Ground {
		double height(double x, double z);
	}

	private static final double DT = 0.05;
	private static final double[] SKY = {0, 1, 0};
	/** The aim of the controls is never further ahead of the flying path than this, and the view of the pilot than that. */
	private static final double LEAD = Math.toRadians(38), VIEW = Math.toRadians(42);
	private static final double QUARTER = Math.PI / 2;
	/** The nearest that any part of the aircraft may come to the ground, blocks. */
	private static final double MARGIN = 12;
	/** Land that has not arrived yet is taken to be this much higher than the land below the aircraft. */
	private static final double HILL = 15;
	/** Speed at which the figures look best, the pull of a barrel roll and its speed. */
	private static final double SPEED = 47, BARREL = 12, ROLL = 2.3;

	public Mode mode = Mode.OFF;
	public Figure figure;
	/** Flown as soon as the present figure is over. */
	private Figure next;

	/** Where to fly and where the roof shall point: unit vectors, square to each other. */
	public double[] aim = {0, 0, 1}, up = SKY.clone();
	/** By hand: "up" in the eyes of the pilot. The roof points there too, unless the roll keys have turned the aircraft. */
	public double[] head = SKY.clone();
	/** The path at the last tick. */
	private double[] path = {0, 0, 1};
	/** Speed of the roll about the aim, rad/s, positive to the right. */
	private double rolling;

	// ---- by hand
	/** Angle that the roll keys have put between head and roof, positive to the right. */
	private double lean;
	/** How much the mouse has moved lately, and for how many ticks nothing has moved the nose. */
	private double steered;
	private int steady;
	private boolean pulling, falling, upright, snap, caught, below;
	/** Where a roll will come to rest after the key was let go, and how far the key has turned the aircraft. */
	private double resting, swept;
	private boolean rollKey;

	// ---- the running figure
	private double[] ahead = {0, 0, 1};
	private double angle, done, whole, rise;
	private int phase, ticks, calm;

	public boolean active() {
		return mode != Mode.OFF;
	}

	public void stop() {
		mode = Mode.OFF;
		figure = next = null;
	}

	// ---- by hand -------------------------------------------------------------------------------------------------------

	/** The pilot flies without limits from now on. @param look where the pilot looks, @param top what is up in the picture */
	public void byHand(FlightModel f, double[] look, double[] top) {
		mode = Mode.BY_HAND;
		figure = next = null;
		path = f.path();
		aim = towards(path, look, VIEW);
		head = square(top, aim);
		up = square(f.axis(1), aim);
		rolling = steered = lean = resting = swept = 0;
		steady = 0;
		pulling = falling = snap = caught = rollKey = false;
		upright = true;
	}

	/** The mouse moves the nose, also over the zenith. Radians. */
	public void look(double noseUp, double right) {
		if (mode != Mode.BY_HAND || pulling) return;
		double[] wish = turned(turned(aim, cross(aim, head), noseUp), head, -right);
		if (angle(wish, path) > VIEW) wish = towards(path, wish, VIEW);
		carry(wish);
		double moved = Math.abs(noseUp) + Math.abs(right);
		steered += moved;
		if (moved > 0.002) steady = 0;
		snap = false;
	}

	/** Whether the pull key bends the path now, so that the picture should follow the aircraft and not the aim. */
	public boolean pulling() {
		return pulling;
	}

	/** Turned away from upright by the roll keys, and staying there. */
	public boolean leaning() {
		return mode == Mode.BY_HAND && !pulling && rolling == 0 && Math.abs(lean) > 0.5;
	}

	/** Moves the aim; the head keeps its place as well as it can. */
	private void carry(double[] to) {
		double turn = angle(aim, to);
		if (turn > 1e-9 && turn < 3.1) head = turned(head, unit(cross(aim, to)), turn);
		aim = to;
		head = square(head, aim);
	}

	private void hand(FlightModel f, FlightModel.Controls c, double roll, boolean pull) {
		// no more speed than a round loop needs, least of all on the way down
		c.throttle = Math.min(c.throttle, FlightModel.clamp((63 - f.airspeed + 17 * path[1]) / 13, 0, 1));
		c.brake |= f.airspeed > 47 && path[1] < -0.3;
		steered *= 0.88;
		steady++;

		// ---- the nose
		if (pull) {
			// the aim runs ahead of the path, towards the roof
			double[] roof = square(turned(head, aim, lean), path);
			carry(towards(aim, unit(plus(plus(path, path, Math.cos(LEAD) - 1), roof, Math.sin(LEAD))), Math.toRadians(9)));
			steady = 0;
		} else if (pulling) {
			// let go: stay on this course, a little further than the path has come by now
			carry(towards(path, aim, Math.toRadians(7)));
			snap = true;
		}
		pulling = pull;
		if (snap) {
			// a hand that lets go near the vertical or near the horizon meant exactly that, and nobody wants to stay in a dive
			double[] goal = aim[1] > 0.88 ? SKY : aim[1] < 0.26 ? level(f, aim) : aim;
			if (angle(aim, goal) > 1e-3) carry(towards(aim, goal, Math.toRadians(aim[1] < -0.26 ? 2.4 : 1.4)));
		}
		double lead = angle(aim, path);
		if (lead > VIEW) carry(towards(aim, path, Math.min(lead - VIEW, Math.toRadians(8))));
		// without speed the nose falls, whatever the pilot wants; with new speed the aircraft catches itself
		boolean fell = falling;
		falling = f.airspeed < (falling ? 31 : 17);
		caught = !falling && (fell || caught && Math.abs(aim[1]) > 0.02 && !pull);
		if (falling || caught) {
			carry(towards(aim, unit(plus(level(f, path), SKY, falling ? -0.55 : 0)), Math.toRadians(2.4)));
			steady = 0;
		}

		// ---- the bank: the roll keys turn the aircraft for as long as they are held
		boolean flat = Math.abs(aim[1]) < 0.7;
		if (roll != 0) {
			rolling = FlightModel.approach(rolling, roll * ROLL, 9 * DT);
			lean += rolling * DT;
			swept = rollKey ? swept + Math.abs(rolling) * DT : 0;
			steered = 0;
		} else {
			double stop = lean + rolling * Math.abs(rolling) / 16;
			if (rollKey) resting = flat ? rest(stop, rolling >= 0, swept > 5) : stop;
			// the hand on the mouse wants to fly on normally: roll upright
			if (steered > Math.toRadians(5)) resting = Math.rint(stop / (4 * QUARTER)) * 4 * QUARTER;
			double off = resting - lean;
			if (Math.abs(off) < 0.05 && Math.abs(rolling) < 0.7) {
				rolling = 0;
				lean = resting = Math.IEEEremainder(resting, 4 * QUARTER);
				if (Math.abs(lean) < 0.01) lean = resting = 0;
			} else {
				rolling = FlightModel.approach(rolling, Math.copySign(Math.min(ROLL, Math.sqrt(11 * Math.abs(off))), off), 9 * DT);
				lean += rolling * DT;
			}
		}
		rollKey = roll != 0;

		// ---- the horizon in the eyes of the pilot
		double tilt = bank(aim, head);
		if (flat && Math.abs(tilt) > 1e-4) {
			// upside down after half a loop: nothing happens as long as the pilot goes on, otherwise head and aircraft roll upright
			if (Math.abs(tilt) < 1.75) upright = true;
			else if (steady < 14) upright = false;
			if (upright || steady >= 14) {
				double step = Math.copySign(Math.min(Math.abs(tilt), Math.toRadians(Math.abs(tilt) < 1.75 ? 4.5 : 6.5)), tilt);
				head = turned(head, aim, -step);
				// a bank that was made with the keys stays where it is
				if (lean != 0) {
					lean += step;
					resting += step;
				}
			}
		} else if (!flat && lean != 0 && roll == 0) {
			// straight up or down there is no horizon: the picture turns to the aircraft
			double step = FlightModel.clamp(lean, -Math.toRadians(5), Math.toRadians(5));
			head = turned(head, aim, step);
			lean -= step;
			resting -= step;
		} else if (roll == 0) {
			// out of a steep climb the aircraft comes with any bank: on to the next quarter
			resting = Math.rint(resting / QUARTER) * QUARTER;
		}

		// turning with the mouse: lean into the turn
		double[] beside = cross(path, square(head, path));
		double into = pull || lean != 0 || roll != 0 ? 0 : FlightModel.clamp(2.4 * dot(aim, beside), -1.2, 1.2);
		up = turned(head, aim, lean + into);
	}

	/** The way ahead without its height; from straight up over the belly, from straight down towards the roof. */
	private static double[] level(FlightModel f, double[] way) {
		if (Math.abs(way[1]) < 0.94) return unit(new double[] {way[0], 0, way[2]});
		double[] roof = f.axis(1);
		double k = way[1] > 0 ? -1 : 1;
		return unit(new double[] {roof[0] * k, 0, roof[2] * k});
	}

	/** Where a roll comes to rest: at the next quarter, rather onwards than back. After a whole turn also a late hand meant upright. */
	private static double rest(double stop, boolean right, boolean round) {
		double upright = Math.rint(stop / (4 * QUARTER)) * 4 * QUARTER, late = right ? stop - upright : upright - stop;
		if (round && late > 0 && late < 0.8 * QUARTER) return upright;
		double before = Math.floor(stop / QUARTER) * QUARTER, after = before + QUARTER;
		return (stop - before) * (right ? 1.5 : 1) < (after - stop) * (right ? 1 : 1.5) ? before : after;
	}

	/** Whether the aircraft and the view are back in the range of normal flight. */
	public boolean ordinary(FlightModel f) {
		return mode == Mode.BY_HAND && !pulling && !falling && !caught && lean == 0 && rolling == 0 && Math.abs(aim[1]) < 0.53 && Math.abs(bank(aim, head)) < 0.03
				&& Math.abs(path[1]) < 0.57 && Math.abs(bank(path, f.axis(1))) < 0.9 && Math.abs(f.loadFactor - 1) < 0.9;
	}

	/** Bank of a roof direction about a direction of flight: 0 upright, positive with the right wing down. */
	private static double bank(double[] forward, double[] roof) {
		double[] level = square(SKY, forward), right = cross(forward, level);
		return Math.atan2(dot(roof, right), dot(roof, level));
	}

	// ---- figures ---------------------------------------------------------------------------------------------------------

	/** Begins a figure, or keeps it in mind until the present one is over. */
	public void fly(FlightModel f, Figure wish) {
		if (mode == Mode.FIGURE) {
			next = wish;
			return;
		}
		path = f.path();
		// figures begin upright and more or less level
		if (Math.abs(bank(path, f.axis(1))) > Math.toRadians(50) || Math.abs(path[1]) > 0.6) {
			level(f, 0);
			next = wish;
			return;
		}
		begin(f, wish);
	}

	private void begin(FlightModel f, Figure wish) {
		mode = Mode.FIGURE;
		figure = wish;
		next = null;
		ahead = unit(new double[] {path[0], 0, path[2]});
		angle = Math.asin(path[1]);
		phase = ticks = calm = 0;
		rolling = done = 0;
		if (wish == Figure.ROLL_LEFT || wish == Figure.ROLL_RIGHT) {
			double bank = bank(path, f.axis(1)) * side();
			whole = 2 * Math.PI - bank;
			angle = bank;
		}
	}

	private int side() {
		return figure == Figure.ROLL_LEFT ? -1 : 1;
	}

	/** A direction in the plane of a loop, 0 ahead, a quarter turn straight up. */
	private double[] inPlane(double a) {
		return plus(new double[] {ahead[0] * Math.cos(a), 0, ahead[2] * Math.cos(a)}, SKY, Math.sin(a));
	}

	/** One turn about the nose while the path winds once around a straight line, like on the inside of a barrel. */
	private void barrel(FlightModel f, FlightModel.Controls c) {
		double left = whole - done;
		rolling = Math.min(FlightModel.approach(rolling, ROLL, 9 * DT), Math.sqrt(2 * 7 * Math.max(0, left)) + 0.05);
		done = Math.min(whole, done + rolling * DT);
		double[] line = unit(plus(ahead, SKY, 0.035)), wing = cross(line, square(SKY, line)), roof = cross(wing, line);
		double turn = 2 * Math.PI * done / whole, v = Math.max(30, f.airspeed), r = BARREL / ROLL, g = BARREL / FlightModel.STUNT_GAIN;
		double[] wish = plus(plus(new double[] {line[0] * v, line[1] * v, line[2] * v}, wing, side() * (r * (1 - Math.cos(turn)) + g * Math.sin(turn))), roof, r * Math.sin(turn) + g * Math.cos(turn));
		aim = unit(left > 0 ? wish : line);
		up = square(turned(roof, line, side() * (angle + done)), aim);
		c.rolling = left > 0 ? side() * rolling : 0;
		c.throttle = hold(f, SPEED + 1);
		if (left <= 0 && Math.abs(bank(path, f.axis(1))) < Math.toRadians(6) && ++calm > 3 || ticks > 160) over(f);
	}

	private void loop(FlightModel f, FlightModel.Controls c) {
		double now = Math.atan2(path[1], dot(path, ahead));
		angle += FlightModel.wrap(now - angle);
		double v = f.airspeed, half = Math.PI / 2;
		// tighter and slower on the way down, so that a loop ends above the place where it began
		double lead = FlightModel.clamp(v / (angle < Math.PI ? 58 : 42) / FlightModel.STUNT_GAIN, 0.25, LEAD);
		c.throttle = angle < 1.9 ? 1 : angle < 5.6 ? hold(f, SPEED - 6) : hold(f, SPEED + 3);
		c.brake = v > 43 && angle > 2.8 && angle < 5.6;
		if (phase == 0) {
			// a figure needs speed
			aim = inPlane(0);
			up = SKY.clone();
			if (v > 43 || ticks > 90) phase = 1;
			else return;
		}
		if (figure == Figure.LOOP) {
			double to = Math.min(angle + lead, 4 * half);
			aim = inPlane(to);
			up = inPlane(to + half);
			if (angle > 4 * half - 0.1) over(f);
		} else if (figure == Figure.TURN_BACK) {
			double to = Math.min(angle + lead, 2 * half);
			aim = inPlane(to);
			up = inPlane(to + half);
			if (phase == 1 && angle > 2 * half - 0.3) {
				phase = 2;
				rolling = 0;
			}
			if (phase == 2) {
				double left = Math.PI - done;
				rolling = Math.min(FlightModel.approach(rolling, 2, 6 * DT), Math.sqrt(2 * 5 * Math.max(0, left)) + 0.05);
				done = Math.min(Math.PI, done + rolling * DT);
				aim = unit(plus(inPlane(2 * half), SKY, 0.03));
				up = square(turned(new double[] {0, -1, 0}, aim, done), aim);
				c.rolling = left > 0 ? rolling : 0;
				c.throttle = 1;
				if (left <= 0 && Math.abs(bank(path, f.axis(1))) < Math.toRadians(7)) over(f);
			}
		} else {
			if (phase == 1) {
				double to = Math.min(angle + lead, half);
				aim = inPlane(to);
				up = inPlane(to + half);
				if (angle > half - 0.08) {
					phase = 2;
					ticks = 0;
				}
			}
			if (phase == 2) {
				aim = SKY.clone();
				up = square(up, aim);
				c.throttle = 1;
				if (ticks > 34 || v < 14) {
					// over the belly back to level flight
					phase = 3;
					double[] roof = f.axis(1);
					ahead = unit(new double[] {-roof[0], 0, -roof[2]});
					angle = half;
				}
			}
			if (phase == 3) {
				double to = Math.max(angle - 0.55, 0);
				aim = inPlane(to);
				up = inPlane(to + half);
				c.throttle = 0.9;
				if (angle < 0.1) over(f);
			}
		}
		if (ticks > 500) level(f, 0);
	}

	/** Thrust for a steady speed. */
	private static double hold(FlightModel f, double speed) {
		return FlightModel.clamp(0.42 + (speed - f.airspeed) * 0.09, 0, 1);
	}

	private void over(FlightModel f) {
		calm = 0;
		rolling = 0;
		if (next != null) {
			path = f.path();
			begin(f, next);
			return;
		}
		stop();
	}

	// ---- back to level flight ----------------------------------------------------------------------------------------------

	/** Rolls upright and flies level. @param climb angle of the climb to end with, radians */
	public void level(FlightModel f, double climb) {
		level(f, climb, false);
	}

	/** @param through on through the lowest point, as at the end of a loop, instead of rolling upright first */
	private void level(FlightModel f, double climb, boolean through) {
		mode = Mode.LEVELLING;
		figure = next = null;
		rise = climb;
		ticks = 0;
		rolling = 0;
		path = f.path();
		ahead = level(f, path);
		below = through && Math.abs(path[1]) < 0.94;
		if (below) ahead = new double[] {-ahead[0], 0, -ahead[2]};
	}

	private void levelling(FlightModel f, FlightModel.Controls c) {
		double[] goal = unit(plus(ahead, SKY, Math.tan(rise)));
		aim = towards(path, goal, LEAD);
		if (below && angle(path, goal) < 1.2) below = false;
		up = head = below ? square(goal, aim) : Math.abs(aim[1]) < 0.96 ? square(SKY, aim) : square(f.axis(1), aim);
		c.throttle = path[1] < -0.3 ? 0.1 : hold(f, SPEED);
		c.brake = f.airspeed > 52 && path[1] < 0;
		if (angle(path, goal) < Math.toRadians(6) && Math.abs(bank(path, f.axis(1))) < Math.toRadians(8) || ticks > 220) {
			if (rise > 0.2) {
				// away from the ground: nose down again
				rise = 0.06;
				return;
			}
			if (next != null) begin(f, next);
			else over(f);
		}
	}

	// ---- every tick ------------------------------------------------------------------------------------------------------------

	/**
	 * Fills in the controls for the next tick.
	 *
	 * @param roll the roll keys, -1 left to 1 right
	 * @param pull the key that raises the nose
	 */
	public void tick(FlightModel f, FlightModel.Controls c, double roll, boolean pull) {
		if (mode == Mode.OFF) return;
		ticks++;
		path = f.path();
		c.free = true;
		c.hold = false;
		c.rolling = 0;
		if (mode == Mode.BY_HAND) {
			hand(f, c, roll, pull);
			c.rolling = rolling;
			// a quick roll winds the path a little around its line
			if (Math.abs(rolling) > 1) aim(c, unit(plus(aim, up, BARREL * rolling * rolling / (ROLL * ROLL * FlightModel.STUNT_GAIN * Math.max(30, f.airspeed)))));
			else aim(c, aim);
		} else {
			c.brake = false;
			if (mode == Mode.LEVELLING) levelling(f, c);
			else if (figure == Figure.ROLL_LEFT || figure == Figure.ROLL_RIGHT) barrel(f, c);
			else loop(f, c);
		}
		if (mode != Mode.BY_HAND) aim(c, aim);
		c.upX = up[0];
		c.upY = up[1];
		c.upZ = up[2];
	}

	private static void aim(FlightModel.Controls c, double[] to) {
		c.aimX = to[0];
		c.aimY = to[1];
		c.aimZ = to[2];
	}

	// ---- looking ahead --------------------------------------------------------------------------------------------------------------

	private static final FlightModel.Terrain NOTHING = new FlightModel.Terrain() {
		@Override
		public double surface(double x, double yTop, double z, double depth) {
			return NONE;
		}

		@Override
		public boolean solid(double x, double y, double z) {
			return false;
		}
	};
	/** Nose, tail, wing tips and wheels in body axes, from the centre of gravity. */
	private static final double[][] CORNERS = {{0, 0, -10}, {0, 0, 11}, {26, 0, 8}, {-26, 0, 8}, {0, -2, 0}};

	/** Whether there is enough room for a figure from here. */
	public static boolean fits(FlightModel f, Figure figure, Ground ground) {
		Aerobatics a = new Aerobatics();
		a.fly(f, figure);
		return a.clearance(f, ground, 420) > MARGIN;
	}

	/** Smallest distance to the ground during the next seconds if the aircraft were brought back to level flight now. */
	private static double clearance(FlightModel f, double climb, boolean through, Ground ground) {
		Aerobatics a = new Aerobatics();
		a.level(f, climb, through);
		return a.clearance(f, ground, 64);
	}

	/**
	 * Looks ahead and takes over in the last moment in which the ground can still be avoided.
	 *
	 * @return whether that happened now
	 */
	public boolean guard(FlightModel f, Ground ground) {
		boolean hand = mode == Mode.BY_HAND;
		if (!hand && (mode != Mode.FIGURE || ticks % 3 != 0 || ahead(f, ground) > MARGIN * 0.5)) return false;
		// in a steep dive a moment changes a lot, so there has to be more in reserve
		double margin = hand ? MARGIN + 0.14 * Math.max(0, -f.vy) : Double.POSITIVE_INFINITY, best = Double.NEGATIVE_INFINITY;
		int way = 0;
		for (int i = 0; i < 3; i++) {
			// level, up and away, or on through the lowest point when the aircraft is on its back
			if (i == 2 && (f.path()[1] > -0.3 || f.axis(1)[1] > 0.1)) break;
			double clear = clearance(f, i == 1 ? 0.75 : 0.1, i == 2, ground);
			if (clear > margin) return false;
			if (clear > best) {
				best = clear;
				way = i;
			}
		}
		level(f, way == 1 ? 0.75 : 0.1, way == 2);
		return true;
	}

	/** Smallest distance to the ground during the rest of the present figure. */
	private double ahead(FlightModel f, Ground ground) {
		Aerobatics a = new Aerobatics();
		a.mode = mode;
		a.figure = figure;
		a.next = next;
		a.aim = aim;
		a.up = up;
		a.path = path;
		a.rolling = rolling;
		a.ahead = ahead;
		a.angle = angle;
		a.done = done;
		a.whole = whole;
		a.rise = rise;
		a.phase = phase;
		a.ticks = ticks;
		a.calm = calm;
		return a.clearance(f, ground, 420);
	}

	private double clearance(FlightModel from, Ground ground, int limit) {
		FlightModel f = new FlightModel();
		f.copy(from);
		FlightModel.Controls c = new FlightModel.Controls();
		c.gearDown = false;
		double least = Double.POSITIVE_INFINITY, unknown = ground.height(from.x, from.z) + HILL;
		boolean figures = mode == Mode.FIGURE || next != null;
		for (int i = 0; i < limit && (active() || !figures); i++) {
			tick(f, c, 0, false);
			f.tick(c, NOTHING);
			if (i % 3 != 0) continue;
			double[] right = f.axis(0), roof = f.axis(1), nose = f.axis(2);
			for (double[] p : CORNERS) {
				double x = f.x + right[0] * p[0] + roof[0] * p[1] - nose[0] * p[2], y = f.y + right[1] * p[0] + roof[1] * p[1] - nose[1] * p[2], z = f.z + right[2] * p[0] + roof[2] * p[1] - nose[2] * p[2];
				double height = ground.height(x, z);
				least = Math.min(least, y - (height == FlightModel.Terrain.NONE ? unknown : height));
			}
			if (least < 0) break;
		}
		return least;
	}
}
