package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.ShotPayload;
import io.github.boyutov.b2.net.VoicePayload;
import io.github.boyutov.b2.world.Land;
import io.github.boyutov.b2.world.Mission;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Rounds of the cannon that are in the air. There are too many of them, and they live too short, to be entities: the server only keeps a list. */
public final class Cannon {
	/** Blocks per tick on top of the speed of the aircraft, and ticks until a round is spent. */
	public static final double SPEED = 15;
	public static final int LIFE = 22;
	/** How far the rounds scatter, as a slope. */
	public static final double SCATTER = 0.0035;
	/** Others see the rounds up to here, blocks. */
	private static final double SEEN = 1500;

	private static final class Round {
		final ServerLevel level;
		final B2Entity from;
		final ServerPlayer by;
		final Vec3 step;
		Vec3 at;
		int age;

		Round(ServerLevel level, B2Entity from, ServerPlayer by, Vec3 at, Vec3 step) {
			this.level = level;
			this.from = from;
			this.by = by;
			this.at = at;
			this.step = step;
		}
	}

	private static final List<Round> ROUNDS = new ArrayList<>();

	private Cannon() {
	}

	/** Way of a round in one tick. */
	public static Vec3 step(Vec3 direction, Vec3 speedOfAircraft, RandomSource random) {
		Vec3 off = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(SCATTER);
		return direction.add(off).normalize().scale(SPEED).add(speedOfAircraft.scale(0.05));
	}

	/**
	 * Where the cannon has to point so that round and target meet.
	 *
	 * @param speed, motion of the shooter and of the target, blocks per second
	 * @return a direction, or null if the target is too far away
	 */
	public static Vec3 lead(Vec3 muzzle, Vec3 speed, Vec3 target, Vec3 motion) {
		Vec3 to = target.subtract(muzzle), drift = motion.subtract(speed);
		double v = SPEED * 20, a = drift.lengthSqr() - v * v, b = to.dot(drift), c = to.lengthSqr(), root = b * b - a * c;
		if (a >= 0 || root < 0) return null;
		double t = (-b - Math.sqrt(root)) / a;
		return t <= 0 || t * 20 > LIFE ? null : to.add(drift.scale(t)).normalize();
	}

	static void fire(ServerLevel level, B2Entity from, ServerPlayer by, Vec3 at, Vec3 direction) {
		Vec3 step = step(direction, from.velocity(), level.getRandom());
		ROUNDS.add(new Round(level, from, by, at, step));
		// the pilot's own game has drawn it already
		for (ServerPlayer p : PlayerLookup.tracking(from)) if (p != by && p.distanceToSqr(at) < SEEN * SEEN) ServerPlayNetworking.send(p, new ShotPayload(at, step));
	}

	public static void tick() {
		if (!ROUNDS.isEmpty()) ROUNDS.removeIf(Cannon::fly);
	}

	public static void clear() {
		ROUNDS.clear();
	}

	/** @return whether its way has ended */
	private static boolean fly(Round r) {
		Vec3 from = r.at, to = from.add(r.step);
		if (r.age++ > LIFE) return true;
		BlockHitResult wall = Land.sweep(r.level, from, to, ClipContext.Fluid.ANY, r.from);
		if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
		double length = to.distanceTo(from), best = length;
		Vec3 direction = r.step.normalize();
		AABB way = new AABB(from, to);
		B2Entity aircraft = null;
		for (B2Entity a : Land.aloft(r.level, B2Entity.class, way.inflate(32), a -> a != r.from && a.isAlive())) {
			double at = a.pick(from, direction, best, 0.35);
			if (at >= 0 && at <= best) {
				best = at;
				aircraft = a;
			}
		}
		if (aircraft != null) {
			Vec3 at = from.add(direction.scale(best));
			if (r.by == null || !(aircraft.getFirstPassenger() instanceof Player other) || r.by.canHarmPlayer(other)) {
				Net.blast(r.level, new BlastPayload(BlastPayload.STRIKE, at, 1, aircraft.velocity()));
				aircraft.riddled(r.level, r.by, r.from);
				if (r.by != null && !r.by.hasDisconnected()) ServerPlayNetworking.send(r.by, new VoicePayload(VoicePayload.STRIKE, aircraft.isAlive() && !aircraft.has(B2Entity.DYING) ? 0 : 1));
			}
			return true;
		}
		LivingEntity body = null;
		for (LivingEntity e : r.level.getEntitiesOfClass(LivingEntity.class, way.inflate(1), e -> e.isAlive() && !e.isSpectator() && !(e.getVehicle() instanceof B2Entity))) {
			var at = e.getBoundingBox().inflate(0.45).clip(from, to);
			if (at.isPresent() && at.get().distanceTo(from) < best) {
				best = at.get().distanceTo(from);
				body = e;
			}
		}
		if (body != null) {
			if (r.by == null || !(body instanceof Player other) || r.by.canHarmPlayer(other)) {
				body.invulnerableTime = 0;
				body.hurtServer(r.level, r.level.damageSources().thrown(r.from, r.by), 8);
				if (r.by != null && !r.by.hasDisconnected()) ServerPlayNetworking.send(r.by, new VoicePayload(VoicePayload.STRIKE, body.isAlive() ? 0 : 1));
			}
			return true;
		}
		if (wall.getType() == HitResult.Type.MISS) {
			r.at = to;
			return false;
		}
		if (!Land.here(r.level, to.x, to.z)) return true;
		// glass and leaves break, buildings of the enemy wear down, everything else only gets a scratch
		BlockPos at = wall.getBlockPos();
		BlockState state = r.level.getBlockState(at);
		if (LevelTerrain.yields(state) || state.is(BlockTags.IMPERMEABLE)) r.level.destroyBlock(at, false, r.by);
		Mission.strafe(r.level, at, wall.getLocation());
		return true;
	}
}
