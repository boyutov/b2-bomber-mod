package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.VoicePayload;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The rocket of the air combat. A game piece with simple rules: faster than any aircraft, but slow to turn, gone after a few seconds and easy to fool. */
public final class RocketEntity extends Entity {
	/** Number of the entity it is after, or -1. */
	private static final EntityDataAccessor<Integer> PREY = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
	/** Ticks until the fuel is gone. */
	private static final int LIFE = 130;
	/** Blocks per tick, and those of a rocket in a fight of fighters: it has to be faster than they are. */
	private static final double SPEED = 4.4, FAST = 6.4;
	/** Degrees per tick. */
	private static final float TURN = 2.4F, SHARP = 3.4F;

	private final InterpolationHandler interpolation = new InterpolationHandler(this, 2);
	private Vec3 heading = new Vec3(0, 0, 1);
	private double speed;
	private boolean fast;
	private B2Entity carrier;
	private ServerPlayer owner;
	/** Blocks per tick by which it is pushed out of a bay before it flies on its own. */
	private Vec3 push = Vec3.ZERO;

	public RocketEntity(EntityType<? extends RocketEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/** @param by the pilot, or null when the training opponent shoots, @param push how it leaves a bay, blocks per tick */
	public void launch(B2Entity from, ServerPlayer by, B2Entity prey, Vec3 at, Vec3 motion, Vec3 push) {
		this.push = push;
		carrier = from;
		owner = by;
		entityData.set(PREY, prey.getId());
		speed = Math.max(1, motion.length() / 20);
		fast = manned(from) || manned(prey);
		heading = motion.lengthSqr() < 1 ? prey.position().subtract(at).normalize() : motion.normalize();
		snapTo(at.x, at.y, at.z, 0, 0);
		face();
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

	/** A decoy was thrown: does the rocket fall for it? */
	void tempt(DecoyEntity decoy, float chance) {
		if (random.nextFloat() < chance) entityData.set(PREY, decoy.getId());
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			interpolation.interpolate();
			return;
		}
		// out of fuel, or at the edge of the loaded world
		if (tickCount > LIFE || !LevelTerrain.loaded(level, Mth.floor(getX() + heading.x * 16), Mth.floor(getZ() + heading.z * 16))) {
			burst(level);
			return;
		}
		if (tickCount < 7) setPos(position().add(push));
		steer(level);
		speed = Math.min(fast ? FAST : SPEED, speed + 0.22);
		List<B2Entity> near = level.getEntitiesOfClass(B2Entity.class, getBoundingBox().inflate(36), a -> (a != carrier || tickCount > 40) && !(carrier instanceof FighterEntity && a instanceof FighterEntity));
		int steps = fast ? 6 : 4;
		for (int i = 0; i < steps; i++) {
			Vec3 from = position(), to = from.add(heading.scale(speed / steps));
			setPos(to.x, to.y, to.z);
			for (B2Entity aircraft : near) {
				if (aircraft.reach(to) < 1.6) {
					hit(level, aircraft);
					return;
				}
			}
			if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this)).getType() != HitResult.Type.MISS) {
				level.explode(this, level.damageSources().explosion(this, owner), null, from.x, from.y, from.z, 2.5F, false, Level.ExplosionInteraction.BLOCK);
				burst(level);
				return;
			}
		}
		setDeltaMovement(heading.scale(speed));
		face();
		LevelTerrain.keepGoing(level, this);
	}

	/** Turns towards the prey, a few degrees per tick, until it gets away. */
	private void steer(ServerLevel level) {
		if (prey() < 0 || tickCount < 6) return;
		Entity prey = level.getEntity(prey());
		if (prey == null || !prey.isAlive()) {
			entityData.set(PREY, -1);
			return;
		}
		Vec3 to = (prey instanceof B2Entity aircraft ? aircraft.toWorld(0, 3, 0) : prey.position()).subtract(position());
		double distance = to.length();
		if (prey instanceof DecoyEntity && distance < 6) {
			prey.discard();
			burst(level);
			return;
		}
		Vec3 wanted = to.normalize();
		double angle = Math.toDegrees(Math.acos(Mth.clamp(wanted.dot(heading), -1, 1)));
		if (angle > 95 || prey instanceof B2Entity aircraft && shakenOff(aircraft, distance)) entityData.set(PREY, -1);
		else {
			float most = fast ? SHARP : TURN;
			heading = angle <= most ? wanted : heading.lerp(wanted, most / angle).normalize();
		}
	}

	/** A hard turn or a barrel roll shakes a near rocket off, most easily when it leads across the rocket's path. About every second one, if the pilot begins in time. */
	private boolean shakenOff(B2Entity aircraft, double distance) {
		if (distance > 100 || !aircraft.dodges()) return false;
		double across = 1 - Math.abs(aircraft.velocity().normalize().dot(heading));
		return random.nextFloat() < 0.028F + 0.06F * across;
	}

	private void hit(ServerLevel level, B2Entity aircraft) {
		Vec3 at = position();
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

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 500.0 * 500.0;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}
}
