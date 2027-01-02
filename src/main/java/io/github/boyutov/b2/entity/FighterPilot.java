package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.Aerobatics.Figure;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.world.Land;
import io.github.boyutov.b2.world.Watch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Flies an interceptor: waits on the runway or circles over the base, takes off, hunts one aircraft, goes back for new rockets and lands.
 * Fast and stubborn, but it turns wider than its prey and has only a few rockets.
 */
final class FighterPilot {
	enum Duty {WAIT, ROLL, CLIMB, PATROL, HUNT, LAND, LEAVE}

	/** Speed at which it leaves the runway, and its best speed, m/s. */
	private static final double TAKE_OFF = 46, FAST = 88, HOMEWARD = 80;
	/** Radius and height of the circles over the base. */
	private static final double CIRCLE = 175, HIGH = 105;
	/** Ticks between two rockets at the same aircraft, whoever fires them, for the three difficulties. */
	private static final int[] PAUSE = {460, 410, 250};
	/** How far the aim runs ahead of the flying path. */
	private static final double LEAD = 0.36;
	/** Height at which it flies away for good, above the base, and height of the nose above the path shortly before the landing, radians. */
	private static final double OVER = 260, NOSE = 0.13;
	/** Ticks for turning round at the end of the runway, and between two attempts to land. */
	private static final int TURN = 90, AGAIN = 20 * 60;

	final FlightModel.Controls controls = new FlightModel.Controls();
	Duty duty = Duty.WAIT;
	private final FighterEntity me;
	private final Aerobatics stunts = new Aerobatics();
	/** Direction of the runway and way out. */
	private Vec3 line = new Vec3(0, 0, 1), away = line;
	/** Middle of the base, or null for one without a home. */
	private Vec3 post;
	/** What it does as soon as it has left the runway. */
	private Duty after = Duty.CLIMB;
	private int ticks, delay = -1, reload = 70, alarm, reaction, breaking, weaving, burst, lonely;
	private double side = 1, lift;
	private boolean rolls;
	/** It has fired everything and wants all of its rockets back before it fights again. */
	private boolean spent;
	private B2Entity prey;
	/** Game time from which the cannon may fire again, and from which it may try to land again. */
	private long rested, patient;
	/** The way down to the runway, which part of it this is (0 in the air, 1 on the wheels, 2 turning round) and what is left of that, blocks. */
	private Approach way;
	private int part;
	private double left, bank;
	/** Nobody needs it any more, and it flies off into this direction as soon as it can. */
	private Vec3 farewell;

	FighterPilot(FighterEntity me) {
		this.me = me;
	}

	/** What it is doing, in as few words as possible: 0 on the ground, 1 in the air, 2 after somebody; -1 when it is not needed any more. */
	int task() {
		return switch (duty) {
			case WAIT, ROLL -> 0;
			case CLIMB, HUNT -> 2;
			case PATROL -> 1;
			case LAND -> part == 0 ? 1 : 0;
			case LEAVE -> -1;
		};
	}

	/** It was about to take off. */
	boolean eager() {
		return duty == Duty.ROLL || starting();
	}

	void exhaust(boolean spent) {
		this.spent = spent;
	}

	/** Shoots at nobody for a while. */
	void spare(int ticks) {
		reload = Math.max(reload, ticks);
		rested = Math.max(rested, me.level().getGameTime() + ticks);
		burst = 0;
	}

	private void begin(Duty next) {
		duty = next;
		ticks = 0;
	}

	void park(float yaw, Vec3 base) {
		line = direction(yaw);
		post = base;
		delay = -1;
		lift = 0;
		after = Duty.CLIMB;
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
		if (duty != Duty.PATROL && !breaksOff()) return;
		reload = Math.max(reload, 70);
		lonely = 0;
		begin(Duty.HUNT);
	}

	/** Breaks off and flies back to its base, to wait there for the next one. */
	void goBack() {
		if (duty != Duty.ROLL && duty != Duty.CLIMB && duty != Duty.HUNT) return;
		if (post == null) leave(path());
		else if (duty == Duty.ROLL) after = Duty.PATROL;
		else begin(Duty.PATROL);
	}

	/** Flies away and does not come back. */
	void leave(Vec3 towards) {
		if (duty == Duty.LEAVE || duty == Duty.WAIT || duty == Duty.LAND && !breaksOff()) return;
		away = new Vec3(towards.x, 0, towards.z).normalize();
		// first into the air, then away
		if (duty == Duty.ROLL) after = Duty.LEAVE;
		else begin(Duty.LEAVE);
	}

	/** Its base does not need it any more: away for good, from the runway too. */
	void dismiss(Vec3 towards) {
		farewell = towards;
		leave(towards);
	}

	/** Comes down to a place on the runway, against the direction in which it is going to take off again. */
	void land(ServerLevel level, Vec3 spot, float yaw, Vec3 base) {
		if (duty != Duty.PATROL || level.getGameTime() < patient) return;
		patient = level.getGameTime() + AGAIN;
		way = Approach.find(level, me.position(), path(), spot, direction(yaw));
		if (way == null) return;
		line = direction(yaw);
		post = base;
		part = 0;
		left = way.length;
		bank = me.flight.roll();
		begin(Duty.LAND);
	}

	/** About to land, but still high enough for something else. */
	private boolean breaksOff() {
		return duty == Duty.LAND && part == 0 && left > 170;
	}

	/** Rolling out behind its brake parachute. */
	boolean braking() {
		return duty == Duty.LAND && part == 1 && left > 9;
	}

	/** Has something to fight with, and a whole runway if it needs one. */
	boolean ready() {
		return me.rockets() > 0 && !spent && (duty == Duty.PATROL || breaksOff() || duty == Duty.WAIT && delay < 0 && whole(me.position(), line));
	}

	boolean spent() {
		return spent || me.rockets() == 0;
	}

	/** One more rocket and one more burst of decoys from the stores of the base. */
	void supply(int full) {
		me.setAmmo(Math.min(full, me.rockets() + 1), me.decoys() + 1);
		if (me.rockets() >= full) spent = false;
	}

	boolean hunting() {
		return duty == Duty.ROLL || duty == Duty.CLIMB || duty == Duty.HUNT;
	}

	/** On the runway and on the way down to it the fighter follows a line instead of the laws of physics. */
	boolean onRails() {
		return duty == Duty.WAIT || duty == Duty.ROLL || duty == Duty.LAND;
	}

	boolean gearDown() {
		return duty == Duty.WAIT || duty == Duty.ROLL && lift < 0.5 || duty == Duty.LAND && (part > 0 || left < 380);
	}

	void think(ServerLevel level) {
		ticks++;
		controls.free = true;
		controls.brake = controls.gearDown = false;
		if (stunts.active()) {
			stunts.guard(me.flight, me.terrain);
			stunts.tick(me.flight, controls, 0, false);
			if (stunts.active()) return;
		}
		switch (duty) {
			case WAIT -> {
				me.flight.stop();
				me.flight.onGround = true;
				me.flight.power = 0;
				if (delay >= 0 && delay-- == 0 && whole(me.position(), line)) begin(Duty.ROLL);
				if (farewell != null) goodbye(level);
			}
			case ROLL -> roll(level);
			case CLIMB -> {
				steer(level, line.add(0, 0.34, 0), FAST);
				if (ticks > 60) begin(Duty.HUNT);
			}
			case PATROL -> circle(level);
			case HUNT -> hunt(level);
			case LAND -> comeDown(level);
			case LEAVE -> {
				double over = me.getY() - (post == null ? level.getSeaLevel() : post.y);
				steer(level, away.add(0, Mth.clamp((OVER - over) * 0.01, -0.05, 0.16), 0), FAST);
				// it does not vanish before everybody's eyes
				if (ticks > 160 && ticks % 10 == 0 && !Watch.watched(level, me.position(), 300)) me.discard();
			}
		}
	}

	// ---- take-off -------------------------------------------------------------------------------------------------------

	/** Nobody starts or lands over a bomb crater. */
	boolean whole(Vec3 from, Vec3 line) {
		for (int d = 0; d < 116; d += 2) if (hole(from, line, d)) return false;
		return true;
	}

	private boolean hole(Vec3 from, Vec3 line, double ahead) {
		double x = from.x + line.x * ahead, z = from.z + line.z * ahead;
		return LevelTerrain.loaded(me.level(), Mth.floor(x), Mth.floor(z)) && me.terrain.surface(x, from.y + 0.6, z, 1.6) == FlightModel.Terrain.NONE;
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
		if (f.onGround && hole(me.position(), line, 9)) {
			me.explode(level);
			return;
		}
		if (lift >= 1) begin(after);
	}

	/** The last one off the runway. If that is not whole any more, it stays until nobody is near. */
	private void goodbye(ServerLevel level) {
		away = new Vec3(farewell.x, 0, farewell.z).normalize();
		after = Duty.LEAVE;
		if (delay < 0) delay = 40;
		if (ticks > 20 * 60 && ticks % 20 == 0 && level.getNearestPlayer(me, 700) == null) me.discard();
	}

	// ---- landing ----------------------------------------------------------------------------------------------------------

	/** Round and down, along the runway to the place where it stands, and the nose back to where it came from. */
	private void comeDown(ServerLevel level) {
		FlightModel f = me.flight;
		switch (part) {
			case 0 -> {
				if (breaksOff() && me.pursuer(level) != null) {
					begin(Duty.PATROL);
					return;
				}
				double speed = way.speed(left);
				left = Math.max(0, left - speed / 20);
				Vec3 ahead = way.direction(left);
				double nose = Math.asin(ahead.y) + NOSE * Mth.clamp((way.length - left) / 90, 0, 1);
				bank += Mth.clamp(way.bank(left) - bank, -0.07, 0.07);
				f.power = Mth.approach((float) f.power, 0.35F, 0.02F);
				f.loadFactor = 1 / Math.cos(bank);
				put(way.at(left), ahead, speed, nose, bank);
				f.onGround = left == 0;
				if (left > 0) return;
				part = 1;
				left = Approach.RUN;
				ticks = 0;
			}
			case 1 -> {
				double speed = Math.max(1.5, Approach.SLOW * Math.sqrt(left / Approach.RUN));
				left = Math.max(0, left - speed / 20);
				Vec3 ahead = line.scale(-1);
				f.power = Mth.approach((float) f.power, 0.08F, 0.03F);
				f.loadFactor = 1;
				put(way.spot.add(line.scale(left)), ahead, speed, NOSE * Mth.clamp(1 - ticks / 30.0, 0, 1), 0);
				if (hole(me.position(), ahead, 9)) {
					me.explode(level);
					return;
				}
				if (left > 0) return;
				part = 2;
				ticks = 0;
			}
			default -> {
				double k = Math.min(1, (double) ticks / TURN), yaw = Math.atan2(line.x, -line.z);
				f.stop();
				f.onGround = true;
				f.setAttitude(yaw + Math.PI * k * k * (3 - 2 * k), 0, 0);
				if (k == 1) me.park(way.spot, (float) Math.toDegrees(yaw + Math.PI), post);
			}
		}
	}

	/** Puts the aircraft to a place of a way that is laid out for it. */
	private void put(Vec3 at, Vec3 direction, double speed, double nose, double bank) {
		FlightModel f = me.flight;
		f.x = at.x;
		f.y = at.y + B2Entity.CG;
		f.z = at.z;
		f.vx = direction.x * speed;
		f.vy = direction.y * speed;
		f.vz = direction.z * speed;
		f.airspeed = speed;
		f.setAttitude(Math.atan2(-direction.x, direction.z), nose, bank);
	}

	// ---- in the air -------------------------------------------------------------------------------------------------------

	private void circle(ServerLevel level) {
		Vec3 out = me.position().subtract(post);
		double distance = Math.max(1, out.horizontalDistance()), off = Mth.clamp((CIRCLE - distance) / 110, -1.2, 1.2), rise = Mth.clamp((post.y + HIGH - me.getY()) * 0.015, -0.3, 0.3);
		RocketEntity danger = me.pursuer(level);
		if (danger != null) evade(level, danger, level.getRandom());
		else if (distance > CIRCLE + 150) steer(level, new Vec3(-out.x / distance, rise, -out.z / distance), HOMEWARD);
		else steer(level, new Vec3((-out.z * side + out.x * off) / distance, rise, (out.x * side + out.z * off) / distance), 57);
	}

	private void hunt(ServerLevel level) {
		RandomSource random = level.getRandom();
		if (prey == null || ticks % 10 == 0 || prey.isRemoved()) prey = nearest(level);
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
			if (++lonely > 120) goBack();
			return;
		}
		lonely = 0;
		if (Story.watching(level)) {
			// nobody shoots at somebody who watches a scene, nor in the moment in which he takes the stick again
			reload = Math.max(reload, 50);
			rested = Math.max(rested, level.getGameTime() + 50);
			burst = 0;
		}
		if (me.rockets() == 0 && reload == 0) {
			spent = true;
			goBack();
			return;
		}
		Vec3 to = prey.toWorld(0, 3, 0).subtract(me.toWorld(0, 3, 0));
		double distance = to.length(), hisSpeed = prey.velocity().length();
		boolean armed = prey.maxRounds() > 0;
		if (armed) strafe(level, to, distance, random);
		if (armed && behindMe(to, distance)) {
			weave(level, distance, random);
			return;
		}
		weaving = 0;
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
			me.shoot(null, prey, null);
			prey.huntedAt = level.getGameTime();
			reload = 110 + random.nextInt(120);
		}
	}

	/** Another fighter sits behind and takes aim. */
	private boolean behindMe(Vec3 to, double distance) {
		Vec3 back = to.reverse();
		return distance < 230 && angle(nose(), to) > Math.toRadians(100) && angle(prey.toWorld(0, 0, -1).subtract(prey.toWorld(0, 0, 0)), back) < Math.toRadians(24);
	}

	/** Never straight on for long, so that he cannot keep the cannon on it. */
	private void weave(ServerLevel level, double distance, RandomSource random) {
		if (--weaving <= 0) {
			weaving = 26 + random.nextInt(30 - 8 * me.skill);
			side = -side;
			away = path().yRot((float) Math.toRadians((62 + random.nextInt(40)) * side)).multiply(1, 0, 1).normalize().add(0, random.nextDouble() * 0.8 - 0.35, 0);
			if (distance < 130 && random.nextInt(7) <= me.skill) me.throwDecoys();
			Figure figure = side > 0 ? Figure.ROLL_LEFT : Figure.ROLL_RIGHT;
			if (distance < 110 && random.nextInt(6) <= me.skill && Aerobatics.fits(me.flight, figure, me.terrain)) {
				stunts.fly(me.flight, figure);
				stunts.tick(me.flight, controls, 0, false);
				return;
			}
		}
		steer(level, away, FAST);
	}

	/** A short burst of the cannon when the other fighter crosses the nose. */
	private void strafe(ServerLevel level, Vec3 to, double distance, RandomSource random) {
		if (burst > 0) {
			if (--burst % 2 != 0) return;
			Vec3 lead = Cannon.lead(me.muzzle(1), me.velocity(), prey.toWorld(0, 2.6, 0), prey.velocity());
			if (lead == null || angle(nose(), lead) > Math.toRadians(8)) return;
			// it aims at the middle and misses by a few blocks
			double miss = (7.5 - 1.5 * me.skill) / Math.max(40, distance);
			Cannon.fire(level, me, null, me.muzzle(1), lead.add(random.nextGaussian() * miss, random.nextGaussian() * miss, random.nextGaussian() * miss).normalize());
			return;
		}
		if (distance > 170 || level.getGameTime() < rested || me.has(B2Entity.DYING)) return;
		Vec3 lead = Cannon.lead(me.muzzle(1), me.velocity(), prey.toWorld(0, 2.6, 0), prey.velocity());
		if (lead == null || angle(nose(), lead) > Math.toRadians(5) || !me.sees(prey)) return;
		burst = 24;
		rested = level.getGameTime() + 120 + random.nextInt(140) - 40 * me.skill;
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

	/** Somebody to fight with is in the air. */
	boolean sees(ServerLevel level) {
		B2Entity a = nearest(level);
		return a != null && a.distanceToSqr(me) < 700 * 700;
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

	/** Bends the path towards a direction, the level way round and never upside down, with the bank of a clean turn, and keeps a speed. */
	private void steer(ServerLevel level, Vec3 wish, double speed) {
		FlightModel f = me.flight;
		wish = wish.normalize();
		// not into each other
		for (FighterEntity other : Land.aloft(level, FighterEntity.class, me.getBoundingBox().inflate(46), o -> o != me)) {
			Vec3 gap = me.position().subtract(other.position());
			double d = Math.max(1, gap.length());
			if (d < 50) wish = wish.add(gap.scale((1 - d / 50) * 1.1 / d));
		}
		Vec3 path = path(), to = overTheGround(level, wish.normalize(), path);
		double flat = Math.max(0.05, path.horizontalDistance()), turn = Math.atan2(path.x * to.z - path.z * to.x, path.x * to.x + path.z * to.z);
		// straight back both ways are equally long
		if (Math.abs(turn) > 2.6) turn = side;
		double across = Mth.clamp(turn * flat, -LEAD, LEAD), rise = Mth.clamp(Math.asin(Mth.clamp(to.y, -1, 1)) - Math.asin(Mth.clamp(path.y, -1, 1)), -LEAD, LEAD), m = Math.max(1e-6, Math.hypot(across, rise)), lead = Math.min(m, LEAD);
		Vec3 right = new Vec3(-path.z, 0, path.x).scale(1 / flat), top = new Vec3(0, 1, 0).subtract(path.scale(path.y)).normalize();
		Vec3 way = path.scale(Math.cos(lead)).add(right.scale(across / m * Math.sin(lead))).add(top.scale(rise / m * Math.sin(lead)));
		// as much bank as the turn needs, but what is left of the lift still carries the weight
		double g = 9.81, pull = f.frame.stuntGain * lead * Math.max(20, f.airspeed), load = Math.max(1.05, Math.min(f.frame.stuntLoad, f.mostLoad())), most = 0.97 * g * Math.sqrt(load * load - 1);
		Vec3 roof = right.scale(Mth.clamp(pull * across / m, -most, most)).add(top.scale(Math.max(0.15 * g, g * flat + pull * rise / m)));
		roof = roof.subtract(way.scale(roof.dot(way))).normalize();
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
		for (int i = 0; i <= 10; i++) floor = Math.max(floor, Land.height(level, at.x + motion.x * i * 0.45, at.z + motion.z * i * 0.45));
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

	static Vec3 direction(float yaw) {
		double r = Math.toRadians(yaw);
		return new Vec3(-Math.sin(r), 0, Math.cos(r));
	}
}
