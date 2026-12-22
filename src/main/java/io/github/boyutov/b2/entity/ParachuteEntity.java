package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** The ejection seat: a rocket kick, then a canopy that brings the pilot down gently towards where he looks. */
public class ParachuteEntity extends Entity {
	private static final int OPEN_AFTER = 22;
	private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(ParachuteEntity.class, EntityDataSerializers.BOOLEAN);

	private final InterpolationHandler interpolation = new InterpolationHandler(this, 3);
	private final LevelTerrain terrain;
	private Vec3 velocity = Vec3.ZERO;
	/** How far the canopy has filled, 0..1, on the client. */
	public float canopy, canopyOld;

	public ParachuteEntity(EntityType<? extends ParachuteEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.terrain = new LevelTerrain(level);
	}

	public static void eject(ServerLevel level, ServerPlayer player, B2Entity from, Vec3 speed, Vec3 up) {
		if (player.isRemoved() || !player.isAlive() || player.isPassenger()) return;
		ParachuteEntity seat = new ParachuteEntity(B2Registry.PARACHUTE, level);
		Vec3 at = from.seat(0, 1).add(up.scale(2.2)).add(0, -1.2, 0);
		seat.velocity = speed.scale(0.85).add(up.scale(24));
		seat.snapTo(at.x, at.y, at.z, player.getYRot(), 0);
		level.addFreshEntity(seat);
		// by force: the game refuses to mount anything right after leaving a vehicle or with the sneak key held
		player.startRiding(seat, true, true);
		Net.blast(level, new BlastPayload(BlastPayload.EJECT, at, 1, speed));
	}

	public boolean open() {
		return entityData.get(OPEN);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(OPEN, false);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			interpolation.interpolate();
			canopyOld = canopy;
			if (open()) canopy += (1 - canopy) * 0.16F;
			return;
		}
		Entity rider = getFirstPassenger();
		if (rider == null) {
			discard();
			return;
		}
		if (!open() && tickCount >= OPEN_AFTER) {
			entityData.set(OPEN, true);
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.6F, 0.6F);
		}
		if (open()) {
			double yaw = Math.toRadians(rider.getYRot());
			Vec3 wanted = new Vec3(-Math.sin(yaw) * 5.5, -4.2, Math.cos(yaw) * 5.5);
			velocity = velocity.add(wanted.subtract(velocity).scale(0.075));
			setYRot(rider.getYRot());
		} else {
			velocity = new Vec3(velocity.x * 0.985, velocity.y - 0.9, velocity.z * 0.985);
		}
		Vec3 next = position().add(velocity.scale(0.05));
		if (terrain.solid(next.x, getY() + 1.1, next.z) || terrain.solid(next.x, getY() + 1.9, next.z)) {
			// a wall or a steep slope: slide down along it
			velocity = new Vec3(-velocity.x * 0.2, velocity.y, -velocity.z * 0.2);
			next = position().add(0, velocity.y * 0.05, 0);
		}
		double ground = terrain.surface(next.x, getY() + 1.05, next.z, getY() + 1.1 - next.y);
		if (velocity.y < 0 && ground != FlightModel.Terrain.NONE) {
			setPos(next.x, ground, next.z);
			if (rider instanceof LivingEntity living) living.resetFallDistance();
			ejectPassengers();
			discard();
			return;
		}
		setPos(next.x, next.y, next.z);
		setDeltaMovement(velocity.scale(0.05));
	}

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		move.accept(passenger, getX(), getY(), getZ());
		if (passenger instanceof LivingEntity living) living.resetFallDistance();
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return position();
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
	protected void addAdditionalSaveData(ValueOutput out) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}
}
