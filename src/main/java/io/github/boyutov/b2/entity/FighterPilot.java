package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.Aerobatics.Figure;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Flies an interceptor: waits on the runway or circles over the base, takes off, hunts one aircraft and goes home. Fast and stubborn, but it turns wider than its prey and has only a few rockets. */
final class FighterPilot {
	enum Duty {WAIT, ROLL, CLIMB, PATROL, HUNT, LEAVE}

	/** Speed at which it leaves the runway, and its best speed, m/s. */
	private static final double TAKE_OFF = 46, FAST = 88;
	/** Radius and height of the circles over the base. */
	private static final double CIRCLE = 175, HIGH = 105;
	/** Ticks between two rockets at the same aircraft, whoever fires them, for the three difficulties. */
	private static final int[] PAUSE = {400, 320, 220};
	/** How far the aim runs ahead of the flying path. */
	private static final double LEAD = 0.36;

	final FlightModel.Controls controls = new FlightModel.Controls();
	Duty duty = Duty.WAIT;
	private final FighterEntity me;
	private final Aerobatics stunts = new Aerobatics();
	/** Direction of the runway, middle of the patrol, way out. */
	private Vec3 line = new Vec3(0, 0, 1), post = Vec3.ZERO, away = line;
	private int ticks, delay = -1, reload = 70, alarm, reaction, breaking, lonely;
	private double side = 1, lift;
	private boolean rolls, recalled;
	private B2Entity prey;

	FighterPilot(FighterEntity me) {
		this.me = me;
	}

	private void begin(Duty next) {
		duty = next;
		ticks = 0;
	}

	void park(float yaw) {
		line = direction(yaw);
		begin(Duty.WAIT);
	}

	void scramble(int after) {
		if (duty == Duty.WAIT && delay < 0) delay = after;
	}

	boolean starting() {
		return delay >= 0;
	}

	void patrol(Vec3 around) {
		post = around;
		side = me.getId() % 2 == 0 ? 1 : -1;
		begin(Duty.PATROL);
	}

	void hunt() {
		if (duty == Duty.PATROL) begin(Duty.HUNT);
	}

	void leave(Vec3 towards) {
		if (duty == Duty.LEAVE || duty == Duty.WAIT) return;
		away = new Vec3(towards.x, 0, towards.z).normalize();
		// first into the air, then away
		if (duty == Duty.ROLL) recalled = true;
		else begin(Duty.LEAVE);
	}

	boolean hunting() {
		return duty == Duty.ROLL || duty == Duty.CLIMB || duty == Duty.HUNT;
	}

	/** On the runway it follows a line instead of the laws of physics. */
	boolean onRails() {
		return duty == Duty.WAIT || duty == Duty.ROLL;
	}

	boolean gearDown() {
		return duty == Duty.WAIT || duty == Duty.ROLL && lift < 0.5;
	}

	void think(ServerLevel level) {
		ticks++;
		controls.free = true;
		controls.brake = controls.gearDown = false;
		switch (duty) {
			case WAIT -> {
				me.flight.stop();
				me.flight.onGround = true;
				me.flight.power = 0;
				if (delay >= 0 && delay-- == 0 && stripIsWhole()) begin(Duty.ROLL);
			}
			case ROLL -> roll(level);
			case CLIMB -> {
				steer(level, line.add(0, 0.34, 0), FAST);
				if (ticks > 60) begin(Duty.HUNT);
			}
			case PATROL -> circle(level);
			case HUNT -> hunt(level);
			case LEAVE -> {
				steer(level, away.add(0, 0.16, 0), FAST);
				if (ticks > 160 && level.getNearestPlayer(me, 300) == null || ticks > 900) me.discard();
			}
		}
	}

	// ---- take-off -------------------------------------------------------------------------------------------------------

	/** Nobody starts over a bomb crater. */
	private boolean stripIsWhole() {
		for (int d = 0; d < 116; d += 2) if (hole(d)) return false;
		return true;
	}

	private boolean hole(double ahead) {
		double x = me.getX() + line.x * ahead, z = me.getZ() + line.z * ahead;
		return LevelTerrain.loaded(me.level(), Mth.floor(x), Mth.floor(z)) && me.terrain.surface(x, me.getY() + 0.6, z, 1.6) == FlightModel.Terrain.NONE;
	}

	/** Down the runway and up in a smooth curve. */
	private void roll(ServerLevel level) {
		FlightModel f = me.flight;
		double speed = Math.min(66, Math.sqrt(f.vx * f.vx + f.vy * f.vy + f.vz * f.vz) + (ticks < 24 ? 0.15 : 0.75));
		f.power = Math.min(1, f.power + 0.04);
		if (speed > TAKE_OFF) lift = Math.min(1, lift + 1 / 34.0);
		double climb = Math.toRadians(15) * lift * lift * (3 - 2 * lift), nose = climb + Math.toRadians(6) * Math.min(1, lift * 2.5);
		f.vx = line.x * speed * Math.cos(climb);
		f.vy = speed * Math.sin(climb);
		f.vz = line.z * speed * Math.cos(climb);
		f.x += f.vx / 20;
		f.y += f.vy / 20;
		f.z += f.vz / 20;
		f.setAttitude(Math.atan2(-line.x, line.z), nose, 0);
		f.onGround = lift == 0;
		f.loadFactor = 1 + 0.5 * Math.sin(Math.PI * lift);
		f.airspeed = speed;
		if (f.onGround && hole(9)) {
			me.explode(level);
			return;
		}
		if (lift >= 1) begin(recalled ? Duty.LEAVE : Duty.CLIMB);
	}

	// ---- in the air -------------------------------------------------------------------------------------------------------

	private void circle(ServerLevel level) {
		Vec3 out = me.position().subtract(post);
		double distance = Math.max(1, out.horizontalDistance()), off = Mth.clamp((CIRCLE - distance) / 110, -1.2, 1.2);
		Vec3 wish = new Vec3((-out.z * side + out.x * off) / distance, Mth.clamp((post.y + HIGH - me.getY()) * 0.015, -0.3, 0.3), (out.x * side + out.z * off) / distance);
		steer(level, wish, 57);
	}

	private void hunt(ServerLevel level) {
		RandomSource random = level.getRandom();
		if (prey == null || ticks % 10 == 0 || prey.isRemoved()) prey = nearest(level);
		if (stunts.active()) {
			stunts.guard(me.flight, me.terrain);
			stunts.tick(me.flight, controls, 0, false);
			if (stunts.active()) return;
		}
		RocketEntity danger = me.pursuer(level);
		if (danger != null) {
			evade(level, danger, random);
			return;
		}
		alarm = 0;
		if (reload > 0) reload--;
		Vec3 path = path();
		if (prey == null) {
			// nobody left to chase
			steer(level, new Vec3(path.x, 0.05, path.z), 60);
			if (++lonely > 120) leave(path);
			return;
		}
		lonely = 0;
		if (me.rockets() == 0 && reload == 0) {
			leave(path);
			return;
		}
		Vec3 to = prey.toWorld(0, 3, 0).subtract(me.toWorld(0, 3, 0));
		double distance = to.length(), hisSpeed = prey.velocity().length();
		if (breaking > 0) {
			// out of the way, then round for the next run
			breaking--;
			steer(level, away, FAST - 6);
			return;
		}
		if (distance < 72) {
			breaking = 34 + random.nextInt(26);
			side = random.nextBoolean() ? 1 : -1;
			away = path.yRot((float) Math.toRadians(58 * side)).add(0, 0.16, 0);
			return;
		}
		if (distance > 260) {
			// to where he will be, a little beside him, so that two of them do not fly in one place
			double ahead = Math.min(5, distance / 95);
			Vec3 right = new Vec3(-to.z, 0, to.x).normalize();
			steer(level, to.add(prey.velocity().scale(ahead)).add(right.scale((me.getId() % 3 - 1) * 40)).add(0, 14, 0), FAST);
			return;
		}
		// each at a distance of its own
		steer(level, to, Mth.clamp(hisSpeed + (distance - 125 - me.getId() % 3 * 32) * 0.3, 46, FAST));
		long quiet = level.getGameTime() - prey.huntedAt;
		if (reload == 0 && distance < 235 && quiet > PAUSE[me.skill] && angle(nose(), to) < Math.toRadians(13) && me.sees(prey)) {
			me.shoot(null, prey);
			prey.huntedAt = level.getGameTime();
			reload = 110 + random.nextInt(120);
		}
	}

	/** Across the path of the rocket, with decoys a moment later. */
	private void evade(ServerLevel level, RocketEntity danger, RandomSource random) {
		if (alarm++ == 0) {
			reaction = 18 + random.nextInt(56 - 16 * me.skill);
			side = random.nextBoolean() ? 1 : -1;
			rolls = random.nextInt(6) <= me.skill;
		}
		if (alarm >= reaction && (alarm - reaction) % 45 == 0 && random.nextInt(4) <= me.skill) me.throwDecoys();
		if (rolls && danger.distanceToSqr(me) < 105 * 105) {
			rolls = false;
			Figure figure = side > 0 ? Figure.ROLL_LEFT : Figure.ROLL_RIGHT;
			if (Aerobatics.fits(me.flight, figure, me.terrain)) {
				stunts.fly(me.flight, figure);
				stunts.tick(me.flight, controls, 0, false);
				return;
			}
		}
		Vec3 to = danger.position().subtract(me.position());
		steer(level, new Vec3(-to.z * side, 0, to.x * side).normalize().add(0, 0.08, 0), FAST);
	}

	private B2Entity nearest(ServerLevel level) {
		B2Entity best = null;
		for (ServerPlayer player : level.players()) {
			if (!(player.getVehicle() instanceof B2Entity a) || !a.isPilot(player) || a.has(B2Entity.GROUND) || a.has(B2Entity.DYING) || !me.foes.test(player)) continue;
			if (best == null || a.distanceToSqr(me) < best.distanceToSqr(me)) best = a;
		}
		return best;
	}

	// ---- steering ------------------------------------------------------------------------------------------------------------

	/** Bends the path towards a direction, with the bank of a clean turn, and keeps a speed. */
	private void steer(ServerLevel level, Vec3 wish, double speed) {
		FlightModel f = me.flight;
		wish = wish.normalize();
		// not into each other
		for (FighterEntity other : level.getEntitiesOfClass(FighterEntity.class, me.getBoundingBox().inflate(46), o -> o != me)) {
			Vec3 gap = me.position().subtract(other.position());
			double d = Math.max(1, gap.length());
			if (d < 50) wish = wish.add(gap.scale((1 - d / 50) * 1.1 / d));
		}
		Vec3 path = path(), way = overTheGround(level, wish.normalize(), path);
		double angle = angle(path, way);
		if (angle > LEAD) {
			// turn round on the level when the way leads straight back
			Vec3 axis = angle > 2.6 ? new Vec3(0, side, 0) : path.cross(way).normalize();
			way = turned(path, axis, LEAD);
			angle = LEAD;
		}
		Vec3 across = way.subtract(path.scale(way.dot(path)));
		double pull = across.lengthSqr() < 1e-8 ? 0 : FlightModel.STUNT_GAIN * angle * Math.max(20, f.airspeed);
		Vec3 roof = (pull == 0 ? Vec3.ZERO : across.normalize().scale(pull)).add(0, 9.81, 0);
		roof = roof.subtract(way.scale(roof.dot(way)));
		if (roof.lengthSqr() < 1e-4) roof = me.toWorld(0, 1, 0).subtract(me.toWorld(0, 0, 0));
		roof = roof.normalize();
		controls.aimX = way.x;
		controls.aimY = way.y;
		controls.aimZ = way.z;
		controls.upX = roof.x;
		controls.upY = roof.y;
		controls.upZ = roof.z;
		controls.rolling = 0;
		controls.throttle = Mth.clamp(0.55 + (speed - f.airspeed) * 0.12, 0.05, 1);
		controls.brake = f.airspeed > speed + 14;
	}

	/** Changes a direction so that it stays clear of the land ahead, and does not lead into the clouds either. */
	private Vec3 overTheGround(ServerLevel level, Vec3 wish, Vec3 path) {
		Vec3 at = me.position(), motion = me.velocity();
		double floor = level.getMinY();
		for (int i = 0; i <= 10; i++) {
			int x = Mth.floor(at.x + motion.x * i * 0.45), z = Mth.floor(at.z + motion.z * i * 0.45);
			if (LevelTerrain.loaded(level, x, z)) floor = Math.max(floor, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
		}
		// coming down too fast: nothing matters now but the way up
		double sink = Math.max(0, -motion.y), room = at.y - floor, flat = wish.horizontalDistance();
		if (sink > 4 && room < 30 + sink * 1.1 + sink * sink / 40) return new Vec3(path.x, 0.45 * Math.max(0.2, path.horizontalDistance()), path.z).normalize();
		if (flat < 0.05) {
			wish = new Vec3(path.x, wish.y, path.z);
			flat = Math.max(0.05, wish.horizontalDistance());
		}
		double least = room < 45 ? 0.08 + (45 - room) * 0.025 : -Math.min(0.42, (room - 45) / 240), most = room > 340 ? -0.05 : 0.9;
		return new Vec3(wish.x, Mth.clamp(wish.y / flat, least, Math.max(least, most)) * flat, wish.z).normalize();
	}

	private Vec3 path() {
		double[] p = me.flight.path();
		return new Vec3(p[0], p[1], p[2]);
	}

	private Vec3 nose() {
		double[] n = me.flight.axis(2);
		return new Vec3(n[0], n[1], n[2]);
	}

	private static double angle(Vec3 a, Vec3 b) {
		return Math.atan2(a.cross(b).length(), a.dot(b));
	}

	/** Turns a vector about an axis that is square to it, or nearly. */
	private static Vec3 turned(Vec3 v, Vec3 axis, double angle) {
		double c = Math.cos(angle), s = Math.sin(angle);
		return v.scale(c).add(axis.cross(v).scale(s)).add(axis.scale(axis.dot(v) * (1 - c)));
	}

	static Vec3 direction(float yaw) {
		double r = Math.toRadians(yaw);
		return new Vec3(-Math.sin(r), 0, Math.cos(r));
	}
}
