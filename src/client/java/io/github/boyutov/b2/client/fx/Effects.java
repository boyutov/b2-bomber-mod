package io.github.boyutov.b2.client.fx;

import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.DebrisEntity;
import io.github.boyutov.b2.entity.DecoyEntity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.world.Blasts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Smoke, fire, vapour, dust and explosions. */
public final class Effects {
	private static final Puff.Sheet fireball = Puff.Sheet.FIRE, smoke = Puff.Sheet.SMOKE, vapor = Puff.Sheet.VAPOR, spark = Puff.Sheet.SPARK;

	private static final class Wake {
		Trails.Ribbon left, right, tipLeft, tipRight, smokeLeft, smokeRight;
		boolean wasOnGround = true, wasFast;
		long seen, smoked, cone;
	}

	/** A shell on its way from a gun to the place where it bursts, and a column of smoke over something that burns. */
	private record Shell(Vec3 from, Vec3 to, long born, int life) {
	}

	private record Plume(Vec3 at, float size, long born) {
	}

	private static final int PLUME_LIFE = 20 * 90;
	/** Up to here every puff is drawn, blocks. Share of them that is left at the very end, and least size of one compared with its distance. */
	private static final double PLENTY = 450, FEWEST = 0.16, SPECK = 0.0011;
	private static final List<Shell> SHELLS = new ArrayList<>();
	private static final List<Plume> PLUMES = new ArrayList<>();
	private static final Map<Integer, Wake> WAKES = new HashMap<>();
	private static final Vec3 UP = new Vec3(0, 1, 0);
	private static float shake;
	private static long time;

	private Effects() {
	}

	public static float shake() {
		return shake;
	}

	public static void addShake(float amount) {
		shake = Math.min(1.6F, shake + amount);
	}

	/** Far away a few big puffs look the same as many small ones, which would be smaller than a pixel there. */
	private static void add(ClientLevel level, Puff.Builder puff, Vec3 at) {
		double distance = Far.from(at);
		if (distance > PLENTY) {
			double share = Math.max(FEWEST, PLENTY / distance);
			if (level.random.nextDouble() > share) return;
			puff.enlarge(Math.min(3, 1 / Math.sqrt(share)), distance * SPECK);
		}
		Minecraft.getInstance().particleEngine.add(puff.at(level, at));
	}

	private static Vec3 scatter(RandomSource r, double size) {
		return new Vec3((r.nextDouble() - 0.5) * 2 * size, (r.nextDouble() - 0.5) * 2 * size, (r.nextDouble() - 0.5) * 2 * size);
	}

	public static void clear() {
		WAKES.clear();
		SHELLS.clear();
		PLUMES.clear();
		Trails.clear();
		Shots.clear();
		shake = 0;
	}

	public static void tick(ClientLevel level) {
		time++;
		shake *= 0.88F;
		Trails.tick();
		for (Entity e : level.entitiesForRendering()) {
			if (e instanceof JetEntity fighter) fighter(level, fighter);
			else if (e instanceof B2Entity aircraft) aircraft(level, aircraft);
			else if (e instanceof DebrisEntity debris) debris(level, debris);
			else if (e instanceof RocketEntity rocket) rocket(level, rocket);
			else if (e instanceof DecoyEntity decoy) decoy(level, decoy);
			else if (e instanceof ParachuteEntity seat && !seat.open() && seat.tickCount < 20) {
				for (int i = 0; i < 3; i++) add(level, new Puff.Builder(smoke).size(0.4, 1.8).life(28).alpha(0.7).colour(0xE8E4DC).velocity(scatter(level.random, 1.5).add(0, -6, 0)), seat.position());
				add(level, new Puff.Builder(fireball).flipbook().glow().size(0.7, 1).life(7).velocity(new Vec3(0, -8, 0)), seat.position());
			}
		}
		Shots.tick(level);
		SHELLS.removeIf(shell -> fly(level, shell));
		PLUMES.removeIf(plume -> smoulder(level, plume));
		if (time % 200 == 0) WAKES.values().removeIf(w -> time - w.seen > 200);
	}

	/** A streak of light, then a black puff. @return whether it is over */
	private static boolean fly(ClientLevel level, Shell s) {
		RandomSource r = level.random;
		float t = (float) (time - s.born) / s.life;
		if (t < 1) {
			Vec3 step = s.to.subtract(s.from).scale(1.0 / s.life);
			for (int i = 0; i < 3; i++) {
				Vec3 p = s.from.lerp(s.to, t).add(step.scale(i / 3.0));
				Trails.flash(p, 1.5F, 1, 0xFFD27A);
				add(level, new Puff.Builder(spark).glow().still().size(0.34, 0.1).life(3).colour(0xFFE6B0).velocity(step.scale(20)), p);
			}
			return false;
		}
		Trails.flash(s.to, 9, 3, 0xFFC070);
		for (int i = 0; i < 7; i++) add(level, new Puff.Builder(smoke).dense().size(1.4, 4.4 + r.nextDouble() * 1.6).life(74).alpha(0.85).colour(0x1D1B1A).drag(0.86).velocity(scatter(r, 9)), s.to.add(scatter(r, 0.8)));
		sparks(level, s.to, 7, 14, Vec3.ZERO);
		double distance = Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceTo(s.to);
		Audio.play("flak", s.to, distance < 60 ? 1 : 0.7F, 0.9F + r.nextFloat() * 0.25F, (int) (distance / 340 * 20));
		if (distance < 70) addShake((float) (0.5 * (1 - distance / 70)));
		return true;
	}

	/** Thick black smoke that rises for a minute and a half, with flames at its foot. */
	private static boolean smoulder(ClientLevel level, Plume p) {
		long age = time - p.born;
		if (age > PLUME_LIFE) return true;
		RandomSource r = level.random;
		float k = 1 - (float) age / PLUME_LIFE;
		if (age % 3 == 0) add(level, new Puff.Builder(smoke).size(2.2 * p.size, (11 + r.nextDouble() * 5) * p.size).life(300).alpha(0.30 + 0.5 * k).colour(0x201D1C).rise(1.1).drag(0.99).velocity(new Vec3(0.9, 4.5 + r.nextDouble() * 1.6, 0.5)), p.at.add(scatter(r, 2.4 * p.size)).add(0, 2, 0));
		if (r.nextFloat() < k * 0.9F) add(level, new Puff.Builder(fireball).flipbook().glow().size(1.1 * p.size, (2.6 + r.nextDouble() * 1.6) * p.size).life(16).rise(4).velocity(new Vec3(0, 2.4, 0)), p.at.add(scatter(r, 3.2 * p.size)).add(0, 1, 0));
		return false;
	}

	// ---- the aircraft -------------------------------------------------------------------------------------------------------

	private static void aircraft(ClientLevel level, B2Entity a) {
		HeavyEntity.Kind heavy = a instanceof HeavyEntity h ? h.kind() : null;
		// that one leaves no trace
		if (heavy == HeavyEntity.Kind.NEMO && !a.has(B2Entity.DYING)) return;
		boolean liner = heavy == HeavyEntity.Kind.LINER;
		// the end of the right engine and the tip of the right wing
		double ex = heavy == null ? 4.04 : liner ? 5.5 : 1.86, ey = heavy == null ? 3.35 : liner ? 1.65 : 3, ez = heavy == null ? 8.4 : liner ? 0.6 : 6.2, tx = heavy == null ? 26 : liner ? 16.6 : 14, ty = heavy == null ? 3.2 : liner ? 5.3 : 2.75, tz = heavy == null ? 8.5 : liner ? 6.4 : 7.6;
		RandomSource r = level.random;
		Wake w = WAKES.computeIfAbsent(a.getId(), id -> new Wake());
		w.seen = time;
		Vec3 v = a.velocity();
		double speed = v.length();
		boolean dying = a.has(B2Entity.DYING), ground = a.has(B2Entity.GROUND);
		float power = dying ? 0 : a.power();

		// condensation: cold air high up, or a hard pull lower down
		double altitude = a.getY() - level.getSeaLevel();
		float cold = (float) Mth.clamp((altitude - 68) / 50, 0, 1) * (speed > 30 ? 1 : 0) * power;
		if (cold > 0.05F) {
			if (w.left == null || !Trails.alive(w.left)) {
				w.left = new Trails.Ribbon(460, 0.45F, 0.011F, 0.72F);
				w.right = new Trails.Ribbon(460, 0.45F, 0.011F, 0.72F);
			}
			if (a.engine(true) > 0.62F && !dying) w.left.add(a.toWorld(-ex, ey, ez + 1.6), cold);
			if (a.engine(false) > 0.62F && !dying) w.right.add(a.toWorld(ex, ey, ez + 1.6), cold);
		}
		// a white line from each wing tip draws the figure into the sky; a moment without it does not tear the line
		if (a.has(B2Entity.STUNT) && !ground && !dying) {
			if (w.smokeLeft == null || !Trails.alive(w.smokeLeft)) {
				w.smokeLeft = new Trails.Ribbon(300, 0.34F, 0.0065F, 0.86F);
				w.smokeRight = new Trails.Ribbon(300, 0.34F, 0.0065F, 0.86F);
			}
			w.smokeLeft.add(a.toWorld(-26, 3.2, 8.6), 1);
			w.smokeRight.add(a.toWorld(26, 3.2, 8.6), 1);
			w.smoked = time;
		} else if (w.smokeLeft != null && time - w.smoked > 12) {
			w.smokeLeft = w.smokeRight = null;
		}
		float pull = Mth.clamp((a.load() - 1.25F) / 0.7F, 0, 1);
		if (!ground && speed > 24 && speed < 36 && a.gear < 0.5F) pull = Math.max(pull, 0.35F);
		if (pull > 0.05F && speed > 22) {
			if (w.tipLeft == null || !Trails.alive(w.tipLeft)) {
				w.tipLeft = new Trails.Ribbon(34, 0.10F, 0.006F, 0.65F);
				w.tipRight = new Trails.Ribbon(34, 0.10F, 0.006F, 0.65F);
			}
			w.tipLeft.add(a.toWorld(-tx, ty, tz), pull);
			w.tipRight.add(a.toWorld(tx, ty, tz), pull);
			if (a.load() > 1.75F && heavy == null) {
				// the harder the pull, the more of the wing disappears in a cloud
				float hard = Mth.clamp((a.load() - 1.75F) / 2.5F, 0, 1);
				for (int i = 0; i < 4 + 10 * hard; i++) {
					double x = (r.nextDouble() - 0.5) * (26 + 12 * hard);
					add(level, new Puff.Builder(vapor).size(1.4 + 0.6 * hard, 2.6 + 1.6 * hard).life(6).alpha(0.34 * pull).velocity(v.scale(0.93)), a.toWorld(x, 4.4, -2 + Math.abs(x) * 0.4));
				}
			}
		}

		// smoke and fire of damaged engines; healthy ones leave nothing but the glow in the nozzles
		for (int side = -1; side <= 1; side += 2) {
			float health = a.engine(side < 0);
			Vec3 nozzle = a.toWorld(side * ex, ey, ez), back = nozzle.subtract(a.toWorld(side * ex, ey, ez - 4)).normalize();
			boolean fire = a.has(side < 0 ? B2Entity.FIRE_LEFT : B2Entity.FIRE_RIGHT) || dying;
			Vec3 intake = a.toWorld(side * ex, ey + 0.9, heavy == null ? 1.5 : ez - 5);
			if (fire) {
				for (int i = 0; i < 3; i++) add(level, new Puff.Builder(fireball).flipbook().glow().size(0.9, 1.7).life(12).velocity(v.scale(0.72).add(scatter(r, 2)).add(0, 1.5, 0)), intake.add(scatter(r, 0.7)));
				for (int i = 0; i < 2; i++) add(level, new Puff.Builder(smoke).size(1.0, dying ? 6.5 : 4.5).life(dying ? 130 : 75).delay(i).alpha(0.85).colour(0x1C1A19).rise(2.2).velocity(v.scale(0.3).add(scatter(r, 1.4))), nozzle.add(scatter(r, 0.6)));
				if (r.nextInt(3) == 0) add(level, new Puff.Builder(spark).glow().still().size(0.10, 0.02).life(20).colour(0xFFC070).drag(0.99).velocity(v.scale(0.6).add(scatter(r, 6))), intake);
			} else if (health < 0.62F && (power > 0.05F || speed > 5)) {
				add(level, new Puff.Builder(smoke).size(0.7, 3.4).life(48).alpha(0.25 + 0.6 * (0.62 - health)).colour(health < 0.45F ? 0x2A2726 : 0x6E6A66).rise(1).velocity(v.scale(0.4).add(back.scale(6))), nozzle);
			}
		}
		if (dying) {
			// the torn wing burns too
			double x = a.has(B2Entity.SPIN_LEFT) ? -9 - r.nextDouble() * 6 : 9 + r.nextDouble() * 6;
			add(level, new Puff.Builder(fireball).flipbook().glow().size(1.3, 2.4).life(14).velocity(v.scale(0.7)), a.toWorld(x, 3.3, 3));
			add(level, new Puff.Builder(smoke).size(1.4, 7).life(150).alpha(0.8).colour(0x181615).rise(2).velocity(v.scale(0.25)), a.toWorld(x, 3.5, 4));
		} else if (a.hull() < 40 && r.nextInt(3) == 0) {
			add(level, new Puff.Builder(smoke).size(0.6, 3).life(40).alpha(0.4).colour(0x3A3634).velocity(v.scale(0.35)), a.toWorld((r.nextDouble() - 0.5) * 18, 3.8, 3));
		}

		// dust and spray thrown up by the engines, smoke from the tyres
		double height = a.getY() - Math.max(level.getMinY(), a.terrain.surface(a.getX(), a.getY() + 1, a.getZ(), 14));
		if (power > 0.35F && height < 12) {
			for (int i = 0; i < 2; i++) {
				Vec3 p = a.toWorld((r.nextDouble() - 0.5) * 14, 0, 13 + r.nextDouble() * 9);
				double top = a.terrain.surface(p.x, p.y + 2, p.z, 14);
				if (top == FlightModel.Terrain.NONE) continue;
				BlockState state = level.getBlockState(BlockPos.containing(p.x, top - 0.1, p.z));
				Vec3 blow = a.toWorld(0, 0, 10).subtract(a.toWorld(0, 0, 0)).normalize().scale(9 + 9 * power);
				if (!state.getFluidState().isEmpty()) add(level, new Puff.Builder(vapor).size(0.6, 3.2).life(26).alpha(0.5).rise(1.5).velocity(blow.add(scatter(r, 2)).add(0, 3, 0)), new Vec3(p.x, top + 0.2, p.z));
				else {
					int c = state.getMapColor(level, BlockPos.containing(p.x, top - 0.1, p.z)).col;
					add(level, new Puff.Builder(smoke).size(0.7, 3.4).life(34).alpha(0.26 * power).colour(mix(c, 0xB8AC98)).rise(0.8).velocity(blow.add(scatter(r, 2)).add(0, 1.5, 0)), new Vec3(p.x, top + 0.3, p.z));
				}
			}
		}
		if (ground && !w.wasOnGround && speed > 18) {
			for (double x : new double[] {-6.1, 6.1}) {
				for (int i = 0; i < 9; i++) add(level, new Puff.Builder(smoke).size(0.4, 2.6).life(46).alpha(0.6).colour(0xD8D6D2).rise(1).velocity(v.scale(0.35).add(scatter(r, 2)).add(0, 1, 0)), a.toWorld(x, 0.3, 0.8).add(scatter(r, 0.6)));
			}
			Audio.play("tyre", a.toWorld(0, 0.5, 0), 1.2F, 0.95F + r.nextFloat() * 0.1F, 0);
			if (a.isLocalPilot()) addShake(0.35F);
		} else if (ground && speed > 9 && a.has(B2Entity.BRAKE) && r.nextInt(2) == 0) {
			add(level, new Puff.Builder(smoke).size(0.3, 1.5).life(24).alpha(0.22).colour(0xCFCBC4).velocity(v.scale(0.3).add(0, 0.6, 0)), a.toWorld(r.nextBoolean() ? 6.1 : -6.1, 0.2, 1.3));
		}
		w.wasOnGround = ground;
		if (a.has(B2Entity.GEAR_BROKEN) && ground && speed > 4) {
			for (int i = 0; i < 5; i++) add(level, new Puff.Builder(spark).glow().still().size(0.09, 0.02).life(16).colour(0xFFD08A).drag(0.97).velocity(v.scale(0.55).add(scatter(r, 3)).add(0, 3.5, 0)), a.toWorld((r.nextDouble() - 0.5) * 5, 1.6, r.nextDouble() * 5));
		}
	}

	/** Speed of sound on the scale of this world, m/s: everything flies at about a quarter of the real speed. */
	private static final double SOUND = 85;

	/** A thin line of exhaust, clouds over the wing in hard turns, white lines from the tips in aerobatics, fire and smoke when it is hit. */
	private static void fighter(ClientLevel level, JetEntity a) {
		RandomSource r = level.random;
		Wake w = WAKES.computeIfAbsent(a.getId(), id -> new Wake());
		w.seen = time;
		Vec3 v = a.velocity();
		double speed = v.length();
		boolean ground = a.has(B2Entity.GROUND);
		if (a.has(B2Entity.DYING)) {
			Vec3 at = a.toWorld(0, 3, 3 + r.nextDouble() * 5);
			for (int i = 0; i < 3; i++) add(level, new Puff.Builder(fireball).flipbook().glow().size(1.1, 2.2).life(13).velocity(v.scale(0.7).add(scatter(r, 2))), at.subtract(v.scale(i / 60.0)));
			for (int i = 0; i < 3; i++) add(level, new Puff.Builder(smoke).size(1.0, 6).life(150).alpha(0.85).colour(0x181615).rise(2).velocity(v.scale(0.22).add(scatter(r, 1.2))), at.subtract(v.scale(i / 60.0)));
			if (r.nextInt(2) == 0) add(level, new Puff.Builder(spark).glow().still().size(0.10, 0.02).life(20).colour(0xFFC070).drag(0.99).velocity(v.scale(0.6).add(scatter(r, 6))), at);
			return;
		}
		if (speed > 30 && !ground) {
			// the enemy leaves a line everywhere, so that one finds him; others only where the air is cold
			float cold = (float) Mth.clamp((a.getY() - level.getSeaLevel() - 68) / 50, 0, 1), line = (a instanceof FighterEntity ? 0.42F : 0) + 0.5F * cold;
			if (line > 0.05F) {
				if (w.left == null || !Trails.alive(w.left)) w.left = new Trails.Ribbon(130, 0.30F, 0.010F, 0.55F);
				w.left.add(a.toWorld(0, 2.65, a.nozzle()[2] + 3.3), line);
			}
		}
		double[] tip = a.tip();
		if (a.has(B2Entity.STUNT) && !ground && !(a instanceof FighterEntity)) {
			if (w.smokeLeft == null || !Trails.alive(w.smokeLeft)) {
				w.smokeLeft = new Trails.Ribbon(260, 0.20F, 0.006F, 0.86F);
				w.smokeRight = new Trails.Ribbon(260, 0.20F, 0.006F, 0.86F);
			}
			w.smokeLeft.add(a.toWorld(-tip[0], tip[1], tip[2]), 1);
			w.smokeRight.add(a.toWorld(tip[0], tip[1], tip[2]), 1);
			w.smoked = time;
		} else if (w.smokeLeft != null && time - w.smoked > 12) {
			w.smokeLeft = w.smokeRight = null;
		}
		float pull = Mth.clamp((a.load() - (a instanceof FighterEntity ? 2 : 3.2F)) / 2, 0, 1);
		if (pull > 0.05F && speed > 30) {
			if (w.tipLeft == null || !Trails.alive(w.tipLeft)) {
				w.tipLeft = new Trails.Ribbon(40, 0.09F, 0.006F, 0.7F);
				w.tipRight = new Trails.Ribbon(40, 0.09F, 0.006F, 0.7F);
			}
			w.tipLeft.add(a.toWorld(-tip[0], tip[1], tip[2] - 0.3), pull);
			w.tipRight.add(a.toWorld(tip[0], tip[1], tip[2] - 0.3), pull);
			// only over the wing: the pilot has to see something
			for (int i = 0; i < 5 * pull; i++) {
				double x = (1.6 + r.nextDouble() * 3.6) * (r.nextBoolean() ? 1 : -1);
				add(level, new Puff.Builder(vapor).size(0.7, 1.5).life(5).alpha(0.32 * pull).velocity(v.scale(0.94)), a.toWorld(x, 3.5, 1.6 + r.nextDouble() * 4));
			}
		}
		// the nose across the path: the air tears off the whole back
		Vec3 flow = speed > 20 && a.has(B2Entity.STUNT) ? a.toBodyAxes(v) : Vec3.ZERO;
		if (-flow.y > -flow.z * 0.7 && -flow.y > 10) {
			for (int i = 0; i < 9; i++) {
				double z = -6 + r.nextDouble() * 11, x = (r.nextDouble() * 2 - 1) * (z < -3 ? 1.2 : 1.6 + (z + 3) * 0.6);
				add(level, new Puff.Builder(vapor).size(0.9, 2.6).life(9).alpha(0.40).velocity(v.scale(0.82).add(scatter(r, 2))), a.toWorld(x, 3.6, z));
			}
		}
		// a cloud shaped like a disc and a clap of thunder at the speed of sound
		boolean fast = speed > SOUND;
		if (fast && !w.wasFast && !ground && time - w.cone > 160) {
			w.cone = time;
			Audio.play("boom", a.toWorld(0, 3, 6), a.isLocalPilot() ? 0.7F : 1, 0.95F + r.nextFloat() * 0.1F, 0);
			if (a.isLocalPilot()) addShake(0.25F);
		}
		w.wasFast = speed > SOUND - 4 && (fast || w.wasFast);
		long since = time - w.cone;
		if (since < 22 && speed > SOUND - 6) {
			float k = 1 - since / 22F;
			for (int i = 0; i < 26; i++) {
				double angle = Math.PI * 2 * (i + r.nextDouble()) / 26, wide = 2.4 + r.nextDouble() * 3.4;
				add(level, new Puff.Builder(vapor).size(0.9, 1.7).life(4).alpha(0.42 * k).velocity(v.scale(0.97)), a.toWorld(Math.cos(angle) * wide * 1.25, 2.9 + Math.sin(angle) * wide, 2.2 + wide * 0.55));
			}
		}

		if (a.has(B2Entity.FIRE) && a.rounds() > 0) {
			boolean aboard = a.isLocalPilot() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
			Vec3 at = a.toWorld(a.mouth()[0], a.mouth()[1], a.mouth()[2] - 1.3);
			Trails.flash(at, aboard ? 0.8F : 2.4F, 1, 0xFFC878);
			if (time % 2 == 0) add(level, new Puff.Builder(smoke).size(0.2, aboard ? 0.7 : 1.5).life(14).alpha(aboard ? 0.16 : 0.3).colour(0xCFCAC2).velocity(v.scale(0.8)), at);
		}

		// engines that are hit smoke, and burn when they are done for
		for (int side = -1; side <= 1; side += 2) {
			float health = a.engine(side < 0);
			boolean fire = a.has(side < 0 ? B2Entity.FIRE_LEFT : B2Entity.FIRE_RIGHT);
			if (health >= 0.62F && !fire) continue;
			double[] n = a.nozzle();
			Vec3 nozzle = a.toWorld(side * n[0], n[1], n[2]);
			if (fire) {
				for (int i = 0; i < 2; i++) add(level, new Puff.Builder(fireball).flipbook().glow().size(0.6, 1.3).life(11).velocity(v.scale(0.75).add(scatter(r, 1.5))), a.toWorld(side * n[0], n[1] + 0.7, n[2] - 0.7 - r.nextDouble() * 3));
				for (int i = 0; i < 2; i++) add(level, new Puff.Builder(smoke).size(0.8, 4.4).life(90).alpha(0.8).colour(0x1C1A19).rise(1.8).velocity(v.scale(0.3).add(scatter(r, 1))), nozzle.subtract(v.scale(i / 40.0)));
			} else if (a.power() > 0.05F || speed > 5) {
				add(level, new Puff.Builder(smoke).size(0.5, 2.8).life(48).alpha(0.3 + 0.7 * (0.62 - health)).colour(health < 0.45F ? 0x2A2726 : 0x6E6A66).rise(1).velocity(v.scale(0.4)), nozzle);
			}
		}

		// dust behind the nozzles, smoke of the tyres
		if (a.power() > 0.3F && a.getY() - a.terrain.surface(a.getX(), a.getY() + 1, a.getZ(), 10) < 7) {
			Vec3 blow = a.toWorld(0, 0, 10).subtract(a.toWorld(0, 0, 0)).normalize().scale(16);
			for (int i = 0; i < 2; i++) add(level, new Puff.Builder(smoke).size(0.5, 2.8).life(30).alpha(0.24).colour(0xB8B0A4).rise(0.8).velocity(blow.add(scatter(r, 2)).add(0, 1.2, 0)), a.toWorld((r.nextDouble() - 0.5) * 4, 0.4, 11 + r.nextDouble() * 5));
		}
		if (ground && !w.wasOnGround && speed > 18) {
			for (double x : new double[] {-1.93, 1.93}) for (int i = 0; i < 7; i++) add(level, new Puff.Builder(smoke).size(0.3, 2).life(40).alpha(0.6).colour(0xD8D6D2).rise(1).velocity(v.scale(0.35).add(scatter(r, 1.5)).add(0, 0.8, 0)), a.toWorld(x, 0.25, 1.6).add(scatter(r, 0.4)));
			Audio.play("tyre", a.toWorld(0, 0.5, 0), 1, 1.08F + r.nextFloat() * 0.1F, 0);
			if (a.isLocalPilot()) addShake(0.3F);
		} else if (ground && speed > 9 && a.has(B2Entity.BRAKE) && r.nextInt(2) == 0) {
			add(level, new Puff.Builder(smoke).size(0.25, 1.2).life(22).alpha(0.22).colour(0xCFCBC4).velocity(v.scale(0.3).add(0, 0.5, 0)), a.toWorld(r.nextBoolean() ? 1.93 : -1.93, 0.2, 2));
		}
		w.wasOnGround = ground;
		if (a.has(B2Entity.GEAR_BROKEN) && ground && speed > 4) {
			for (int i = 0; i < 5; i++) add(level, new Puff.Builder(spark).glow().still().size(0.09, 0.02).life(16).colour(0xFFD08A).drag(0.97).velocity(v.scale(0.55).add(scatter(r, 3)).add(0, 3.5, 0)), a.toWorld((r.nextDouble() - 0.5) * 2, 1.7, r.nextDouble() * 5 - 1));
		}
	}

	/** What a round makes of a block when it hits it. */
	private static String blow(BlockState state) {
		SoundType type = state.getSoundType();
		if (type == SoundType.METAL || type == SoundType.IRON || type == SoundType.COPPER || type == SoundType.ANVIL || type == SoundType.NETHERITE_BLOCK || type == SoundType.LANTERN || type == SoundType.CHAIN || type == SoundType.COPPER_GRATE) return "shot_metal";
		if (state.is(BlockTags.MINEABLE_WITH_SHOVEL) || state.is(BlockTags.MINEABLE_WITH_HOE) || type == SoundType.GRASS || type == SoundType.WOOL || type == SoundType.SNOW) return "shot_soil";
		return state.is(BlockTags.MINEABLE_WITH_AXE) ? "shot_wood" : "shot_stone";
	}

	/** A round of a cannon goes into the ground, a wall or the water. @param way in which it came */
	static void dirt(ClientLevel level, BlockHitResult hit, Vec3 way) {
		RandomSource r = level.random;
		Vec3 at = hit.getLocation(), out = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i());
		double distance = Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceTo(at);
		if (distance > 420) return;
		BlockState state = level.getBlockState(hit.getBlockPos());
		boolean water = !state.getFluidState().isEmpty();
		// far away only the low part of it arrives, and late
		if (distance < 170 && r.nextInt(distance < 60 ? 2 : 3) == 0) Audio.play(water ? "shot_water" : blow(state), at, distance < 60 ? 0.9F : 0.7F, (distance < 60 ? 0.9F : 0.68F) + r.nextFloat() * 0.25F, (int) (distance / 340 * 20));
		// one that only scratches something hard jumps off it and howls
		if (!water && distance < 110 && Math.abs(way.dot(out)) < 0.45 && blow(state).matches("shot_(metal|stone)") && r.nextInt(6) == 0) Audio.play("shot_ricochet", at, 0.8F, 0.85F + r.nextFloat() * 0.35F, (int) (distance / 340 * 20));
		if (water) {
			for (int i = 0; i < 4; i++) add(level, new Puff.Builder(vapor).size(0.3, 1.2 + i * 0.3).life(22).alpha(0.7).rise(-6).velocity(new Vec3(0, 5 + i * 2.4, 0).add(scatter(r, 0.6))), at);
			return;
		}
		int colour = mix(state.getMapColor(level, hit.getBlockPos()).col, 0xA89C8A);
		Trails.flash(at.add(out.scale(0.2)), 1.6F, 2, 0xFFD9A0);
		for (int i = 0; i < 3; i++) add(level, new Puff.Builder(smoke).size(0.3, 1.5 + r.nextDouble()).life(34).alpha(0.7).colour(colour).drag(0.86).rise(0.4).velocity(out.scale(5 + r.nextDouble() * 5).add(scatter(r, 2.4))), at.add(out.scale(0.2)));
		for (int i = 0; i < 2; i++) add(level, new Puff.Builder(spark).glow().still().size(0.08, 0.02).life(12).colour(0xFFC880).rise(-12).velocity(out.scale(7).add(scatter(r, 6))), at.add(out.scale(0.2)));
	}

	/** A bright flame and a long white trail. */
	private static void rocket(ClientLevel level, RocketEntity e) {
		RandomSource r = level.random;
		Vec3 to = e.position(), from = new Vec3(e.xo, e.yo, e.zo), step = to.subtract(from);
		if (e.tickCount < 2 || step.lengthSqr() > 400) return;
		Vec3 tail = to.subtract(step.normalize().scale(1.8));
		for (int i = 0; i < 5; i++) {
			add(level, new Puff.Builder(smoke).dense().size(0.45, 1.9 + r.nextDouble() * 0.7).life(56 + r.nextInt(16)).alpha(0.62).colour(0xF0EEEA).drag(0.9).rise(0.3).velocity(step.scale(2).add(scatter(r, 0.9))), tail.subtract(step.scale(i / 5.0)).add(scatter(r, 0.12)));
		}
		add(level, new Puff.Builder(fireball).flipbook().glow().size(0.55, 0.3).life(5).velocity(step.scale(12)), tail);
		Trails.flash(tail, 7, 2, 0xFFC880);
		Trails.flash(tail, 2.6F, 2, 0xFFFFFF);
		// far away the smoke is no more than a line
		if (Far.from(tail) < PLENTY) return;
		Wake w = WAKES.computeIfAbsent(e.getId(), id -> new Wake());
		w.seen = time;
		if (w.left == null) w.left = new Trails.Ribbon(64, 0.5F, 0.03F, 0.7F);
		w.left.add(tail, 1);
	}

	/** Dazzling light, sparks and a smoke trail that hangs in the air. */
	private static void decoy(ClientLevel level, DecoyEntity e) {
		RandomSource r = level.random;
		float k = Mth.clamp(1.15F - (float) e.tickCount / DecoyEntity.LIFE, 0, 1);
		Vec3 at = e.position(), motion = new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo).scale(20);
		if (motion.lengthSqr() > 200 * 200) return;
		Trails.flash(at, 10 * k + 1 + r.nextFloat() * 2, 2, 0xFFD890);
		Trails.flash(at, 4.5F * k + 0.6F + r.nextFloat(), 2, 0xFFFFFF);
		add(level, new Puff.Builder(spark).glow().still().size(0.5 * k + 0.1, 0.1).life(3).colour(0xFFF6DC).velocity(motion), at);
		for (int i = 0; i < 3; i++) add(level, new Puff.Builder(smoke).dense().size(0.3, 1.7 + r.nextDouble() * 0.6).life(70).alpha(0.55 * k).colour(0xF2F0EC).drag(0.9).rise(0.4).velocity(motion.scale(0.12).add(scatter(r, 0.4))), at.subtract(motion.scale(i / 60.0)));
		if (r.nextInt(2) == 0) add(level, new Puff.Builder(spark).glow().still().size(0.08, 0.02).life(14).colour(0xFFCF80).rise(-9).velocity(motion.scale(0.6).add(scatter(r, 4))), at);
	}

	private static int mix(int a, int b) {
		return (a & 0xFEFEFE) / 2 + (b & 0xFEFEFE) / 2;
	}

	private static void debris(ClientLevel level, DebrisEntity d) {
		RandomSource r = level.random;
		int age = d.tickCount;
		boolean big = d.piece() % Blasts.PIECES < 4;
		if (!d.landed()) {
			add(level, new Puff.Builder(smoke).size(0.5, big ? 4.2 : 2.6).life(70).alpha(0.7).colour(0x1E1B1A).rise(1.4), d.position().add(scatter(r, 0.4)));
			if (age < 90) add(level, new Puff.Builder(fireball).flipbook().glow().size(0.6, big ? 2.2 : 1.1).life(11), d.position().add(scatter(r, 0.3)));
			return;
		}
		int burn = big ? 1300 : 620 + (d.getId() & 255);
		if (age > burn) return;
		float k = 1 - (float) age / burn;
		if (age % (big ? 3 : 7) == 0) {
			Vec3 at = d.position().add(scatter(r, big ? 2.6 : 0.6)).add(0, 0.6, 0);
			add(level, new Puff.Builder(smoke).size(0.8, big ? 7.5 : 3.6).life(big ? 210 : 110).alpha(0.35 + 0.45 * k).colour(0x23201F).rise(1.5).drag(0.985).velocity(new Vec3(0.6, 2.2 + r.nextDouble(), 0.3)), at);
			if (r.nextFloat() < k + 0.15F) add(level, new Puff.Builder(fireball).flipbook().glow().size(0.5, big ? 1.9 : 0.9).life(15).rise(4).velocity(new Vec3(0, 1.5, 0)), at);
		}
	}

	// ---- explosions -----------------------------------------------------------------------------------------------------------

	public static void blast(ClientLevel level, BlastPayload b) {
		Vec3 at = new Vec3(b.x(), b.y(), b.z()), v = new Vec3(b.vx(), b.vy(), b.vz());
		float s = b.scale();
		if (b.kind() == BlastPayload.FLAK) {
			Vec3 gun = at.add(v);
			SHELLS.add(new Shell(gun, at, time, Math.max(2, (int) (s * 20))));
			Trails.flash(gun, 5, 2, 0xFFD890);
			for (int i = 0; i < 2; i++) add(level, new Puff.Builder(smoke).size(0.4, 1.8).life(26).alpha(0.5).colour(0xC8C4BC).velocity(v.normalize().scale(-6).add(scatter(level.random, 1.5))), gun);
			return;
		}
		if (b.kind() == BlastPayload.PLUME) {
			PLUMES.add(new Plume(at, s, time));
			return;
		}
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		double distance = camera.distanceTo(at);
		switch (b.kind()) {
			case BlastPayload.BOMB -> ground(level, at, 1.0F, 1, v);
			case BlastPayload.CRASH -> ground(level, at, 1.75F * s, 1.8F, v.scale(0.4));
			case BlastPayload.SECONDARY -> ground(level, at, 0.8F * s, 0.7F, v);
			case BlastPayload.BURST -> burst(level, at, s, v);
			case BlastPayload.ROCKET -> {
				burst(level, at, 2.1F, v);
				Trails.flash(at, 26, 7, 0xFFE0A8);
				sparks(level, at, 40, 19, v);
			}
			case BlastPayload.STRIKE -> {
				RandomSource r = level.random;
				Trails.flash(at, 3.4F, 2, 0xFFE2A8);
				sparks(level, at, 7, 11, v.scale(0.9));
				add(level, new Puff.Builder(smoke).size(0.4, 1.7).life(26).alpha(0.7).colour(0x3A3633).velocity(v.scale(0.75).add(scatter(r, 1.5))), at);
				Audio.struck(at, distance);
				return;
			}
			case BlastPayload.EJECT -> {
				RandomSource r = level.random;
				for (int i = 0; i < 16; i++) add(level, new Puff.Builder(smoke).size(0.5, 2.6).life(40).alpha(0.7).colour(0xE8E2D8).velocity(v.scale(0.6).add(scatter(r, 4))), at);
			}
			default -> { }
		}
		Audio.blast(b.kind(), at, distance, s);
		float power = switch (b.kind()) {
			case BlastPayload.CRASH -> 1.5F * s;
			case BlastPayload.BOMB -> 0.8F;
			case BlastPayload.SECONDARY -> 0.45F * s;
			case BlastPayload.BURST -> 0.3F * s;
			case BlastPayload.ROCKET -> 0.9F;
			default -> 0.25F;
		};
		addShake((float) Math.min(1.4, power * 26 / Math.max(14, distance)));
	}

	/** A detonation at ground level: flash, rolling fire, pressure wave, dust skirt, sparks and a tall column of smoke. */
	private static void ground(ClientLevel level, Vec3 at, float size, float lasting, Vec3 drift) {
		RandomSource r = level.random;
		Trails.flash(at.add(0, 2 * size, 0), 34 * size, 5, 0xFFF1D6);
		Trails.flash(at.add(0, 3 * size, 0), 22 * size, 16, 0xFFA64A);
		Trails.ring(at.add(0, 0.6, 0), 26 * size, 13);
		for (int i = 0; i < 15 * size; i++) {
			Vec3 d = scatter(r, 1).normalize();
			double out = r.nextDouble() * 2.6 * size;
			add(level, new Puff.Builder(fireball).flipbook().glow().size(2.0 * size, (4.2 + r.nextDouble() * 2.6) * size).life((int) (24 + 14 * size)).delay(r.nextInt(5)).rise(5).drag(0.90)
					.velocity(new Vec3(d.x * 11, Math.abs(d.y) * 13 + 2, d.z * 11).scale(size).add(drift)), at.add(d.x * out, Math.abs(d.y) * out + 0.8 * size, d.z * out));
		}
		int skirt = (int) (26 * size);
		int dust = LevelTerrain.loaded(level, Mth.floor(at.x), Mth.floor(at.z)) ? mix(level.getBlockState(BlockPos.containing(at.x, at.y - 0.8, at.z)).getMapColor(level, BlockPos.containing(at)).col, 0x9A8D7B) : 0x9A8D7B;
		for (int i = 0; i < skirt; i++) {
			double a = Math.PI * 2 * i / skirt + r.nextDouble() * 0.2;
			double k = (15 + r.nextDouble() * 9) * size;
			add(level, new Puff.Builder(smoke).size(1.3 * size, 5.2 * size).life(62).alpha(0.62).colour(dust).drag(0.89).rise(0.5).velocity(new Vec3(Math.cos(a) * k, 1 + r.nextDouble() * 2, Math.sin(a) * k)), at.add(Math.cos(a) * 1.4, 0.5, Math.sin(a) * 1.4));
		}
		int column = (int) (34 * size * Math.min(1.5F, lasting));
		for (int i = 0; i < column; i++) {
			double h = r.nextDouble();
			add(level, new Puff.Builder(smoke).size(2.4 * size, (6 + r.nextDouble() * 5) * size).life((int) ((120 + r.nextDouble() * 150) * lasting)).delay(3 + (int) (h * 16)).alpha(0.86).colour(h > 0.55 ? 0x262220 : 0x3A3431).rise(0.9).drag(0.955)
					.velocity(new Vec3((r.nextDouble() - 0.5) * 5 * size, (4 + h * 15) * size, (r.nextDouble() - 0.5) * 5 * size).add(drift.scale(0.5))), at.add((r.nextDouble() - 0.5) * 3 * size, 1 + h * 3 * size, (r.nextDouble() - 0.5) * 3 * size));
		}
		sparks(level, at, (int) (46 * size), 21 * size, drift);
		BlockState state = level.getBlockState(BlockPos.containing(at.x, at.y - 0.8, at.z));
		if (!state.isAir()) {
			for (int i = 0; i < 50 * size; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, true, at.x, at.y + 0.6, at.z, (r.nextDouble() - 0.5) * 1.6 * size, 0.4 + r.nextDouble() * 0.9 * size, (r.nextDouble() - 0.5) * 1.6 * size);
		}
	}

	private static void burst(ClientLevel level, Vec3 at, float s, Vec3 v) {
		RandomSource r = level.random;
		Trails.flash(at, 9 * s, 5, 0xFFC880);
		for (int i = 0; i < 5; i++) add(level, new Puff.Builder(fireball).flipbook().glow().size(1.2 * s, 3 * s).life(20).delay(r.nextInt(3)).velocity(v.scale(0.85).add(scatter(r, 5 * s))), at.add(scatter(r, 0.7 * s)));
		for (int i = 0; i < 9; i++) add(level, new Puff.Builder(smoke).size(1.0 * s, 4.6 * s).life(80).alpha(0.75).colour(0x2A2624).velocity(v.scale(0.6).add(scatter(r, 5 * s)).add(UP)), at.add(scatter(r, 0.8 * s)));
		sparks(level, at, (int) (16 * s), 11, v.scale(0.8));
	}

	private static void sparks(ClientLevel level, Vec3 at, int count, double speed, Vec3 drift) {
		RandomSource r = level.random;
		for (int i = 0; i < count; i++) {
			Vec3 d = scatter(r, 1).normalize();
			add(level, new Puff.Builder(spark).glow().still().size(0.10 + r.nextDouble() * 0.12, 0.02).life(26 + r.nextInt(26)).colour(r.nextBoolean() ? 0xFFD9A0 : 0xFFA14A).rise(-15).drag(0.985)
					.velocity(new Vec3(d.x, Math.abs(d.y) + 0.25, d.z).scale(speed * (0.4 + r.nextDouble() * 0.8)).add(drift)), at.add(0, 0.6, 0));
		}
	}
}
