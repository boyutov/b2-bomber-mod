package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.world.Land;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** The ejection seat: a rocket kick, then a canopy that brings the pilot down gently towards where he looks. While he holds the sneak key it stays folded and he falls, until the ground is near. */
public class ParachuteEntity extends Entity implements Distant {
	private static final int OPEN_AFTER = 22;
	/** Sinking under the full and under the folded canopy, blocks per second, and how many blocks above the ground it fills again. */
	private static final double GENTLE = 5.5, FAST = 26, NEAR = 17;
	private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(ParachuteEntity.class, EntityDataSerializers.BOOLEAN), FOLDED = SynchedEntityData.defineId(ParachuteEntity.class, EntityDataSerializers.BOOLEAN);

	private final InterpolationHandler interpolation = new InterpolationHandler(this, 3);
	private final LevelTerrain terrain;
	private Vec3 velocity = Vec3.ZERO;
	/** The pilot has found out that he can fall faster. */
	private boolean known;
	/** On the client: how far the canopy has filled, 0..1, and the speed in blocks per second. */
	public float canopy, canopyOld, speed;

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

	/** Comes down with somebody who has just got out. */
	public void drift(Vec3 at, Vec3 speed) {
		velocity = speed.scale(0.4).add(0, 9, 0);
		snapTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
	}

	public boolean open() {
		return entityData.get(OPEN);
	}

	private boolean folded() {
		return entityData.get(FOLDED);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(OPEN, false);
		builder.define(FOLDED, false);
	}

	@Override
	public void tick() {
		if (!(level() instanceof ServerLevel server) || Land.below(server, this)) super.tick();
		if (!(level() instanceof ServerLevel level)) {
			Vec3 before = position();
			interpolation.interpolate();
			speed += ((float) position().distanceTo(before) * 20 - speed) * 0.25F;
			canopyOld = canopy;
			if (open()) canopy += folded() ? (0.16F - canopy) * 0.3F : (1 - canopy) * 0.16F;
			return;
		}
		Entity rider = getFirstPassenger();
		if (rider == null) {
			discard();
			return;
		}
		if (!open() && tickCount >= OPEN_AFTER) {
			entityData.set(OPEN, true);
			flap(level);
		}
		if (open()) {
			boolean near = !LevelTerrain.loaded(level, getBlockX(), getBlockZ()) || terrain.surface(getX(), getY() + 1, getZ(), NEAR + 1) != FlightModel.Terrain.NONE, fold = !near && rider instanceof ServerPlayer pilot && pilot.getLastClientInput().shift();
			if (fold != folded()) {
				entityData.set(FOLDED, fold);
				known = true;
				if (!fold) flap(level);
			}
			if (!known && !near && (tickCount == OPEN_AFTER || tickCount % 90 == 0 && tickCount < 400) && rider instanceof ServerPlayer player) player.displayClientMessage(Component.translatable("b2.message.fall", Component.keybind("key.sneak")), true);
			double yaw = Math.toRadians(rider.getYRot()), ahead = fold ? 3 : 6;
			Vec3 wanted = new Vec3(-Math.sin(yaw) * ahead, fold ? -FAST : -GENTLE, Math.cos(yaw) * ahead);
			// the folded canopy fills quickly, so that the ground is met gently in any case
			velocity = velocity.add(wanted.subtract(velocity).scale(fold ? 0.1 : velocity.y < -GENTLE - 2 ? 0.17 : 0.075));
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
		if (next.y < Land.height(level, next.x, next.z) && !Land.here(level, next.x, next.z)) {
			// down where the land has not been made yet: a player waits for it, and nobody sees what becomes of anybody else
			if (!(rider instanceof Player)) {
				rider.discard();
				discard();
			}
			return;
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

	private void flap(ServerLevel level) {
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.6F, 0.6F);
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

	/** Also above land that is still missing, and before the eyes of those who are far away. */
	@Override
	public boolean isAlwaysTicking() {
		return true;
	}

	@Override
	public double farthest() {
		return 2000;
	}

	/** The size of the seat says nothing about that of the canopy. */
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
