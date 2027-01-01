package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.VoicePayload;
import io.github.boyutov.b2.world.Blasts;
import io.github.boyutov.b2.world.Land;
import io.github.boyutov.b2.world.Mission;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A falling bomb. With a target it steers towards it, as far as its fins allow. */
public class BombEntity extends Entity implements Distant {
	/** Stronger than real gravity: bombs have to land inside the loaded part of the world. */
	private static final double GRAVITY = 20;
	private static final double DRAG = 0.16;
	private static final double STEERING = 15;
	private static final float POWER = 8;

	private final InterpolationHandler interpolation = new InterpolationHandler(this, 2);
	private Vec3 velocity = Vec3.ZERO;
	private Vec3 aim;
	private Entity target;
	private Entity carrier;
	private ServerPlayer owner;
	private boolean done;

	public BombEntity(EntityType<? extends BombEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public void launch(B2Entity from, ServerPlayer by, Vec3 at, Vec3 speed) {
		carrier = from;
		owner = by;
		velocity = speed.add(0, -3, 0);
		snapTo(at.x, at.y, at.z, 0, 0);
		face();
	}

	public void aimAt(Entity entity) {
		target = entity;
		if (entity != null) aim = entity.getBoundingBox().getCenter();
	}

	public void aimAt(Vec3 point) {
		aim = point;
	}

	/** One tick of flight; the bomb sight uses the same function, so what it shows is where the bomb goes. */
	public static Vec3 fall(Vec3 position, Vec3 velocity, Vec3 aim) {
		double dt = 0.05;
		double vx = velocity.x * (1 - DRAG * dt), vy = velocity.y - GRAVITY * dt, vz = velocity.z * (1 - DRAG * dt);
		if (aim != null) {
			Vec3 to = aim.subtract(position);
			double height = -to.y;
			if (height > 0.5 && vy < -1) {
				// time left until the height of the target, then the sideways speed needed to be there
				double t = Math.max(0.12, (-(-vy) + Math.sqrt(vy * vy + 2 * GRAVITY * height)) / GRAVITY);
				double ax = (to.x / t - vx) * 3.2, az = (to.z / t - vz) * 3.2, a = Math.sqrt(ax * ax + az * az), k = a > STEERING ? STEERING / a : 1;
				vx += ax * k * dt;
				vz += az * k * dt;
			}
		}
		return new Vec3(vx, vy, vz);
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
		if (done || tickCount > 1200) {
			discard();
			return;
		}
		if (target != null && target.isAlive()) aim = target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(4));
		Land.keepGoing(level, this);
		Vec3 falling = fall(position(), velocity, aim), from = position(), to = from.add(falling.scale(0.05));
		HitResult hit = Land.sweep(level, from, to, ClipContext.Fluid.NONE, this);
		// the land on which it is going to fall is still on its way
		if (hit.getType() != HitResult.Type.MISS && !Land.below(level, this, POWER * 2)) return;
		velocity = falling;
		if (hit.getType() != HitResult.Type.MISS) to = hit.getLocation();
		HitResult body = ProjectileUtil.getEntityHitResult(level, this, from, to, getBoundingBox().expandTowards(to.subtract(from)).inflate(1), e -> e.isAlive() && e.isPickable() && !e.isSpectator() && !(e instanceof BombEntity) && !(e instanceof FighterEntity f && !f.has(B2Entity.GROUND)) && (tickCount > 25 || e != carrier && e.getVehicle() != carrier), 0.4F);
		if (body != null) {
			hit = body;
			to = body.getLocation();
		}
		setPos(to.x, to.y, to.z);
		setDeltaMovement(velocity.scale(0.05));
		face();
		if (hit.getType() != HitResult.Type.MISS) explode(level);
		else if (tickCount == 14) level.playSound(null, getX(), getY(), getZ(), B2Registry.sound("bomb_fall"), SoundSource.NEUTRAL, 4, 1);
	}

	private void face() {
		double h = velocity.horizontalDistance();
		setYRot((float) (Mth.atan2(-velocity.x, velocity.z) * Mth.RAD_TO_DEG));
		setXRot((float) (-Mth.atan2(velocity.y, h) * Mth.RAD_TO_DEG));
	}

	private void explode(ServerLevel level) {
		done = true;
		Vec3 at = position();
		List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(14), e -> e.isAlive() && e != owner);
		boolean onTarget = aim != null && aim.distanceTo(at) < 7;
		DamageSource source = level.damageSources().explosion(this, owner);
		Blasts.scar(level, at, POWER);
		level.explode(this, source, null, at.x, at.y + 0.3, at.z, POWER, true, Level.ExplosionInteraction.BLOCK);
		Net.blast(level, new BlastPayload(BlastPayload.BOMB, at, 1, Vec3.ZERO));
		boolean building = Mission.blast(level, at);
		int killed = 0;
		for (LivingEntity e : near) if (!e.isAlive()) killed++;
		if (owner != null && !owner.hasDisconnected() && !building && (killed > 0 || onTarget)) ServerPlayNetworking.send(owner, new VoicePayload("hit", killed));
		discard();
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
		out.putDouble("VX", velocity.x);
		out.putDouble("VY", velocity.y);
		out.putDouble("VZ", velocity.z);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		velocity = new Vec3(in.getDoubleOr("VX", 0), in.getDoubleOr("VY", 0), in.getDoubleOr("VZ", 0));
	}
}
