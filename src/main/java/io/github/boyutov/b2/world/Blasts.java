package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.DebrisEntity;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.story.Story;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Things that happen a few ticks later, above all the chain of explosions of a crash. */
public final class Blasts {
	/** Pieces of wreckage the renderer knows; the first ones are the big parts of the airframe. */
	public static final int PIECES = 16;
	/** Pieces of a small aircraft; their numbers follow those of the bomber. */
	public static final int SMALL_PIECES = 8;

	private static final class Pending {
		int delay;
		final ServerLevel level;
		final Runnable action;

		Pending(int delay, ServerLevel level, Runnable action) {
			this.delay = delay;
			this.level = level;
			this.action = action;
		}
	}

	/** A crash that is not over yet. */
	private record Wreck(ServerLevel level, Vec3 at, long until) {
	}

	private static final List<Pending> QUEUE = new ArrayList<>();
	private static final List<Wreck> WRECKS = new ArrayList<>();
	/** Ticks until everything in a wreck has gone off, and how far that reaches, blocks. */
	private static final int LASTS = 40;
	private static final double WIDE = 60;

	private Blasts() {
	}

	public static void later(ServerLevel level, int delay, Runnable action) {
		QUEUE.add(new Pending(delay, level, action));
	}

	public static void tick() {
		if (QUEUE.isEmpty()) return;
		List<Pending> ready = new ArrayList<>();
		for (Iterator<Pending> it = QUEUE.iterator(); it.hasNext(); ) {
			Pending p = it.next();
			if (--p.delay <= 0) {
				ready.add(p);
				it.remove();
			}
		}
		for (Pending p : ready) p.action.run();
	}

	public static void clear() {
		QUEUE.clear();
		WRECKS.clear();
	}

	/** Whether an aircraft is blowing up near a place. */
	static boolean wreck(ServerLevel level, Vec3 at) {
		WRECKS.removeIf(w -> w.level == level && level.getGameTime() > w.until);
		return WRECKS.stream().anyMatch(w -> w.level == level && w.at.distanceToSqr(at) < WIDE * WIDE);
	}

	private static void remember(ServerLevel level, Vec3 at) {
		WRECKS.removeIf(w -> w.level == level && level.getGameTime() > w.until);
		WRECKS.add(new Wreck(level, at, level.getGameTime() + LASTS));
	}

	/** The aircraft is gone: first the fuel in the middle, then the engines, the wing tanks and whatever is left in the bomb bay. */
	public static void crash(ServerLevel level, B2Entity aircraft, Entity attacker) {
		RandomSource random = level.getRandom();
		Vec3 speed = aircraft.velocity();
		Vec3 centre = aircraft.toWorld(0, 2.6, 0);
		int bombs = aircraft.bombs();
		boolean air = !aircraft.has(B2Entity.GROUND);
		remember(level, centre);
		Net.blast(level, new BlastPayload(BlastPayload.CRASH, centre, 1, speed));
		explode(level, aircraft, attacker, centre, 6.5F, true);
		double[][] points = {{-4, 3.5, 3}, {4, 3.5, 3}, {-12, 3, 3}, {12, 3, 3}, {0, 3, -6}, {-19, 3, 5}, {19, 3, 5}};
		int[] delays = {4, 7, 11, 15, 18, 23, 27};
		for (int i = 0; i < points.length; i++) {
			// everything keeps sliding on with a part of the speed
			Vec3 at = aircraft.toWorld(points[i][0], points[i][1], points[i][2]).add(speed.scale(delays[i] * 0.05 * 0.45));
			float power = i < 2 ? 4.5F : 3.2F;
			later(level, delays[i], () -> {
				Vec3 p = settle(level, at);
				Net.blast(level, new BlastPayload(BlastPayload.SECONDARY, p, power / 4.5F, Vec3.ZERO));
				explode(level, null, attacker, p, power, true);
			});
		}
		if (bombs > 0) {
			Vec3 bay = aircraft.toWorld(0, 2.4, -0.8).add(speed.scale(0.7));
			later(level, 34, () -> {
				Vec3 p = settle(level, bay);
				Net.blast(level, new BlastPayload(BlastPayload.CRASH, p, 0.75F + bombs * 0.02F, Vec3.ZERO));
				explode(level, null, attacker, p, Math.min(9, 5 + bombs * 0.3F), true);
			});
		}
		if (!air) later(level, 30, () -> spreadFire(level, centre, random));
		for (int i = 0; i < PIECES; i++) {
			double side = i == 0 ? -10 : i == 1 ? 10 : (random.nextDouble() - 0.5) * (i < 4 ? 8 : 34);
			fling(level, i, aircraft.toWorld(side, 3.6 + random.nextDouble(), (random.nextDouble() - 0.4) * 9), centre, speed);
		}
	}

	/** The same for a small aircraft. @param kind whose pieces fly: 1 the BK-52, 2 the Su-57 */
	public static void crashSmall(ServerLevel level, B2Entity aircraft, Entity attacker, int kind) {
		RandomSource random = level.getRandom();
		Vec3 speed = aircraft.velocity(), centre = aircraft.toWorld(0, 2.6, 2);
		remember(level, centre);
		Net.blast(level, new BlastPayload(BlastPayload.CRASH, centre, 0.62F, speed));
		explode(level, aircraft, attacker, centre, 4, true);
		for (int i = 0; i < 3; i++) {
			Vec3 at = aircraft.toWorld((random.nextDouble() - 0.5) * 7, 2.8, i * 5 - 6).add(speed.scale(0.1 + i * 0.12));
			later(level, 5 + i * 6, () -> {
				Vec3 p = settle(level, at);
				Net.blast(level, new BlastPayload(BlastPayload.SECONDARY, p, 0.6F, speed.scale(0.2)));
				explode(level, null, attacker, p, 2.5F, true);
			});
		}
		for (int i = 0; i < SMALL_PIECES; i++) {
			double side = i == 1 ? -4 : i == 2 ? 4 : (random.nextDouble() - 0.5) * 6;
			fling(level, PIECES * kind + i, aircraft.toWorld(side, 3 + random.nextDouble(), i == 0 ? -6 : i == 3 ? 6 : (random.nextDouble() - 0.5) * 9), centre, speed);
		}
	}

	/** @param piece number of the piece; the first four of each aircraft are the big ones */
	public static void fling(ServerLevel level, int piece, Vec3 at, Vec3 centre, Vec3 speed) {
		RandomSource random = level.getRandom();
		DebrisEntity debris = new DebrisEntity(B2Registry.DEBRIS, level);
		Vec3 kick = new Vec3((random.nextDouble() - 0.5) * 20, 7 + random.nextDouble() * 13, (random.nextDouble() - 0.5) * 20).add(at.subtract(centre).scale(0.55));
		debris.launch(piece, at, speed.scale(0.42).add(piece % PIECES < 4 ? kick.scale(0.6) : kick), random.nextFloat() * 360);
		level.addFreshEntity(debris);
	}

	private static void explode(ServerLevel level, Entity source, Entity attacker, Vec3 at, float power, boolean fire) {
		scar(level, at, power);
		DamageSource by = level.damageSources().explosion(source, attacker);
		double wide = power * 2;
		AABB box = AABB.ofSize(at, wide * 2, wide * 2, wide * 2);
		if (Land.below(level, box)) {
			level.explode(source, by, null, at.x, at.y, at.z, power, fire, Level.ExplosionInteraction.BLOCK);
			return;
		}
		// the whole game would stand still until the land below has been made. So whoever is near feels it now, and the hole comes when there is a ground to have one
		for (Entity e : Land.aloft(level, Entity.class, box, e -> e != source)) {
			double near = 1 - Math.sqrt(e.distanceToSqr(at)) / wide;
			if (near > 0) e.hurtServer(level, by, (float) ((near * near + near) * 3.5 * wide + 1));
		}
		if (at.y < Land.height(level, at.x, at.z) + wide) hole(level, at, power, fire, box, 30);
	}

	/** A crater without the thunder that belongs to it, as soon as the land is there. */
	public static void hole(ServerLevel level, Vec3 at, float power, boolean fire) {
		double wide = power * 2;
		hole(level, at, power, fire, AABB.ofSize(at, wide * 2, wide * 2, wide * 2), 30);
	}

	/** @param tries how often it looks again whether the land is there */
	private static void hole(ServerLevel level, Vec3 at, float power, boolean fire, AABB box, int tries) {
		if (Land.below(level, box)) level.explode(null, null, new SimpleExplosionDamageCalculator(true, false, Optional.empty(), Optional.empty()), at, power, fire, Level.ExplosionInteraction.BLOCK);
		else if (tries > 0) {
			Land.prepare(level, at.x, at.z, 2);
			later(level, 6, () -> hole(level, at, power, fire, box, tries - 1));
		}
	}

	/** In the story every crater is filled up again later. */
	public static void scar(ServerLevel level, Vec3 at, double power) {
		if (Story.of(level) == null) return;
		Story.blast(level, at);
		int r = Mth.ceil(power * 2.2) + 14;
		for (int x = Mth.floor(at.x) - r >> 4; x <= Mth.floor(at.x) + r >> 4; x++) for (int z = Mth.floor(at.z) - r >> 4; z <= Mth.floor(at.z) + r >> 4; z++) Story.scarred(level, ChunkPos.asLong(x, z));
	}

	/** Secondary explosions and the crew belong on the ground, not inside it. */
	public static Vec3 settle(ServerLevel level, Vec3 at) {
		int top = Land.height(level, at.x, at.z);
		return at.y < top + 0.5 && at.y > top - 6 ? new Vec3(at.x, top + 0.5, at.z) : at;
	}

	private static void spreadFire(ServerLevel level, Vec3 centre, RandomSource random) {
		for (int i = 0; i < 46; i++) {
			double r = 3 + random.nextDouble() * 15, a = random.nextDouble() * Math.PI * 2;
			int x = (int) Math.floor(centre.x + Math.cos(a) * r), z = (int) Math.floor(centre.z + Math.sin(a) * r);
			if (!Land.here(level, x, z)) continue;
			BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(p.getY() - centre.y) < 12 && level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender()) level.setBlock(p, BaseFireBlock.getState(level, p), 3);
		}
	}
}
