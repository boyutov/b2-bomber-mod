package io.github.boyutov.b2.flight;

/**
 * What makes one aircraft fly differently from another. Units and axes as in {@link FlightModel}; forces are given per unit of mass.
 * A new one starts with the values of the bomber.
 */
public final class Airframe {
	// ---- shape
	/** Points that must not touch anything. */
	public double[][] hull = {
			{0, 3.05, -10.1}, {0, 1.75, -5.0}, {0, 1.65, -1.0}, {0, 2.0, 3.5}, {0, 3.1, 10.8},
			{26.0, 3.15, 8.2}, {-26.0, 3.15, 8.2}, {17.5, 3.0, 4.2}, {-17.5, 3.0, 4.2},
			{9.5, 2.55, 0.5}, {-9.5, 2.55, 0.5}, {4.0, 4.6, 0.0}, {-4.0, 4.6, 0.0}, {0, 5.1, -4.0}
	};
	/** Nose wheel, right and left main wheels: x, y, z from the point on the ground under the centre of gravity; share of stiffness. */
	public double[][] wheels = {{0, 0, -8.64, 11}, {6.12, 0, 0.76, 36}, {-6.12, 0, 0.76, 36}};
	/** Nose, tail, wing tips and belly from the centre of gravity, to look ahead with. */
	public double[][] corners = {{0, 0, -10}, {0, 0, 11}, {26, 0, 8}, {-26, 0, 8}, {0, -2, 0}};
	/** Distance of the wing tips from the middle, and their height above the wheels' contact plane beyond what the legs give way. */
	public double tip = 29, tipHeight = 0.7;
	/** Inertia per unit of mass (radius of gyration squared). */
	public double inertiaPitch = 22, inertiaYaw = 80, inertiaRoll = 62;
	/** Ticks that the legs need, and grip of the brakes. */
	public double gearTicks = 90, brakes = 0.42;

	// ---- forces
	/** Lift acceleration = lift * V^2 * CL, with CL = cl0 + 4 * angle of attack up to the stall. */
	public double lift = 0.01384, cl0 = 0.14, alphaStall = Math.toRadians(14.5), alphaLimit = Math.toRadians(12.5);
	public double drag = 0.041, dragOfLift = 0.06;
	/** Drag of the brake parachute that opens on the runway, 0 without one. */
	public double chute;
	/** Thrust at rest, the speed at which nothing is left of it, and how quickly the engines answer. */
	public double thrust = 5.2, thrustEnds = 112, spool = 1;
	/** Speed at which the wing stalls in level flight, at which the nose can be raised for take-off, for the approach, and the one to which the aircraft comes back by itself, m/s. */
	public double stall = 25, rotate = 30, approach = 34, cruise = 46;

	// ---- normal flight: what the controller allows itself
	/** Bank when slow and what is added when fast, how eagerly it is taken up, and how fast at most, radians and seconds. */
	public double bankSlow = Math.toRadians(12), bankFast = Math.toRadians(40), bankGain = 2.4, rollGain = 1.5, rollRate = Math.toRadians(30);
	public double climbMost = Math.toRadians(26), diveMost = Math.toRadians(32);
	/** How fast the path bends up or down, and the load that this may cost. */
	public double bendGain = 1.1, bendDown = 0.16, bendUp = 0.20, loadLeast = -0.3, loadMost = 2.3;
	public double pitchDown = Math.toRadians(14), pitchUp = Math.toRadians(15);
	/** Steepest nose while the wheels roll. */
	public double noseUp = Math.toRadians(11);
	/** Angular acceleration compared with the bomber. */
	public double quick = 1;
	/** Looking up further than this begins aerobatics, and the load of a turn that shakes a rocket off. */
	public double steep = Math.toRadians(40), hardTurn = 1.3;

	// ---- aerobatics: a real bomber could not do this, so its wing, engines and rudders get stronger while it does
	public double stuntLift = 0.5, stuntThrust = 6.5, stuntSide = 5;
	public double stuntLoad = 4.4, stuntPush = -2.2;
	/** How fast the flying path turns to the aim: rate = gain * angle, up to a limit. */
	public double stuntGain = 2.4, stuntTurn = 1.5;
	/** Fastest roll, the one of a figure that flies by itself, and how quickly it gets going, rad/s. */
	public double stuntRoll = 2.5, handRoll = 2.3, handSpool = 9;
	/** The roll keys are gentler: their fastest roll, the time for which a key has to be held until it is reached, and how quickly the aircraft comes to rest again, rad/s, s, rad/s2. */
	public double keyRoll = 1.7, keyTime = 1.1, keyStop = 12;
	/** Speed up to which the engines have extra thrust in aerobatics, and speed above which the air brakes a dive, m/s. */
	public double boostSpeed = 60, diveSpeed = 66;
	/** Speed at which figures look best, and the most that is kept while flying them by hand. */
	public double figureSpeed = 47, handSpeed = 63;

	/** The nozzles turn: the nose may stand across the flying path without falling out of the sky, and goes where it should at any speed. */
	public boolean vectored;
	/** How quickly the lift is lost beyond the stall. */
	public double fade = 1.2;

	/** Bank, climb and turn as hard as they like in normal flight too. */
	public boolean nimble() {
		return quick > 1;
	}

	public static final Airframe BOMBER = new Airframe();
	/** The interceptor of the missions: fast, but it turns no tighter than its prey. */
	public static final Airframe INTERCEPTOR = new Airframe();
	/** The fighters of the players: the BK-52, and the Su-57 with its turning nozzles. */
	public static final Airframe FIGHTER = new Airframe(), SUKHOI = new Airframe();

	private static final double[][] SMALL = {
			{0, 2.6, -11}, {0, 1.8, -2}, {0, 1.8, 3}, {0, 2.0, 9.8}, {7.35, 2.66, 5.5}, {-7.35, 2.66, 5.5}, {2.8, 5.6, 8}, {-2.8, 5.6, 8}, {0, 4.3, -6}
	};

	static {
		INTERCEPTOR.hull = SMALL;
		INTERCEPTOR.boostSpeed = 99;
		INTERCEPTOR.diveSpeed = 97;

		fighter(FIGHTER);

		Airframe s = SUKHOI;
		fighter(s);
		s.hull = new double[][] {
				{0, 2.13, -11.4}, {0, 1.68, -7.0}, {1.35, 1.32, -1.7}, {-1.35, 1.32, -1.7}, {1.45, 1.66, 6.2}, {-1.45, 1.66, 6.2}, {0, 2.3, 8.5}, {7.05, 2.3, 3.5}, {-7.05, 2.3, 3.5}, {3.35, 4.6, 5.4}, {-3.35, 4.6, 5.4}, {4.9, 2.28, 7.0}, {-4.9, 2.28, 7.0}, {0, 3.6, -6.9}
		};
		s.wheels = new double[][] {{0, 0, -5.25, 30}, {2.66, 0, 0.7, 90}, {-2.66, 0, 0.7, 90}};
		s.corners = new double[][] {{0, 0, -11.5}, {0, 0, 8.6}, {7.1, 0, 3.6}, {-7.1, 0, 3.6}, {0, 1.8, 5.4}, {0, -1.6, -1.7}};
		s.tip = 8.1;
		s.tipHeight = 1.3;
		s.lift = 0.0066;
		s.alphaStall = Math.toRadians(30);
		s.alphaLimit = Math.toRadians(26);
		s.drag = 0.036;
		s.dragOfLift = 0.068;
		s.thrust = 14.6;
		s.thrustEnds = 130;
		s.spool = 2.2;
		s.stall = 28;
		s.rotate = 38;
		s.approach = 40;
		s.rollRate = Math.toRadians(185);
		s.rollGain = 3.8;
		s.bendGain = 2.4;
		s.bendDown = 0.6;
		s.bendUp = 1;
		s.loadMost = 7.5;
		s.quick = 7;
		s.stuntLoad = 8.6;
		s.stuntGain = 3.4;
		s.stuntTurn = 2.5;
		s.stuntThrust = 3.4;
		s.stuntRoll = 4.6;
		s.handRoll = 4.1;
		s.handSpool = 18;
		s.keyRoll = 2.9;
		s.keyTime = 0.9;
		s.vectored = true;
		s.fade = 1.65;
	}

	/** What both fighters of the players have in common. */
	private static void fighter(Airframe f) {
		f.hull = SMALL;
		f.wheels = new double[][] {{0, 0, -6.4, 30}, {1.93, 0, 1.6, 90}, {-1.93, 0, 1.6, 90}};
		f.corners = new double[][] {{0, 0, -11}, {0, 0, 10}, {7.4, 0, 5}, {-7.4, 0, 5}, {0, 2.7, 8}, {0, -1.2, 0}};
		f.tip = 8.4;
		f.tipHeight = 1.6;
		f.inertiaPitch = 24;
		f.inertiaYaw = 28;
		f.inertiaRoll = 6;
		f.gearTicks = 50;
		f.brakes = 0.72;
		f.chute = 0.8;
		f.lift = 0.0062;
		f.cl0 = 0.10;
		f.alphaStall = Math.toRadians(24);
		f.alphaLimit = Math.toRadians(21);
		f.drag = 0.040;
		f.dragOfLift = 0.072;
		f.thrust = 13;
		f.thrustEnds = 125;
		f.spool = 1.8;
		f.stall = 31;
		f.rotate = 40;
		f.approach = 43;
		f.cruise = 72;
		f.bankSlow = Math.toRadians(25);
		f.bankFast = Math.toRadians(54);
		f.bankGain = 3.2;
		f.rollGain = 3.6;
		f.rollRate = Math.toRadians(170);
		f.climbMost = Math.toRadians(60);
		f.diveMost = Math.toRadians(70);
		f.bendGain = 2.2;
		f.bendDown = 0.55;
		f.bendUp = 0.9;
		f.loadLeast = -1.2;
		f.loadMost = 6.5;
		f.pitchDown = Math.toRadians(45);
		f.pitchUp = Math.toRadians(65);
		f.quick = 6;
		f.steep = Math.toRadians(62);
		f.hardTurn = 3.6;
		f.stuntLift = 0.25;
		f.stuntThrust = 2.5;
		f.stuntLoad = 7.5;
		f.stuntPush = -3;
		f.stuntGain = 3.2;
		f.stuntTurn = 2.2;
		f.stuntRoll = 4.4;
		f.handRoll = 3.9;
		f.handSpool = 17;
		f.keyRoll = 2.7;
		f.keyTime = 0.95;
		f.keyStop = 22;
		f.boostSpeed = 104;
		f.diveSpeed = 112;
		f.figureSpeed = 74;
		f.handSpeed = 98;
	}
}
