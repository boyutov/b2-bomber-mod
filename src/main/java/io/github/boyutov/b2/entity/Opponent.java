package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.Aerobatics.Figure;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Flies an aircraft without a pilot, so that air combat can be practised alone. Not very clever on purpose. */
final class Opponent {
	private final B2Entity me;
	final FlightModel.Controls controls = new FlightModel.Controls();
	private final Aerobatics stunts = new Aerobatics();
	/** Ticks until it may shoot again; long at first, to give the player time to look around. */
	private int reload = 300;
	private int alarm, reaction = 20, alone;
	private boolean dodges, rolls;
	private double side = 1;

	Opponent(B2Entity me) {
		this.me = me;
		controls.gearDown = false;
	}

	void think(ServerLevel level) {
		RandomSource random = level.getRandom();
		Vec3 at = me.position(), motion = me.velocity(), ahead = new Vec3(motion.x, 0, motion.z).normalize();
		B2Entity foe = null;
		for (B2Entity a : level.getEntitiesOfClass(B2Entity.class, me.getBoundingBox().inflate(420), a -> a != me && a.getFirstPassenger() instanceof Player && !a.has(B2Entity.GROUND) && !a.has(B2Entity.DYING))) {
			if (foe == null || a.distanceToSqr(me) < foe.distanceToSqr(me)) foe = a;
		}
		RocketEntity danger = me.pursuer(level);
		controls.free = controls.brake = false;
		Vec3 wanted;
		if (danger != null) {
			// turn away across the rocket's path, and think of the decoys a moment later
			if (alarm++ == 0) {
				reaction = 16 + random.nextInt(40);
				side = random.nextBoolean() ? 1 : -1;
				dodges = random.nextBoolean();
				rolls = random.nextInt(5) < 2;
			}
			// a barrel roll at the right moment is as good as a turn
			if (rolls && danger.distanceToSqr(me) < 110 * 110) {
				rolls = false;
				perform(random.nextBoolean() ? Figure.ROLL_LEFT : Figure.ROLL_RIGHT);
			}
			Vec3 to = danger.position().subtract(at);
			wanted = dodges ? new Vec3(-to.z * side, 0, to.x * side).normalize() : ahead;
			if (alarm >= reaction && (alarm - reaction) % 45 == 0 && random.nextInt(5) < 3) me.throwDecoys();
		} else {
			alarm = 0;
			Player player = level.getNearestPlayer(me, 600);
			alone = player == null ? alone + 1 : 0;
			if (alone > 1200) me.discard();
			if (foe != null) {
				Vec3 to = foe.position().subtract(at);
				double distance = to.length();
				// too close: pass by and come back
				wanted = distance < 90 ? turned(ahead, 50 * side) : to.normalize();
				if (distance < 90 && random.nextInt(80) == 0) side = -side;
				if (--reload <= 0 && me.mayShoot(foe)) {
					me.shoot(null, foe, null);
					reload = 260 + random.nextInt(220);
				}
				// somebody sits behind: over the top and down on him
				if (distance < 180 && random.nextInt(200) == 0 && foe.mayShoot(me.toWorld(0, 3, 0))) perform(random.nextBoolean() ? Figure.LOOP : Figure.TURN_BACK);
			} else if (player != null && player.distanceToSqr(me) > 150 * 150) {
				wanted = new Vec3(player.getX() - at.x, 0, player.getZ() - at.z).normalize();
			} else {
				wanted = turned(ahead, 14 * side);
			}
		}
		// stay clear of the ground, but do not climb out of reach
		double floor = level.getMinY();
		for (int i = 0; i <= 10; i++) {
			int x = Mth.floor(at.x + motion.x * i * 0.6), z = Mth.floor(at.z + motion.z * i * 0.6);
			if (LevelTerrain.loaded(level, x, z)) floor = Math.max(floor, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
		}
		// a steep turn costs height, a damaged aircraft cannot afford that near the ground
		if (at.y < floor + 42 && motion.y < 3) wanted = ahead;
		double height = Mth.clamp(foe != null ? foe.getY() : floor + 85, floor + 60, floor + 170);
		controls.aimX = wanted.x;
		controls.aimZ = wanted.z;
		controls.aimY = Mth.clamp((height - at.y) * 0.012, -0.25, 0.4);
		// nobody to fight with: a little air show
		if (foe == null && danger == null && random.nextInt(500) == 0) perform(Figure.values()[random.nextInt(Figure.values().length)]);
		// slow aircraft turn tighter
		controls.throttle = motion.length() < 35 ? 1 : wanted.x * ahead.x + wanted.z * ahead.z < 0.6 ? 0.25 : 0.66;
		if (!stunts.active()) return;
		stunts.guard(me.flight, me.terrain);
		stunts.tick(me.flight, controls, 0, false);
	}

	private void perform(Figure figure) {
		if (!stunts.active() && me.hull() > 40 && Aerobatics.fits(me.flight, figure, me.terrain)) stunts.fly(me.flight, figure);
	}

	private static Vec3 turned(Vec3 v, double degrees) {
		return v.yRot((float) Math.toRadians(degrees));
	}
}
