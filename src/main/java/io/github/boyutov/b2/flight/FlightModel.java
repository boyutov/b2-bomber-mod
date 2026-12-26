package io.github.boyutov.b2.flight;

import static io.github.boyutov.b2.flight.Vectors.*;

/**
 * Flight physics of the aircraft: a rigid body with lift, drag, thrust, sprung landing gear and a fly-by-wire
 * controller that turns "fly where I look" into bank, pitch and yaw rates.
 *
 * <p>The class knows nothing about Minecraft, so it can be tested on its own. Units are metres (blocks), seconds and
 * radians. Body axes: +X right wing, +Y up, -Z nose. The position is the centre of gravity.
 *
 * <p>Speeds are scaled to the size of a Minecraft world: about a quarter of the real aircraft's.
 */
public final class FlightModel {
	public static final double G = 9.81;
	/** Height of the centre of gravity above the wheels' contact plane. */
	public static final double CG_HEIGHT = 2.9;

	// ---- aerodynamics -------------------------------------------------------------------------------------------
	/** Lift acceleration = LIFT * V^2 * CL. */
	private static final double LIFT = 0.01384;
	private static final double CL0 = 0.14;
	private static final double CL_ALPHA = 4.0;
	private static final double ALPHA_STALL = Math.toRadians(14.5);
	private static final double ALPHA_LIMIT = Math.toRadians(12.5);
	private static final double CD0 = 0.041;
	private static final double CD_INDUCED = 0.06;
	private static final double CD_GEAR = 0.030;
	private static final double CD_BAY = 0.012;
	private static final double CD_AIRBRAKE = 0.15;
	private static final double SIDE_FORCE = 0.0045;
	private static final double THRUST = 5.2;
	private static final double THRUST_ZERO_SPEED = 112.0;
	private static final double REFERENCE_SPEED = 45.0;

	// ---- aerobatics: a real bomber could not do this, so its wing, engines and rudders get stronger while it does ------
	private static final double STUNT_LIFT = 0.5, STUNT_THRUST = 6.5, STUNT_SIDE = 5.0;
	private static final double STUNT_LOAD = 4.4, STUNT_PUSH = -2.2;
	/** How fast the flying path turns to the aim: rate = gain * angle. */
	public static final double STUNT_GAIN = 2.4;
	/** Fastest roll, rad/s. */
	public static final double STUNT_ROLL = 2.5;
	/** The extra thrust fades away between these heights, so that a vertical climb ends by itself. */
	private static final double STUNT_CEILING = 620, STUNT_HEIGHT = 400;

	/** Speed in level flight at which the wing stalls, m/s. */
	public static final double STALL_SPEED = 25.0;
	/** Speed at which the nose can be raised for take-off, m/s. */
	public static final double ROTATE_SPEED = 30.0;
	/** Comfortable approach speed, m/s. */
	public static final double APPROACH_SPEED = 34.0;

	// ---- inertia per unit of mass (radius of gyration squared) ---------------------------------------------------
	private static final double INERTIA_PITCH = 22.0;
	private static final double INERTIA_YAW = 80.0;
	private static final double INERTIA_ROLL = 62.0;

	/** Wheels: x, y, z in body axes from the point on the ground under the centre of gravity; share of stiffness. */
	private static final double[][] WHEELS = {{0, 0, -8.64, 11}, {6.12, 0, 0.76, 36}, {-6.12, 0, 0.76, 36}};
	private static final double STROKE = 0.55;

	/** Points of the airframe that must not touch anything. */
	public static final double[][] HULL = {
			{0, 3.05, -10.1}, {0, 1.75, -5.0}, {0, 1.65, -1.0}, {0, 2.0, 3.5}, {0, 3.1, 10.8},
			{26.0, 3.15, 8.2}, {-26.0, 3.15, 8.2}, {17.5, 3.0, 4.2}, {-17.5, 3.0, 4.2},
			{9.5, 2.55, 0.5}, {-9.5, 2.55, 0.5}, {4.0, 4.6, 0.0}, {-4.0, 4.6, 0.0}, {0, 5.1, -4.0}
	};

	/** What the model needs to know about the world. */
	public interface Terrain {
		double NONE = Double.NEGATIVE_INFINITY;

		/** Height of the highest solid surface in the column between {@code yTop} and {@code yTop - depth}, or NONE. */
		double surface(double x, double yTop, double z, double depth);

		/** Whether the point is inside something solid. */
		boolean solid(double x, double y, double z);
	}

	/** Pilot input for one tick. */
	public static final class Controls {
		/** Direction to fly to in the world; ignored when {@link #hold} is set. */
		public double aimX, aimY, aimZ = 1;
		/** Level the wings and hold the altitude instead of following the aim. */
		public boolean hold;
		/** -1 left .. 1 right, overrides the heading of the aim. */
		public double roll;
		/** 0..1 */
		public double throttle;
		public boolean brake;
		public boolean gearDown = true;
		public boolean bayOpen;
		/** No pilot and no power: glide. */
		public boolean unmanned;
		/** Aerobatics: the flying path follows the aim and the roof points to "up", without any limits. */
		public boolean free;
		public double upX, upY = 1, upZ;
		/** Speed at which "up" is turning about the aim, rad/s, positive to the right. */
		public double rolling;
	}

	// ---- what is different in other aircraft; these are the values of the bomber -----------------------------------
	/** Points that must not touch anything. */
	public double[][] hull = HULL;
	/** Speed up to which the engines have extra thrust in aerobatics, and speed above which the air brakes a dive, m/s. */
	public double boostSpeed = 60, diveSpeed = 66;

	// ---- state --------------------------------------------------------------------------------------------------
	public double x, y, z;
	public double vx, vy, vz;
	public double qx, qy, qz, qw = 1;
	/** Body rates: +wx nose up, +wy nose left, +wz right wing up. */
	public double wx, wy, wz;
	/** Thrust that the engines give right now, 0..1; follows the throttle with a delay. */
	public double power;
	public double gear = 1;
	public double bay;
	public double airbrake;
	/** 0 in normal flight, 1 in aerobatics. */
	public double stunt;

	// ---- damage, set from outside ---------------------------------------------------------------------------------
	public double engineLeft = 1, engineRight = 1;
	public double wingLeft = 1, wingRight = 1;
	/** 1 = full control, 0 = none: the aircraft spirals down. */
	public double authority = 1;
	public int spinDirection = 1;
	public boolean gearBroken;

	// ---- results --------------------------------------------------------------------------------------------------
	public double airspeed, alpha, beta, loadFactor = 1;
	public boolean onGround, stalled;
	public int wheelsOnGround;
	/** Largest speed against the wheels / the airframe during the last tick, m/s. */
	public double wheelImpact, hullImpact;
	/** Index in {@link #hull} of the point that was hit hardest, or -1. */
	public int hullPoint = -1;
	/** Deflections for the animation, -1..1. */
	public double stickPitch, stickRoll, stickYaw;
	public double steering;
	public double wheelSpeed;
	private double holdAltitude = Double.NaN;
	private double loadNow = 1, spoilers, spinTime;

	private final double[] tmp = new double[3];
	private double fx, fy, fz, tx, ty, tz;

	/** Advances the simulation by one Minecraft tick. */
	public void tick(Controls c, Terrain terrain) {
		wheelImpact = 0;
		hullImpact = 0;
		hullPoint = -1;
		int steps = 6;
		double dt = 0.05 / steps;
		double target = c.unmanned ? 0 : c.throttle;
		power += clamp(target - power, -0.022, 0.016);
		gear = approach(gear, c.gearDown ? 1 : 0, 1 / 90.0);
		bay = approach(bay, c.bayOpen ? 1 : 0, 1 / 32.0);
		airbrake = approach(airbrake, c.brake ? 1 : 0, 1 / 14.0);
		stunt = approach(stunt, c.free ? 1 : 0, 1 / 10.0);
		if (!c.hold) holdAltitude = Double.NaN;
		else if (Double.isNaN(holdAltitude)) holdAltitude = y;
		for (int i = 0; i < steps; i++) step(dt, c, terrain);
	}

	private void step(double dt, Controls c, Terrain terrain) {
		// air data in body axes
		toBody(vx, vy, vz);
		double bx = tmp[0], by = tmp[1], bz = tmp[2];
		double v = Math.sqrt(vx * vx + vy * vy + vz * vz);
		double forward = -bz;
		airspeed = v;
		alpha = v < 1 ? 0 : Math.atan2(-by, Math.max(forward, 0.01));
		beta = v < 1 ? 0 : Math.atan2(bx, Math.max(forward, 0.01));
		stalled = v > 4 && alpha > ALPHA_STALL;

		// lift and drag; each wing carries its half, so damage to one side rolls the aircraft
		double q = LIFT * v * v * (forward < 0 ? 0.3 : 1);
		double cl = liftCoefficient(alpha);
		double wings = 0.5 * (wingLeft + wingRight) * (authority <= 0 ? 0.62 : 1);
		double cd = CD0 + CD_INDUCED * cl * cl + CD_GEAR * gear + CD_BAY * bay + CD_AIRBRAKE * airbrake;
		double over = Math.abs(alpha) - ALPHA_STALL;
		if (over > 0) cd += 1.5 * Math.sin(over) * Math.sin(over) + 0.25 * over;
		cd += (2 - wingLeft - wingRight) * 0.03;
		double lift = q * cl * wings * (1 + STUNT_LIFT * stunt);
		// ground effect softens the landing
		double height = y - CG_HEIGHT - groundBelow(terrain);
		if (height < 12) {
			lift *= 1 + 0.05 * (1 - height / 12);
			cd *= 0.88 + 0.12 * Math.max(0, height) / 12;
		}
		// throttle closed just above the ground: spoilers settle the aircraft on the runway instead of letting it float
		boolean flare = gear > 0.95 && c.throttle < 0.04 && height < 3.2 && vy < 0.6 && !c.unmanned;
		spoilers = approach(spoilers, flare ? 1 : 0, dt * 0.7);
		lift *= 1 - 0.34 * spoilers;

		double ca = Math.cos(alpha), sa = Math.sin(alpha);
		double thrust = THRUST * power * Math.max(0, 1 - Math.max(0, forward) / THRUST_ZERO_SPEED);
		if (stunt > 0) thrust += STUNT_THRUST * stunt * power * clamp((boostSpeed - forward) / 15, 0, 1) * clamp((STUNT_CEILING - y) / (STUNT_CEILING - STUNT_HEIGHT), 0, 1);
		double thrustLeft = thrust * 0.5 * engineLeft, thrustRight = thrust * 0.5 * engineRight;
		double ax = -SIDE_FORCE * (1 + STUNT_SIDE * stunt) * v * v * beta;
		double ay = lift * ca;
		double az = -lift * sa - thrustLeft - thrustRight;
		toWorld(ax, ay, az);
		fx = tmp[0];
		fy = tmp[1] - G;
		fz = tmp[2];
		loadNow = lift / G;
		loadFactor += (loadNow - loadFactor) * Math.min(1, dt * 8);
		if (v > 0.01) {
			double d = q * cd / v;
			// a vertical dive must not outrun the world
			if (stunt > 0) d += stunt * Math.max(0, v - diveSpeed) * 0.6 / v;
			fx -= vx * d;
			fy -= vy * d;
			fz -= vz * d;
		}

		// contacts add forces and torques
		tx = ty = tz = 0;
		contacts(c, terrain, dt);

		if (c.free && authority > 0) aerobatics(c, dt, q, ax, thrustLeft, thrustRight);
		else control(c, dt, q, thrustLeft, thrustRight, height);

		vx += fx * dt;
		vy += fy * dt;
		vz += fz * dt;
		x += vx * dt;
		y += vy * dt;
		z += vz * dt;
		wx += tx / INERTIA_PITCH * dt;
		wy += ty / INERTIA_YAW * dt;
		wz += tz / INERTIA_ROLL * dt;
		rotate(wx * dt, wy * dt, wz * dt);
	}

	// ---- controller ------------------------------------------------------------------------------------------------

	private void control(Controls c, double dt, double q, double thrustLeft, double thrustRight, double height) {
		double pitch = pitch(), roll = roll(), heading = heading();
		double v = Math.max(airspeed, 8);
		double grip = clamp(airspeed * airspeed / (REFERENCE_SPEED * REFERENCE_SPEED), 0, 1.25);
		double rollRate, pitchRate, yawRate;

		if (authority <= 0) {
			// nobody is in control: roll towards the torn wing and spiral down
			spinTime += dt;
			double wantedRoll = Math.toRadians(54 + 14 * Math.sin(spinTime * 1.7)) * spinDirection;
			double wantedPitch = Math.toRadians(-23 + 9 * Math.sin(spinTime * 1.1));
			rollRate = clamp(1.1 * (wantedRoll - roll), Math.toRadians(-38), Math.toRadians(38));
			pitchRate = clamp(1.2 * (wantedPitch - pitch), Math.toRadians(-13), Math.toRadians(16));
			yawRate = Math.toRadians(24) * spinDirection * Math.cos(roll);
			pitchRate += Math.toRadians(24) * Math.abs(Math.sin(roll));
			apply(rollRate, pitchRate, yawRate, dt, Math.max(0.5, grip), 0.9);
			stickRoll = spinDirection * 0.7;
			stickPitch = -0.3;
			stickYaw = 0;
			return;
		}

		double climb = airspeed < 3 ? pitch : Math.asin(clamp(vy / airspeed, -1, 1));
		double aimPitch, bank;
		double low = clamp(height / 12, 0, 1);
		double slow = clamp((airspeed - STALL_SPEED) / 9, 0, 1);
		// near the ground the bank is limited so that the wing tips, 26 m from the middle, stay clear of it
		double clear = Math.asin(clamp((Math.max(0, height + Math.min(0, vy) * 1.2) + 0.7) / 29, 0.05, 0.8));
		double maxBank = Math.min(clear, Math.toRadians(12 + 40 * (0.25 + 0.75 * slow)));
		double steer;
		if (c.hold || c.unmanned) {
			aimPitch = c.unmanned ? Math.toRadians(-4) : clamp(0.012 * (holdAltitude - y), -0.14, 0.14);
			bank = 0;
			steer = 0;
		} else {
			double h = Math.sqrt(c.aimX * c.aimX + c.aimZ * c.aimZ);
			aimPitch = clamp(Math.atan2(c.aimY, Math.max(h, 1e-6)), Math.toRadians(-32), Math.toRadians(26));
			double error = h < 1e-4 ? 0 : wrap(Math.atan2(-c.aimX, c.aimZ) - heading);
			bank = clamp(2.4 * error, -maxBank, maxBank);
			steer = clamp(1.3 * error + 1.5 * wy, -1, 1);
			if (c.roll != 0) {
				bank = c.roll * (maxBank + Math.toRadians(6) * low);
				steer = c.roll;
			}
		}

		// the flying path follows the aim: wanted climb rate -> wanted lift -> wanted angle of attack below the stall
		double cosRoll = Math.max(0.5, Math.cos(roll));
		double bend = clamp(1.1 * (aimPitch - climb), -0.16, 0.20);
		double load = clamp((Math.cos(climb) + v * bend / G) / cosRoll, -0.3, 2.3);
		double wing = Math.max(0.05, q * 0.5 * (wingLeft + wingRight) / G);
		double wantedAlpha = clamp((load / wing - CL0) / CL_ALPHA, Math.toRadians(-6), ALPHA_LIMIT);
		double wanted = 2.4 * (wantedAlpha - alpha) + G / v * (loadNow - Math.cos(climb) * Math.cos(roll));
		wanted = clamp(wanted, Math.toRadians(-14), Math.toRadians(15));
		boolean rolling = wheelsOnGround > 0;
		if (rolling) wanted = airspeed < ROTATE_SPEED * 0.8 || aimPitch < 0.035 ? 0 : clamp(1.6 * (Math.toRadians(11) - pitch), 0, 0.16);
		boolean scraping = Math.abs(roll) > clear + 0.02;
		double bankRate = clamp((scraping ? 3.4 : 1.5) * (bank - roll), Math.toRadians(scraping ? -46 : -30), Math.toRadians(scraping ? 46 : 30));
		double turn = wheelsOnGround > 1 ? 0 : G * Math.tan(clamp(roll, -1.2, 1.2)) / v;
		turn += 0.9 * beta * Math.min(1, grip * 2);

		double cp = Math.cos(pitch), sp = Math.sin(pitch), cr = Math.cos(roll), sr = Math.sin(roll);
		rollRate = bankRate - turn * sp;
		pitchRate = wanted;
		yawRate = turn * cp * cr;
		if (stalled) pitchRate = Math.min(pitchRate, Math.toRadians(-7));

		// damage: a dead engine drags the nose, a torn wing drops
		yawRate += (thrustLeft - thrustRight) * 0.05;
		rollRate += (wingLeft - wingRight) * 0.45;
		double wobble = (1 - authority) * 0.5;
		rollRate = rollRate * (1 - wobble);
		pitchRate = pitchRate * (1 - wobble);

		if (wheelsOnGround > 1) {
			rollRate = -wz;
			if (wanted <= 0) pitchRate = wx;
			yawRate = -wy;
		}
		apply(rollRate, pitchRate, yawRate, dt, wheelsOnGround > 0 && wanted > 0 ? grip * 2.6 : grip, 1);

		double limit = Math.toRadians(58) / (1 + airspeed * airspeed / 60);
		steering += (clamp(steer, -1, 1) * limit - steering) * Math.min(1, dt * 5);
		stickRoll = approach(stickRoll, clamp((rollRate + wz) * 1.6 + bankRate * 0.6, -1, 1), dt * 3.5);
		stickPitch = approach(stickPitch, clamp((pitchRate - wx) * 2.2 + wanted * 1.8, -1, 1), dt * 3.5);
		stickYaw = approach(stickYaw, clamp(yawRate * 1.5, -1, 1), dt * 3);
	}

	/** Aerobatics: any attitude is allowed. Wing and rudders bend the path to the aim, the ailerons turn the roof to "up". */
	private void aerobatics(Controls c, double dt, double q, double sideNow, double thrustLeft, double thrustRight) {
		double v = Math.max(airspeed, 8);
		double[] right = axis(0), roof = axis(1), path = path(), aim = {c.aimX, c.aimY, c.aimZ}, up = {c.upX, c.upY, c.upZ};

		// acceleration across the path: towards the aim, and against gravity
		double[] across = plus(aim, path, -dot(aim, path));
		double turn = Math.min(STUNT_GAIN * angle(aim, path), 1.5) * v / Math.max(length(across), 1e-6);
		double[] pull = {across[0] * turn - G * path[0] * path[1], across[1] * turn + G * (1 - path[1] * path[1]), across[2] * turn - G * path[2] * path[1]};

		// the wing pulls towards the roof, the rudders push sideways
		double[] lift = square(roof, path), side = cross(path, lift);
		double load = clamp(dot(pull, lift) / G, STUNT_PUSH, STUNT_LOAD), push = clamp(dot(pull, side) / G, -1.15, 1.15);
		double wing = Math.max(0.05, q * (1 + STUNT_LIFT * stunt) * 0.5 * (wingLeft + wingRight) / G);
		double wantedAlpha = clamp((load / wing - CL0) / CL_ALPHA, Math.toRadians(-11), ALPHA_LIMIT);
		double wantedBeta = clamp(-push * G / (SIDE_FORCE * (1 + STUNT_SIDE * stunt) * v * v), Math.toRadians(-11), Math.toRadians(11));

		// roll until the roof points where it should
		double cos = dot(up, roof), sin = dot(up, right), rolling = -wz, off = cos * cos + sin * sin < 0.01 ? 0 : Math.atan2(sin, cos);
		// upside down both ways are equally long: go on in the direction that was begun
		if (Math.abs(off) > 2.4 && off * rolling < 0 && Math.abs(rolling) > 0.25) off = -off;
		double rollRate = clamp(4.2 * off + c.rolling, -STUNT_ROLL, STUNT_ROLL);
		// the nose has to follow the path that bends under it; a roll about the nose turns one angle into the other
		double pitchRate = clamp(4 * (wantedAlpha - alpha) + G * (loadNow - lift[1]) / v + rolling * beta, -1.5, 1.7);
		double yawRate = clamp(4.5 * (beta - wantedBeta) + (sideNow - G * side[1]) / v + rolling * alpha, -1, 1);

		// damage as in normal flight
		yawRate += (thrustLeft - thrustRight) * 0.03;
		rollRate += (wingLeft - wingRight) * 0.45;
		double grip = clamp(0.4 + 0.6 * airspeed * airspeed / (REFERENCE_SPEED * REFERENCE_SPEED), 0.4, 1) * authority;
		wz += clamp((-rollRate - wz) * 8, -7.5, 7.5) * grip * dt;
		wx += clamp((pitchRate - wx) * 7, -5, 5) * grip * dt;
		wy += clamp((-yawRate - wy) * 8, -4.5, 4.5) * grip * dt;

		steering -= steering * Math.min(1, dt * 5);
		stickRoll = approach(stickRoll, clamp((rollRate + wz) * 0.9 + rollRate * 0.35, -1, 1), dt * 6);
		stickPitch = approach(stickPitch, clamp((pitchRate - wx) * 1.2 + wantedAlpha * 3.2, -1, 1), dt * 6);
		stickYaw = approach(stickYaw, clamp(yawRate * 1.2 - wantedBeta * 2, -1, 1), dt * 5);
	}

	/** Moves the body rates towards the wanted roll (right), pitch (up) and yaw (right) rates. */
	private void apply(double roll, double pitch, double yaw, double dt, double grip, double scale) {
		double a = Math.min(1, 0.04 + grip) * scale;
		wz += clamp((-roll - wz) * 2.6, -1.1, 1.1) * a * dt;
		wx += clamp((pitch - wx) * 3.0, -0.85, 0.85) * a * dt;
		wy += clamp((-yaw - wy) * 2.4, -0.7, 0.7) * a * dt;
	}

	// ---- ground ------------------------------------------------------------------------------------------------------

	private void contacts(Controls c, Terrain terrain, double dt) {
		wheelsOnGround = 0;
		wheelSpeed = 0;
		boolean legs = gear > 0.95 && !gearBroken;
		if (legs) {
			for (int i = 0; i < 3; i++) {
				double[] w = WHEELS[i];
				toWorld(w[0], w[1] - CG_HEIGHT, w[2]);
				double rx = tmp[0], ry = tmp[1], rz = tmp[2];
				double px = x + rx, py = y + ry, pz = z + rz;
				double ground = terrain.surface(px, py + 1.3, pz, 1.3);
				if (ground == Terrain.NONE) continue;
				double depth = ground - py;
				if (depth <= 0) continue;
				velocityAt(rx, ry, rz);
				double cvx = tmp[0], cvy = tmp[1], cvz = tmp[2];
				wheelsOnGround++;
				wheelImpact = Math.max(wheelImpact, -cvy * (i == 0 ? 0.6 : 1));
				// a spring that gives back little energy
				double k = w[3];
				double n = k * Math.min(depth, STROKE) - cvy * k * (cvy > 0 ? 0.30 : 0.12);
				if (depth > STROKE) {
					// past its stroke the leg stops the fall; a step in the ground lifts this corner without throwing the aircraft up
					double lift = (depth - STROKE) * 0.2;
					if (i == 0) {
						y += lift * 0.08;
						rotate(lift / 9.4, 0, 0);
					} else {
						y += lift * 0.5;
						rotate(0, 0, (w[0] > 0 ? 0.5 : -0.5) * lift / 6.12);
					}
					if (cvy < 0) n += -cvy * 9;
				}
				n = clamp(n, 0, depth > STROKE && cvy > -1.5 ? 26 : 95);

				// wheel direction on the ground
				double angle = heading() + (i == 0 ? steering : 0);
				double dx = -Math.sin(angle), dz = Math.cos(angle);
				double along = cvx * dx + cvz * dz, side = -cvx * dz + cvz * dx;
				wheelSpeed = along;
				double braking = (c.brake || c.unmanned ? 0.42 : 0.012 + (c.throttle < 0.02 && Math.abs(along) < 3 ? 0.10 : 0)) * n;
				double fa = -clamp(along * 6 * n / G, -braking, braking);
				double fs = -clamp(side * 7 * n / G, -0.75 * n, 0.75 * n);
				addForce(rx, ry, rz, dx * fa - dz * fs, n, dz * fa + dx * fs);
			}
		}
		for (int i = 0; i < hull.length; i++) {
			double[] h = hull[i];
			toWorld(h[0], h[1] - CG_HEIGHT, h[2]);
			double rx = tmp[0], ry = tmp[1], rz = tmp[2];
			double px = x + rx, py = y + ry, pz = z + rz;
			if (!terrain.solid(px, py, pz)) continue;
			velocityAt(rx, ry, rz);
			double cvx = tmp[0], cvy = tmp[1], cvz = tmp[2];
			double speed = Math.sqrt(cvx * cvx + cvy * cvy + cvz * cvz);
			double top = terrain.surface(px, py + 1.6, pz, 1.7);
			boolean wall = top == Terrain.NONE || top - py > 1.5;
			double hit = wall ? speed : Math.max(-cvy, 0.12 * speed);
			if (hit > hullImpact) { hullImpact = hit; hullPoint = i; }
			if (wall) {
				// a wall: stop and slide back
				vx *= 1 - Math.min(1, dt * 14);
				vz *= 1 - Math.min(1, dt * 14);
				addForce(rx, ry, rz, -cvx * 1.5, 3, -cvz * 1.5);
			} else {
				double n = clamp(60 * (top - py) - cvy * 6, 0, 70);
				double f = Math.min(0.55 * n, speed * 3) / Math.max(speed, 0.1);
				addForce(rx, ry, rz, -cvx * f, n, -cvz * f);
			}
		}
		onGround = wheelsOnGround > 0 || hullPoint >= 0;
	}

	private void addForce(double rx, double ry, double rz, double ax, double ay, double az) {
		fx += ax;
		fy += ay;
		fz += az;
		toBody(ry * az - rz * ay, rz * ax - rx * az, rx * ay - ry * ax);
		tx += tmp[0];
		ty += tmp[1];
		tz += tmp[2];
	}

	/** Velocity in the world of a point of the body, given its offset from the centre of gravity in world axes. */
	private void velocityAt(double rx, double ry, double rz) {
		toWorld(wx, wy, wz);
		double ox = tmp[0], oy = tmp[1], oz = tmp[2];
		tmp[0] = vx + oy * rz - oz * ry;
		tmp[1] = vy + oz * rx - ox * rz;
		tmp[2] = vz + ox * ry - oy * rx;
	}

	private double groundBelow(Terrain terrain) {
		double g = terrain.surface(x, y, z, 18);
		return g == Terrain.NONE ? y - 1000 : g;
	}

	private static double liftCoefficient(double a) {
		double s = ALPHA_STALL;
		if (a > s) {
			double peak = CL0 + CL_ALPHA * s;
			double t = clamp((a - s) / Math.toRadians(9), 0, 1);
			return peak * (1 - 0.42 * t) * Math.max(0, Math.cos((a - s) * 1.2));
		}
		if (a < -s) return -(CL_ALPHA * s - CL0) * 0.7 * Math.max(0, Math.cos(-s - a));
		return CL0 + CL_ALPHA * a;
	}

	// ---- attitude -------------------------------------------------------------------------------------------------------

	/** Sets the attitude: Minecraft yaw, pitch (nose up positive) and bank (right wing down positive), radians. */
	public void setAttitude(double yaw, double pitch, double bank) {
		double a = (Math.PI - yaw) / 2, b = pitch / 2, c = -bank / 2;
		double ay = Math.sin(a), aw = Math.cos(a), bx = Math.sin(b), bw = Math.cos(b), cz = Math.sin(c), cw = Math.cos(c);
		// (ay j + aw)(bx i + bw)(cz k + cw)
		double x1 = aw * bx, y1 = ay * bw, z1 = -ay * bx, w1 = aw * bw;
		qx = x1 * cw + y1 * cz;
		qy = y1 * cw - x1 * cz;
		qz = z1 * cw + w1 * cz;
		qw = w1 * cw - z1 * cz;
	}

	/** Minecraft yaw of the nose, radians. */
	public double heading() {
		double fxw = -2 * (qx * qz + qw * qy), fzw = -(1 - 2 * (qx * qx + qy * qy));
		if (Math.abs(fxw) + Math.abs(fzw) < 1e-6) return 0;
		return Math.atan2(-fxw, fzw);
	}

	/** Nose above the horizon, radians. */
	public double pitch() {
		return Math.asin(clamp(-2 * (qy * qz - qw * qx), -1, 1));
	}

	/** Right wing below the horizon, radians. */
	public double roll() {
		double rightY = 2 * (qx * qy + qw * qz), upY = 1 - 2 * (qx * qx + qz * qz);
		return Math.atan2(-rightY, upY);
	}

	private void rotate(double ax, double ay, double az) {
		double hx = ax / 2, hy = ay / 2, hz = az / 2;
		double nx = qx + qw * hx + qy * hz - qz * hy;
		double ny = qy + qw * hy + qz * hx - qx * hz;
		double nz = qz + qw * hz + qx * hy - qy * hx;
		double nw = qw - qx * hx - qy * hy - qz * hz;
		double l = 1 / Math.sqrt(nx * nx + ny * ny + nz * nz + nw * nw);
		qx = nx * l;
		qy = ny * l;
		qz = nz * l;
		qw = nw * l;
	}

	private void toWorld(double ax, double ay, double az) {
		double x2 = 2 * (qy * az - qz * ay), y2 = 2 * (qz * ax - qx * az), z2 = 2 * (qx * ay - qy * ax);
		tmp[0] = ax + qw * x2 + qy * z2 - qz * y2;
		tmp[1] = ay + qw * y2 + qz * x2 - qx * z2;
		tmp[2] = az + qw * z2 + qx * y2 - qy * x2;
	}

	private void toBody(double ax, double ay, double az) {
		double x2 = 2 * (-qy * az + qz * ay), y2 = 2 * (-qz * ax + qx * az), z2 = 2 * (-qx * ay + qy * ax);
		tmp[0] = ax + qw * x2 - qy * z2 + qz * y2;
		tmp[1] = ay + qw * y2 - qz * x2 + qx * z2;
		tmp[2] = az + qw * z2 - qx * y2 + qy * x2;
	}

	public void stop() {
		vx = vy = vz = wx = wy = wz = 0;
	}

	/** Direction of an axis of the airframe in the world: 0 right wing, 1 roof, 2 nose. */
	public double[] axis(int which) {
		toWorld(which == 0 ? 1 : 0, which == 1 ? 1 : 0, which == 2 ? -1 : 0);
		return new double[] {tmp[0], tmp[1], tmp[2]};
	}

	/** Direction of the flight; almost standing still, the nose counts instead. */
	public double[] path() {
		double[] v = {vx, vy, vz};
		double k = clamp((length(v) - 8) / 10, 0, 1);
		return k == 0 ? axis(2) : unit(plus(unit(v), axis(2), (1 - k) / k));
	}

	/** Takes over the state of another aircraft, to try out what would happen to it. */
	public void copy(FlightModel o) {
		hull = o.hull;
		boostSpeed = o.boostSpeed;
		diveSpeed = o.diveSpeed;
		x = o.x;
		y = o.y;
		z = o.z;
		vx = o.vx;
		vy = o.vy;
		vz = o.vz;
		qx = o.qx;
		qy = o.qy;
		qz = o.qz;
		qw = o.qw;
		wx = o.wx;
		wy = o.wy;
		wz = o.wz;
		power = o.power;
		gear = o.gear;
		bay = o.bay;
		airbrake = o.airbrake;
		stunt = o.stunt;
		engineLeft = o.engineLeft;
		engineRight = o.engineRight;
		wingLeft = o.wingLeft;
		wingRight = o.wingRight;
		authority = o.authority;
		gearBroken = o.gearBroken;
		airspeed = o.airspeed;
		loadFactor = o.loadFactor;
		loadNow = o.loadNow;
		alpha = o.alpha;
		beta = o.beta;
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : Math.min(v, hi);
	}

	static double approach(double v, double target, double step) {
		return v < target ? Math.min(v + step, target) : Math.max(v - step, target);
	}

	static double wrap(double a) {
		a %= 2 * Math.PI;
		if (a > Math.PI) a -= 2 * Math.PI;
		if (a < -Math.PI) a += 2 * Math.PI;
		return a;
	}
}
