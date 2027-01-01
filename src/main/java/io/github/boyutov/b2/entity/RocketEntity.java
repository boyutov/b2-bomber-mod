package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.VoicePayload;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.world.Blasts;
import io.github.boyutov.b2.world.Land;
import io.github.boyutov.b2.world.Mission;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The rocket of the air combat. A game piece with simple rules: faster than any aircraft, but slow to turn, gone after a few seconds and easy
 * to fool. Without a target it flies straight on to where the nose of the aircraft pointed. After a shot from far away it hurries over the long
 * way, and at an aircraft it is as slow as any other when it arrives, so that everybody has the same time to dodge.
 */
public final class RocketEntity extends Entity implements Distant {
	/** Number of the entity it is after, or -1 when it flies to a place or straight on. */
	private static final EntityDataAccessor<Integer> PREY = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
	/** Ticks until the fuel is gone, also after a shot from far away, and how long it goes on after such a one when it has lost its target. */
	private static final int LIFE = 130, LONG = 340, LOST = 50;
	/** Blocks per tick, those of a rocket in a fight of fighters, which has to be faster than they are, and on the way to something on the ground. */
	private static final double SPEED = 4.4, FAST = 6.4, STEEP = 5;
	/** A shot from farther away than this is a far one, blocks. It gets much faster then, and slows down in time before it is this near to an aircraft. */
	private static final double AWAY = 320, NEAR = 240, CRUISE = 12, SLOWING = 260;
	/** On a long way it flies higher than straight at the target, blocks for each block of distance beyond the first ones, and this much at most. */
	private static final double RISE = 0.09, FLAT = 420, HIGHEST = 120;
	/** Degrees per tick, and those on the way to something on the ground, which cannot dodge. */
	private static final float TURN = 2.4F, SHARP = 3.4F, DOWN = 7;

	private final InterpolationHandler interpolation = new InterpolationHandler(this, 2);
	private Vec3 heading = new Vec3(0, 0, 1);
	private double speed;
	private boolean fast, far;
	private int life = LIFE;
	private B2Entity carrier;
	private ServerPlayer owner;
	/** Only a lesson: it flies and warns like any other, but it does not harm. */
	private boolean lesson, found;
	/** Blocks per tick by which it is pushed out of a bay before it flies on its own. */
	private Vec3 push = Vec3.ZERO;
	/** The place on the ground it flies to, or null, and the way of one that is after nothing. */
	private Vec3 goal, way;

	public RocketEntity(EntityType<? extends RocketEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/**
	 * @param by   the pilot, or null when the training opponent shoots
	 * @param prey what it shall follow, or null
	 * @param goal the place it shall hit when there is nothing to follow, or null
	 * @param way  direction of the nose of the aircraft
	 * @param push how it leaves a bay, blocks per tick
	 */
	public void launch(B2Entity from, ServerPlayer by, Entity prey, Vec3 goal, Vec3 way, Vec3 at, Vec3 motion, Vec3 push) {
		this.push = push;
		this.goal = goal;
		this.way = way;
		carrier = from;
		owner = by;
		entityData.set(PREY, prey == null ? -1 : prey.getId());
		Vec3 target = prey != null ? prey.position() : goal;
		far = target != null && target.distanceTo(at) > AWAY;
		if (far) life = LONG;
		speed = Math.max(1, motion.length() / 20);
		fast = manned(from) || prey instanceof B2Entity other && manned(other);
		heading = motion.lengthSqr() < 1 ? way : motion.normalize();
		snapTo(at.x, at.y, at.z, 0, 0);
		face();
	}

	/** A missile without a charge. */
	public void teach() {
		lesson = true;
	}

	/** It has reached what it was after. */
	public boolean found() {
		return found;
	}

	/** A fighter with a player in it. */
	private static boolean manned(B2Entity a) {
		return a instanceof JetEntity && !(a instanceof FighterEntity);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(PREY, -1);
	}

	public int prey() {
		return entityData.get(PREY);
	}

	/** About how long a rocket needs to an aircraft, seconds. @param closing by how much that comes nearer by itself, m/s */
	public static double time(double distance, double closing) {
		double end = Math.min(distance, NEAR + SLOWING / 2);
		return 0.6 + (distance - end) / Math.max(60, CRUISE * 20 + closing) + end / Math.max(40, FAST * 20 + closing);
	}

	/** About how long it needs to a place on the ground, seconds. */
	public static double time(double distance) {
		return distance > AWAY ? 1.4 + distance / (CRUISE * 20) : 0.6 + distance / (STEEP * 20);
	}

	/** A decoy was thrown: does the rocket fall for it? */
	void tempt(DecoyEntity decoy, float chance) {
		if (random.nextFloat() < chance) entityData.set(PREY, decoy.getId());
	}

	@Override
	public void tick() {
		if (!(level() instanceof ServerLevel level)) {
			super.tick();
			interpolation.interpolate();
			return;
		}
		if (Land.below(level, this)) super.tick();
		// whoever watches a scene cannot get out of its way
		if (Story.watching(level) && level.getEntity(prey()) instanceof B2Entity a && a.getFirstPassenger() instanceof ServerPlayer) {
			discard();
			return;
		}
		// out of fuel
		if (tickCount > life) {
			burst(level);
			return;
		}
		if (tickCount < 7) setPos(position().add(push));
		steer(level);
		speed = Math.min(most(level), speed + (far ? 0.35 : 0.22));
		List<B2Entity> near = Land.aloft(level, B2Entity.class, getBoundingBox().inflate(36), a -> a != carrier && !(carrier instanceof FighterEntity && a instanceof FighterEntity) && !(a.getFirstPassenger() instanceof Player other && spared(other)));
		int steps = Math.max(fast ? 6 : 4, Mth.ceil(speed / 1.1));
		for (int i = 0; i < steps; i++) {
			Vec3 from = position(), to = from.add(heading.scale(speed / steps));
			setPos(to.x, to.y, to.z);
			for (B2Entity aircraft : near) {
				if (aircraft.reach(to) < 1.6) {
					hit(level, aircraft);
					return;
				}
			}
			HitResult wall = Land.sweep(level, from, to, ClipContext.Fluid.ANY, this);
			if (wall.getType() != HitResult.Type.MISS) {
				if (Land.here(level, to.x, to.z)) strike(level, wall.getLocation().subtract(heading.scale(0.3)));
				else burst(level);
				return;
			}
			for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(0.7), e -> e.isAlive() && !e.isSpectator() && e != owner && !(e.getVehicle() instanceof B2Entity))) {
				strike(level, body.getBoundingBox().getCenter());
				return;
			}
		}
		setDeltaMovement(heading.scale(speed));
		face();
		Land.keepGoing(level, this);
	}

	/** The speed that it may have here, blocks per tick. */
	private double most(ServerLevel level) {
		Entity prey = level.getEntity(prey());
		double near = goal != null || prey instanceof LivingEntity ? STEEP : fast ? FAST : SPEED;
		if (!far) return near;
		if (goal != null) return CRUISE;
		return prey == null ? Math.max(near, speed) : Mth.clampedMap(prey.position().distanceTo(position()), NEAR, NEAR + SLOWING, near, CRUISE);
	}

	/** Over the hills on the long way, and straight at it in the end. */
	private Vec3 above(Vec3 to) {
		return far ? to.add(0, Mth.clamp((to.length() - FLAT) * RISE, 0, HIGHEST), 0) : to;
	}

	/** A friend, or everybody where players must not fight. */
	private boolean spared(Player other) {
		return owner != null && other != owner && !owner.canHarmPlayer(other);
	}

	/** Turns towards the prey, a few degrees per tick, until it gets away. */
	private void steer(ServerLevel level) {
		if (prey() < 0) {
			// first it comes out from under the aircraft, then it goes its way
			if (goal != null && tickCount > 5) {
				Vec3 to = goal.subtract(position());
				if (to.lengthSqr() < 4 || to.normalize().dot(heading) < 0) goal = null;
				else turn(above(to).normalize(), DOWN);
			} else if (goal == null && way != null && tickCount > 2 && tickCount < 40) {
				turn(way, fast ? SHARP : TURN);
			}
			return;
		}
		if (tickCount < 6) return;
		Entity prey = level.getEntity(prey());
		if (prey == null || !prey.isAlive()) {
			lose();
			return;
		}
		Vec3 to = (prey instanceof B2Entity aircraft ? aircraft.toWorld(0, 3, 0) : prey.getBoundingBox().getCenter()).subtract(position());
		double distance = to.length();
		if (prey instanceof DecoyEntity && distance < 6) {
			prey.discard();
			burst(level);
			return;
		}
		Vec3 wanted = above(to).normalize();
		double angle = Math.toDegrees(Math.acos(Mth.clamp(wanted.dot(heading), -1, 1)));
		if (angle > 95 || prey instanceof B2Entity aircraft && shakenOff(aircraft, distance)) lose();
		else turn(wanted, prey instanceof LivingEntity ? DOWN : fast ? SHARP : TURN);
	}

	/** Straight on from here. */
	private void lose() {
		entityData.set(PREY, -1);
		goal = way = null;
		if (far) life = Math.min(life, tickCount + LOST);
	}

	/** @param most degrees */
	private void turn(Vec3 wanted, float most) {
		double angle = Math.toDegrees(Math.acos(Mth.clamp(wanted.dot(heading), -1, 1)));
		heading = angle <= most ? wanted : heading.lerp(wanted, most / angle).normalize();
	}

	/** The end of the way on the ground, on a wall or at something that stands in it. */
	private void strike(ServerLevel level, Vec3 at) {
		// a few steps beside somebody on the ground is near enough
		if (level.getEntity(prey()) instanceof LivingEntity body && body.distanceToSqr(at) < 25) at = body.getBoundingBox().getCenter();
		List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(6), e -> e.isAlive() && e != owner);
		Blasts.scar(level, at, 3);
		level.explode(this, level.damageSources().explosion(this, owner), null, at.x, at.y, at.z, 3, false, Level.ExplosionInteraction.BLOCK);
		Net.blast(level, new BlastPayload(BlastPayload.SECONDARY, at, 0.72F, Vec3.ZERO));
		int killed = (int) near.stream().filter(e -> !e.isAlive()).count();
		if (owner != null && !Mission.rocket(level, at) && killed > 0 && !owner.hasDisconnected()) ServerPlayNetworking.send(owner, new VoicePayload("hit", killed));
		discard();
	}

	/** A hard turn or a barrel roll shakes a near rocket off, most easily when it leads across the rocket's path. About every second one, if the pilot begins in time. */
	private boolean shakenOff(B2Entity aircraft, double distance) {
		if (distance > 100 || !aircraft.dodges()) return false;
		double across = 1 - Math.abs(aircraft.velocity().normalize().dot(heading));
		return random.nextFloat() < 0.028F + 0.06F * across;
	}

	private void hit(ServerLevel level, B2Entity aircraft) {
		Vec3 at = position();
		found = true;
		if (lesson) {
			burst(level);
			return;
		}
		Net.blast(level, new BlastPayload(BlastPayload.ROCKET, at, 1, aircraft.velocity().scale(0.7)));
		aircraft.struck(level, at, owner, carrier);
		if (owner != null && !owner.hasDisconnected()) ServerPlayNetworking.send(owner, new VoicePayload(aircraft.isAlive() && !aircraft.has(B2Entity.DYING) ? "hit" : "splash", 0));
		discard();
	}

	private void burst(ServerLevel level) {
		Net.blast(level, new BlastPayload(BlastPayload.BURST, position(), 1.1F, heading.scale(speed * 5)));
		discard();
	}

	private void face() {
		setYRot((float) (Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG));
		setXRot((float) (-Mth.atan2(heading.y, heading.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public InterpolationHandler getInterpolation() {
		return interpolation;
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	/** Also above land that is still missing. */
	@Override
	public boolean isAlwaysTicking() {
		return true;
	}

	/** It is never saved, so a chunk that is put away must not take it along. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}
}
