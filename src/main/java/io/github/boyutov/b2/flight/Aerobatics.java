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
	/** An aircraft that leans to one side turns this much quicker than a real one. */
	private static final double TURN = 1.4;
	/** Bank to each side when the wings rock. */
	private static final double ROCK = 0.68;
	/** The pull of a barrel roll. */
	private static final double BARREL = 12;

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
	/** The roll key is down; it has been let go and the roll dies away; the wings shall come to rest level with the horizon. */
	private boolean rollKey, coasting, toLevel;
	/** The last roll key, ticks since it was let go or for which it is held, and how often the other one has followed at once. */
	private double lastKey;
	private int idle, held, swings;
	/** Ticks for which the present roll key and the one before it have been held. */
	private int pushed, touched;
	/** The side of the present roll key, and the bank at which it was pressed. */
	private double side, begun;
	/** Ticks since the aircraft is on its way to the bank at which it shall rest. */
	private int settling;
	/** Rocking the wings: the side of the present swing, or 0, and how many are still to come. */
	private double swing;
	private int more;
	/** Ticks for which the nose has been standing across the path, or 0. */
	private int rear;
	/** The way that was flown before. */
	private double[] entry = {0, 0, 1};
	/** It stands there no longer than this. */
	private static final int LONGEST = 40;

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
		steady = swings = more = pushed = touched = settling = 0;
		lastKey = swing = 0;
		rear = 0;
		pulling = falling = snap = caught = rollKey = coasting = toLevel = false;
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
		return pulling || rear > 0;
	}

	/** The nose stands far above the path while the aircraft flies on: the cobra. */
	public boolean rearing() {
		return mode == Mode.BY_HAND && rear > 0;
	}

	/** Begins it. */
	public void rear() {
		if (mode != Mode.BY_HAND || rear > 0) return;
		rear = 1;
		entry = unit(new double[] {path[0], Math.max(path[1], 0.02), path[2]});
	}

	/** Whether the aircraft can do that at all, and has the speed and the room for it. */
	public static boolean mayRear(FlightModel f, Ground ground) {
		if (!f.frame.vectored || f.gear > 0.05 || f.authority < 1 || f.airspeed < f.frame.stall * 1.35 || f.airspeed > 108) return false;
		double[] path = f.path();
		double height = ground.height(f.x, f.z);
		return path[1] > -0.3 && path[1] < 0.5 && Math.abs(bank(path, f.axis(1))) < 0.8 && f.alpha < 0.6 && (height == FlightModel.Terrain.NONE || f.y - height > 40 - 110 * Math.min(0, path[1]));
	}

	/** Turned away from upright by the roll keys, and staying there. */
	public boolean leaning() {
		return mode == Mode.BY_HAND && !pulling && rolling == 0 && Math.abs(lean) > 1.3;
	}

	/** Moves the aim; the head keeps its place as well as it can. */
	private void carry(double[] to) {
		double turn = angle(aim, to);
		if (turn > 1e-9 && turn < 3.1) head = turned(head, unit(cross(aim, to)), turn);
		aim = to;
		head = square(head, aim);
	}

	/** The whole aircraft as a brake: the nose goes up across the path and stays there until the brake is let go, while the engines carry the weight. */
	private void across(FlightModel f, FlightModel.Controls c) {
		boolean on = c.brake && rear < LONGEST && f.airspeed > f.frame.stall * 0.8;
		if (!on && rear < LONGEST) rear = LONGEST;
		rear++;
		// neither the aim nor the horizon matter now: straight on, wings level
		aim = on ? path : towards(path, entry, LEAD);
		head = square(SKY, aim);
		up = head.clone();
		rolling = lean = resting = swept = steered = swing = 0;
		more = steady = 0;
		pulling = snap = falling = caught = rollKey = coasting = toLevel = false;
		upright = true;
		c.rear = on;
		c.throttle = on ? 0.42 : 1;
		c.brake = on;
		if (!on && (f.alpha < 0.4 || rear > LONGEST + 50)) rear = 0;
	}

	private void hand(FlightModel f, FlightModel.Controls c, double roll, boolean pull) {
		if (rear > 0) {
			across(f, c);
			return;
		}
		// no more speed than a round loop needs, least of all on the way down
		c.throttle = Math.min(c.throttle, FlightModel.clamp((f.frame.handSpeed - f.airspeed + 17 * path[1]) / 13, 0, 1));
		c.brake |= f.airspeed > f.frame.figureSpeed && path[1] < -0.3;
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
		falling = f.airspeed < f.frame.stall * (falling ? 1.24 : 0.68);
		caught = !falling && (fell || caught && Math.abs(aim[1]) > 0.02 && !pull);
		if (falling || caught) {
			carry(towards(aim, unit(plus(level(f, path), SKY, falling ? -0.55 : 0)), Math.toRadians(2.4)));
			steady = 0;
		}

		// ---- the bank: the roll keys command the speed of the roll, gently at first, and the bank stays where they are let go
		boolean flat = Math.abs(aim[1]) < 0.7;
		double fastest = f.frame.keyRoll, brake = f.frame.keyStop, soft = brake / 2;
		double[] wished = turned(head, aim, lean), wing = cross(aim, wished), roofNow = f.axis(1);
		double real = lean - Math.atan2(-dot(roofNow, wing), dot(roofNow, wished)), speed = -f.wz, stop = real + 0.15 * speed;
		pushed = roll == 0 || roll * rolling < 0 ? 0 : pushed + 1;
		// whoever has already rolled beyond the back and presses the other key wants to roll back
		rock(roll, flat && (swing != 0 || (Math.rint(stop / (4 * QUARTER)) * 4 * QUARTER + roll * ROCK - lean) * roll > 0));
		if (swing != 0) {
			double base = Math.rint(lean / (4 * QUARTER)) * 4 * QUARTER, off = base + swing * ROCK - lean;
			rolling = FlightModel.approach(rolling, Math.copySign(Math.min(0.8 * fastest, Math.sqrt(0.75 * soft * Math.abs(off))), off), 0.7 * soft * DT);
			lean += rolling * DT;
			resting = base;
			steered = swept = 0;
			coasting = false;
			toLevel = true;
			if (off * swing < 0.3 * ROCK && more > 0) {
				more--;
				swing = -swing;
			} else if (off * swing < 0.1 * ROCK && roll == 0) {
				swing = 0;
			}
		} else if (roll != 0) {
			if (!rollKey || roll != side) {
				begun = Math.IEEEremainder(real, 4 * QUARTER);
				// a roll that is already under way goes on from there
				rolling = speed;
				if (roll * speed > 0) pushed = Math.max(pushed, (int) (0.8 * Math.min(1, roll * speed / fastest) * f.frame.keyTime / DT));
			}
			side = roll;
			double t = Math.min(1, pushed * DT / f.frame.keyTime);
			rolling = FlightModel.approach(rolling, roll * fastest * (0.18 + 0.82 * t * t * (3 - 2 * t)), brake * DT);
			lean = real;
			swept = rollKey ? swept + Math.abs(speed) * DT : 0;
			steered = 0;
			toLevel = false;
		} else {
			double level = Math.rint(stop / (4 * QUARTER)) * 4 * QUARTER;
			if (rollKey) {
				resting = flat ? rest(stop, rolling >= 0, swept > 5, begun * side < -0.05 && Math.abs(begun) < QUARTER) : stop;
				coasting = resting == stop;
				toLevel = resting == level;
			}
			// the hand on the mouse wants to fly on normally: roll upright
			if (steered > Math.toRadians(5)) {
				resting = level;
				coasting = false;
				toLevel = true;
			}
			if (coasting) {
				// let go: the roll dies away by itself
				rolling = FlightModel.approach(rolling, 0, brake * DT);
				lean = resting = real;
				if (rolling == 0 && Math.abs(speed) < 0.15) {
					coasting = false;
					lean = resting = Math.IEEEremainder(real, 4 * QUARTER);
				}
			} else if (rolling != 0 || Math.abs(resting - lean) > 1e-6) {
				// to the place of rest without swinging past it; a torn wing may keep the aircraft from coming quite there
				double off = resting - real;
				if (Math.abs(off) < 0.03 + 0.004 * settling && Math.abs(speed) < 0.2 + 0.01 * settling) {
					rolling = 0;
					lean = resting = Math.IEEEremainder(resting, 4 * QUARTER);
					if (Math.abs(lean) < 0.01) lean = resting = 0;
				} else {
					double wish = FlightModel.clamp(6 * off - 0.73 * speed, -fastest, fastest);
					rolling = FlightModel.approach(rolling, wish, (wish * rolling < 0 || Math.abs(wish) < Math.abs(rolling) ? 2 * brake : soft) * DT);
					lean = real;
					settling++;
				}
			}
		}
		if (roll != 0 || coasting || rolling == 0) settling = 0;
		rollKey = roll != 0 && swing == 0;

		// an aircraft that leans to one side turns to that side; on its edge or on its back it flies straight on
		double leaned = bank(aim, turned(head, aim, lean)), far = Math.abs(leaned);
		if (flat && !pull && swing == 0 && lean != 0 && far < 1.4) {
			double share = FlightModel.clamp((1.4 - far) / 0.25, 0, 1) * (1 - 0.7 * Math.min(1, Math.abs(rolling) / fastest));
			carry(turned(aim, SKY, -Math.copySign(share * TURN * FlightModel.G * Math.tan(Math.min(far, 1.15)) / Math.max(30, f.airspeed) * DT, leaned)));
		}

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
					if (!toLevel) resting += step;
				}
			}
		} else if (!flat && lean != 0 && roll == 0) {
			// straight up or down there is no horizon: the picture turns to the aircraft
			double step = FlightModel.clamp(lean, -Math.toRadians(5), Math.toRadians(5));
			head = turned(head, aim, step);
			lean -= step;
			if (!toLevel) resting -= step;
		} else if (roll == 0 && Math.abs(Math.IEEEremainder(resting, 4 * QUARTER)) < 0.12) {
			resting = Math.rint(resting / (4 * QUARTER)) * 4 * QUARTER;
		}

		// turning with the mouse: lean into the turn
		double[] beside = cross(path, square(head, path));
		double into = pull || lean != 0 || roll != 0 ? 0 : FlightModel.clamp(2.4 * dot(aim, beside), -1.2, 1.2);
		up = turned(head, aim, lean + into);
	}

	/** Short touches of the roll keys in turns: the first two only put the bank right, but who goes on to and fro is waving. Then every touch is a swing of the wings, and afterwards they are level again. */
	private void rock(double roll, boolean may) {
		if (roll == 0) {
			if (held > 0) touched = held;
			held = 0;
			if (++idle > 8 && swing == 0) lastKey = swings = 0;
			return;
		}
		if (roll == -lastKey && idle <= (swing == 0 ? 8 : 12)) {
			swings = (held > 0 ? held : touched) > 9 ? 0 : swings + 1;
			held = 0;
			if (swing != 0) more = Math.min(4, more + 1);
			else if (swings > 1 && may) {
				swing = roll;
				more = 1;
			}
		}
		lastKey = roll;
		idle = 0;
		// whoever holds the key wants to roll
		if (++held > 13 && more == 0) swing = 0;
	}

	/** How often the roll keys have taken turns by now. */
	public int swings() {
		return mode == Mode.BY_HAND ? swings : 0;
	}

	/** The way ahead without its height; from straight up over the belly, from straight down towards the roof. */
	private static double[] level(FlightModel f, double[] way) {
		if (Math.abs(way[1]) < 0.94) return unit(new double[] {way[0], 0, way[2]});
		double[] roof = f.axis(1);
		double k = way[1] > 0 ? -1 : 1;
		return unit(new double[] {roof[0] * k, 0, roof[2] * k});
	}

	/**
	 * Where a roll comes to rest: where the key was let go, or at the quarter that is quite near. After a whole turn also a late hand meant upright.
	 *
	 * @param back the aircraft leaned to one side and the key for the other one was pressed: that was meant to level the wings
	 */
	private static double rest(double stop, boolean right, boolean round, boolean back) {
		double upright = Math.rint(stop / (4 * QUARTER)) * 4 * QUARTER, late = right ? stop - upright : upright - stop;
		if (round && late > -0.55 && late < 0.9) return upright;
		double quarter = Math.rint(stop / QUARTER) * QUARTER, beyond = right ? stop - quarter : quarter - stop;
		if (quarter == upright) return Math.abs(beyond) < (back ? 0.33 : 0.09) ? upright : stop;
		return beyond < 0.12 && beyond > -0.24 ? quarter : stop;
	}

	/** Whether the aircraft and the view are back in the range of normal flight. */
	public boolean ordinary(FlightModel f) {
		return mode == Mode.BY_HAND && rear == 0 && !pulling && !falling && !caught && swing == 0 && lastKey == 0 && lean == 0 && rolling == 0 && Math.abs(aim[1]) < 0.53 && Math.abs(bank(aim, head)) < 0.03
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
		double left = whole - done, fastest = f.frame.handRoll;
		rolling = Math.min(FlightModel.approach(rolling, fastest, f.frame.handSpool * DT), Math.sqrt(2 * 7 * Math.max(0, left)) + 0.05);
		done = Math.min(whole, done + rolling * DT);
		double[] line = unit(plus(ahead, SKY, 0.035)), wing = cross(line, square(SKY, line)), roof = cross(wing, line);
		double turn = 2 * Math.PI * done / whole, v = Math.max(30, f.airspeed), r = BARREL / fastest, g = BARREL / f.frame.stuntGain;
		double[] wish = plus(plus(new double[] {line[0] * v, line[1] * v, line[2] * v}, wing, side() * (r * (1 - Math.cos(turn)) + g * Math.sin(turn))), roof, r * Math.sin(turn) + g * Math.cos(turn));
		aim = unit(left > 0 ? wish : line);
		up = square(turned(roof, line, side() * (angle + done)), aim);
		c.rolling = left > 0 ? side() * rolling : 0;
		c.throttle = hold(f, f.frame.figureSpeed + 1);
		if (left <= 0 && Math.abs(bank(path, f.axis(1))) < Math.toRadians(6) && ++calm > 3 || ticks > 160) over(f);
	}

	private void loop(FlightModel f, FlightModel.Controls c) {
		double now = Math.atan2(path[1], dot(path, ahead));
		angle += FlightModel.wrap(now - angle);
		double v = f.airspeed, half = Math.PI / 2;
		// tighter and slower on the way down, so that a loop ends above the place where it began
		double lead = FlightModel.clamp(v / (angle < Math.PI ? 58 : 42) / f.frame.stuntGain, 0.25, LEAD);
		c.throttle = angle < 1.9 ? 1 : angle < 5.6 ? hold(f, f.frame.figureSpeed - 6) : hold(f, f.frame.figureSpeed + 3);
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
		c.throttle = path[1] < -0.3 ? 0.1 : hold(f, f.frame.figureSpeed);
		c.brake = f.airspeed > f.frame.figureSpeed + 5 && path[1] < 0;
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

	// ---- a clean turn, for aircraft that need no limits in normal flight either ------------------------------------------------

	/** How far the aim may run ahead, and how much of a small error to the side is turned into bank; the rudders do the rest. */
	private static final double AHEAD = Math.toRadians(38), LEAN = 1.2;
	/** Seconds by which the end of a turn is seen coming, because the pull does not stop at once. */
	private static final double FORESIGHT = 0.24;

	/** Fills in the controls so that the path bends towards a direction, on the level way round, with the bank and the pull of a clean turn. */
	public static void turn(FlightModel f, FlightModel.Controls c, double[] wish) {
		double[] path = f.path(), side = Math.abs(path[1]) > 0.985 ? square(f.axis(0), path) : unit(cross(path, SKY)), top = cross(side, path);
		double v = Math.max(20, f.airspeed), climb = Math.asin(FlightModel.clamp(path[1], -1, 1)), flat = Math.cos(climb);
		double[] ahead = unit(new double[] {path[0], 0, path[2]});
		double right = Math.hypot(wish[0], wish[2]) < 0.06 ? 0 : flat * Math.atan2(dot(wish, side), wish[0] * ahead[0] + wish[2] * ahead[2]), up = Math.asin(FlightModel.clamp(wish[1], -1, 1)) - climb;

		// the path goes on bending for a moment
		double weight = FlightModel.G * flat;
		double[] pull = f.axis(1);
		right -= FORESIGHT * f.loadFactor * FlightModel.G * dot(pull, side) / v;
		up -= FORESIGHT * (f.loadFactor * FlightModel.G * dot(pull, top) - weight) / v;

		// what the turn needs to the side and upwards, as much of it as the wing can give beyond the weight
		double gain = f.frame.stuntGain, sideways = LEAN * v * right, upwards = gain * v * FlightModel.clamp(up, -AHEAD, AHEAD), wing = FlightModel.G * Math.max(1.05, Math.min(f.frame.stuntLoad, f.mostLoad()));
		double a = sideways * sideways + upwards * upwards, b = weight * upwards, over = weight * weight - wing * wing;
		double share = a < 1e-6 ? 1 : Math.min(1, (-b + Math.sqrt(Math.max(0, b * b - a * over))) / a), bank = Math.atan2(share * sideways, weight + share * upwards);
		// for something below, the nose is pushed; only if it lies to the side as well does the aircraft roll past the upright wing
		if (weight + share * upwards < 0) bank = FlightModel.clamp(bank, -2.1, 2.1) * FlightModel.clamp(-2 * Math.abs(sideways) / upwards, 0, 1);

		double m = Math.max(1e-9, Math.hypot(right, up)), lead = Math.min(m, AHEAD);
		double[] way = unit(plus(plus(new double[] {path[0] * Math.cos(lead), path[1] * Math.cos(lead), path[2] * Math.cos(lead)}, side, Math.sin(lead) * right / m), top, Math.sin(lead) * up / m));
		double[] roof = square(plus(new double[] {top[0] * Math.cos(bank), top[1] * Math.cos(bank), top[2] * Math.cos(bank)}, side, Math.sin(bank)), way);
		c.free = true;
		c.hold = c.rear = false;
		c.rolling = 0;
		aim(c, way);
		c.upX = roof[0];
		c.upY = roof[1];
		c.upZ = roof[2];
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
		c.hold = c.rear = false;
		c.rolling = c.calm = 0;
		if (mode == Mode.BY_HAND) {
			hand(f, c, roll, pull);
			c.rolling = rolling;
			// a quick roll winds the path a little around its line
			if (Math.abs(rolling) > 1) aim(c, unit(plus(aim, up, BARREL * rolling * rolling / (f.frame.keyRoll * f.frame.keyRoll * f.frame.stuntGain * Math.max(30, f.airspeed)))));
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

	/**
	 * The same for an aircraft that is steered normally and may go as low as it likes: only when the land is straight ahead, and nothing but
	 * pulling up at once can help.
	 *
	 * @return whether this object leads it back to level flight now
	 */
	public boolean rescue(FlightModel f, Ground ground) {
		boolean danger = false;
		for (double t = 0.2; t < 3.6 && !danger; t += 0.2) {
			double height = ground.height(f.x + f.vx * t, f.z + f.vz * t);
			danger = height != FlightModel.Terrain.NONE && f.y + f.vy * t < height + 3;
		}
		if (!danger) return false;
		double margin = 2.5 + 0.06 * Math.max(0, -f.vy), best = Double.NEGATIVE_INFINITY;
		int way = 0;
		for (int i = 0; i < 2; i++) {
			double clear = clearance(f, i == 1 ? 0.75 : 0.1, false, ground);
			if (clear > margin) return false;
			if (clear > best) {
				best = clear;
				way = i;
			}
		}
		level(f, way == 1 ? 0.75 : 0.1);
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
			for (double[] p : f.frame.corners) {
				double x = f.x + right[0] * p[0] + roof[0] * p[1] - nose[0] * p[2], y = f.y + right[1] * p[0] + roof[1] * p[1] - nose[1] * p[2], z = f.z + right[2] * p[0] + roof[2] * p[1] - nose[2] * p[2];
				double height = ground.height(x, z);
				least = Math.min(least, y - (height == FlightModel.Terrain.NONE ? unknown : height));
			}
			if (least < 0) break;
		}
		return least;
	}
}
