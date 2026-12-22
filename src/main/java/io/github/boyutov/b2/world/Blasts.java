package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.DebrisEntity;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Things that happen a few ticks later, above all the chain of explosions of a crash. */
public final class Blasts {
	/** Pieces of wreckage the renderer knows; the first ones are the big parts of the airframe. */
	public static final int PIECES = 16;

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

	private static final List<Pending> QUEUE = new ArrayList<>();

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
	}

	/** The aircraft is gone: first the fuel in the middle, then the engines, the wing tanks and whatever is left in the bomb bay. */
	public static void crash(ServerLevel level, B2Entity aircraft, Entity attacker) {
		RandomSource random = level.getRandom();
		Vec3 speed = aircraft.velocity();
		Vec3 centre = aircraft.toWorld(0, 2.6, 0);
		int bombs = aircraft.bombs();
		boolean air = !aircraft.has(B2Entity.GROUND);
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
			DebrisEntity piece = new DebrisEntity(B2Registry.DEBRIS, level);
			double side = i == 0 ? -10 : i == 1 ? 10 : (random.nextDouble() - 0.5) * (i < 4 ? 8 : 34);
			Vec3 at = aircraft.toWorld(side, 3.6 + random.nextDouble(), (random.nextDouble() - 0.4) * 9);
			Vec3 kick = new Vec3((random.nextDouble() - 0.5) * 20, 7 + random.nextDouble() * 13, (random.nextDouble() - 0.5) * 20).add(at.subtract(centre).scale(0.55));
			piece.launch(i, at, speed.scale(0.42).add(i < 4 ? kick.scale(0.6) : kick), random.nextFloat() * 360);
			level.addFreshEntity(piece);
		}
	}

	private static void explode(ServerLevel level, Entity source, Entity attacker, Vec3 at, float power, boolean fire) {
		level.explode(source, level.damageSources().explosion(source, attacker), null, at.x, at.y, at.z, power, fire, Level.ExplosionInteraction.TNT);
	}

	/** Secondary explosions belong on the ground, not inside it. */
	private static Vec3 settle(ServerLevel level, Vec3 at) {
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, BlockPos.containing(at).getX(), BlockPos.containing(at).getZ());
		return at.y < top + 0.5 && at.y > top - 6 ? new Vec3(at.x, top + 0.5, at.z) : at;
	}

	private static void spreadFire(ServerLevel level, Vec3 centre, RandomSource random) {
		for (int i = 0; i < 46; i++) {
			double r = 3 + random.nextDouble() * 15, a = random.nextDouble() * Math.PI * 2;
			int x = (int) Math.floor(centre.x + Math.cos(a) * r), z = (int) Math.floor(centre.z + Math.sin(a) * r);
			BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(p.getY() - centre.y) < 12 && level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender()) level.setBlock(p, BaseFireBlock.getState(level, p), 3);
		}
	}
}
