package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.world.Land;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The scenery of a scene that plays somewhere else, while the players fly high above the sea: a cabin, a dark room with a radar. It is no land, so it can be
 * taken along, and nobody has to wait for it. Only the camera ever sees it.
 */
public final class SetEntity extends Entity implements Stand, Distant {
	public enum Kind {
		/** Seats beside round windows, and the night behind them. */
		CABIN,
		/** The room below the tower: one desk, one screen. */
		RADAR,
		/** The glass nose of a bomber, with two seats. */
		BOMBER
	}

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(SetEntity.class, EntityDataSerializers.INT);
	/** What the instruments show, a number whose meaning depends on the scenery. */
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(SetEntity.class, EntityDataSerializers.INT);
	/** How unsteady its lamps burn, 0 to 1. */
	private static final EntityDataAccessor<Float> FLICKER = SynchedEntityData.defineId(SetEntity.class, EntityDataSerializers.FLOAT);
	private final InterpolationHandler way = new InterpolationHandler(this, 3);
	private @Nullable Entity with;
	private Vec3 off = Vec3.ZERO;
	/** The client's memory of when the state has changed. */
	public int since, known;

	public SetEntity(EntityType<? extends SetEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(KIND, 0);
		builder.define(STATE, 0);
		builder.define(FLICKER, 0F);
	}

	public Kind kind() {
		return Kind.values()[Mth.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
	}

	public void kind(Kind kind) {
		entityData.set(KIND, kind.ordinal());
	}

	public int state() {
		return entityData.get(STATE);
	}

	public void state(int state) {
		entityData.set(STATE, state);
	}

	public float flicker() {
		return entityData.get(FLICKER);
	}

	public void flicker(float flicker) {
		entityData.set(FLICKER, flicker);
	}

	/** Stays near somebody who flies, so that it never leaves the players. */
	public void with(Entity who, Vec3 off) {
		with = who;
		this.off = off;
		Vec3 at = who.position().add(off);
		snapTo(at.x, at.y, at.z, getYRot(), 0);
	}

	@Override
	public void tick() {
		// it is high up in the air, and the game would wait for the land below it
		if (!(level() instanceof ServerLevel server) || Land.below(server, this)) super.tick();
		if (level() instanceof ServerLevel) {
			if (with != null && !with.isRemoved()) setPos(with.position().add(off));
		} else {
			way.interpolate();
			if (known != state()) {
				known = state();
				since = tickCount;
			}
		}
	}

	@Override
	public InterpolationHandler getInterpolation() {
		return way;
	}

	@Override
	public Quaternionf attitude(float partial) {
		return new Quaternionf().rotationY(Mth.PI - getYRot() * Mth.DEG_TO_RAD);
	}

	@Override
	public Vec3 toWorld(double x, double y, double z, float partial) {
		Vector3f v = attitude(partial).transform(new Vector3f((float) x, (float) y, (float) z));
		return getPosition(partial).add(v.x, v.y, v.z);
	}

	/** It goes on where no land is loaded, and nobody loses sight of it there. */
	@Override
	public boolean isAlwaysTicking() {
		return true;
	}

	@Override
	public double farthest() {
		return 600;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 64 * 64;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}

	/** The story brings its people along; the land that is not needed any more must not keep them. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
