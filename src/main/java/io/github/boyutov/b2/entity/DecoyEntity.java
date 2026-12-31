package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.world.Land;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

/** A bright burning decoy: sinks slowly behind the aircraft that threw it, and rockets like to follow it. */
public final class DecoyEntity extends Entity implements Distant {
	public static final int LIFE = 74;
	private final InterpolationHandler interpolation = new InterpolationHandler(this, 2);
	private Vec3 velocity = Vec3.ZERO;

	public DecoyEntity(EntityType<? extends DecoyEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/** @param motion blocks per second */
	void toss(Vec3 at, Vec3 motion) {
		velocity = motion;
		snapTo(at.x, at.y, at.z, 0, 0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	public void tick() {
		if (!(level() instanceof ServerLevel level)) {
			super.tick();
			interpolation.interpolate();
			return;
		}
		if (Land.below(level, this)) super.tick();
		velocity = new Vec3(velocity.x * 0.955, velocity.y * 0.97 - 0.42, velocity.z * 0.955);
		Vec3 from = position(), to = from.add(velocity.scale(0.05));
		if (tickCount > LIFE || Land.sweep(level, from, to, ClipContext.Fluid.ANY, this).getType() != HitResult.Type.MISS) {
			discard();
			return;
		}
		setPos(to.x, to.y, to.z);
		setDeltaMovement(velocity.scale(0.05));
		Land.keepGoing(level, this);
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
