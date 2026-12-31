package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.world.Land;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** A burning piece of wreckage: flies, tumbles, comes to rest, smokes for a while and crumbles. */
public class DebrisEntity extends Entity implements Distant {
	public static final int LIFE = 20 * 80;
	private static final EntityDataAccessor<Integer> PIECE = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.BOOLEAN);

	private final InterpolationHandler interpolation = new InterpolationHandler(this, 3);
	private Vec3 velocity = Vec3.ZERO;
	/** Tumbling angle on the client, degrees. */
	public float spin, spinOld;

	public DebrisEntity(EntityType<? extends DebrisEntity> type, Level level) {
		super(type, level);
	}

	public void launch(int piece, Vec3 at, Vec3 speed, float yaw) {
		entityData.set(PIECE, piece);
		velocity = speed;
		snapTo(at.x, at.y, at.z, yaw, 0);
	}

	public int piece() {
		return entityData.get(PIECE);
	}

	public boolean landed() {
		return entityData.get(LANDED);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(PIECE, 0).define(LANDED, false);
	}

	@Override
	public void tick() {
		if (!(level() instanceof ServerLevel level)) {
			super.tick();
			interpolation.interpolate();
			spinOld = spin;
			if (!landed()) spin += 9 + getId() % 7 * 3;
			else spin += (Math.round(spin / 180F) * 180F - spin) * 0.35F;
			return;
		}
		boolean here = Land.here(level, getX(), getZ());
		if (tickCount > LIFE - (getId() & 127) || !here && getY() < Land.height(level, getX(), getZ())) {
			discard();
			return;
		}
		if (Land.below(level, this)) super.tick();
		if (landed()) {
			if (here && tickCount % 20 == 0 && level.getBlockState(getBlockPosBelowThatAffectsMyMovement()).isAir()) entityData.set(LANDED, false);
			return;
		}
		velocity = new Vec3(velocity.x * 0.985, velocity.y * 0.99 - 16 * 0.05, velocity.z * 0.985);
		Vec3 before = position(), step = velocity.scale(0.05);
		// the game would look for walls in the land ahead, and wait for it
		if (Land.below(level, this, 1 + step.horizontalDistance())) move(MoverType.SELF, step);
		else setPos(before.add(step));
		Vec3 moved = position().subtract(before).scale(20);
		boolean stopped = Math.abs(moved.y - velocity.y) > 0.5;
		velocity = new Vec3(Math.abs(moved.x - velocity.x) > 0.5 ? -velocity.x * 0.25 : velocity.x, stopped ? -velocity.y * 0.28 : velocity.y, Math.abs(moved.z - velocity.z) > 0.5 ? -velocity.z * 0.25 : velocity.z);
		if (stopped) {
			velocity = new Vec3(velocity.x * 0.55, velocity.y, velocity.z * 0.55);
			if (velocity.lengthSqr() < 4) entityData.set(LANDED, true);
		}
		setDeltaMovement(velocity.scale(0.05));
		Land.keepGoing(level, this);
	}

	/** Also above land that is still missing. */
	@Override
	public boolean isAlwaysTicking() {
		return true;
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

	/** It is never saved, so a chunk that is put away must not take it along. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public double farthest() {
		return 1500;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < farthest() * farthest();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}
}
