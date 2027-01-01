package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.flight.Airframe;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.world.Blasts;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The fighter BK-52: small, fast and nimble, for one pilot, with a cannon, six rockets and four bombs. Everybody notices it, but it can defend itself.
 * {@link FighterEntity} is the same aircraft in the hands of the enemy, {@link SukhoiEntity} another one that flies with the same controls.
 */
public class JetEntity extends B2Entity {
	private static final double[][] BOXES = {
			{-1.9, 1.7, -4.2, 1.9, 3.7, 9.8}, {-1, 1.9, -11, 1, 4.5, -4.2}, {1.9, 2.4, -2, 7.4, 3.2, 7.2}, {-7.4, 2.4, -2, -1.9, 3.2, 7.2}, {1.2, 3, 3.6, 3, 5.7, 8.6}, {-3, 3, 3.6, -1.2, 5.7, 8.6}
	};
	private static final double[][] RAILS = {{7.44, 2.64, 4.4}, {4.95, 2.24, 3.7}, {3.35, 2.21, 2.9}};
	/** Two in a row under the middle, one under each engine. */
	private static final double[][] RACKS = {{0, 1.62, -2.3}, {0, 1.62, 1.5}, {1.42, 1.42, -1.5}, {-1.42, 1.42, -1.5}};
	private static final double[] MUZZLE = {0.98, 3.0, -5.6}, TIP = {7.4, 2.66, 6.2}, NOZZLE = {0.82, 2.65, 9.7};
	private static final double[] WATCH = {17, 4.1, 22};

	/** Colours: the usual ones, and those of the two countries of the story. */
	public static final int USUAL = 0, NORTH = 1, SOUTH = 2;
	private static final EntityDataAccessor<Integer> PAINT = SynchedEntityData.defineId(JetEntity.class, EntityDataSerializers.INT);

	public JetEntity(EntityType<? extends JetEntity> type, Level level) {
		super(type, level);
		flight.frame = Airframe.FIGHTER;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(PAINT, USUAL);
	}

	public int paint() {
		return entityData.get(PAINT);
	}

	public void paint(int paint) {
		entityData.set(PAINT, paint);
	}

	@Override
	protected double[][] boxes() {
		return BOXES;
	}

	/** Where rockets hang on the right side, those that go first at the beginning; the left side is a mirror image. */
	public double[][] rails() {
		return RAILS;
	}

	/** Where bombs hang. */
	public double[][] pylons() {
		return RACKS;
	}

	/** Mouth of the cannon. */
	public double[] mouth() {
		return MUZZLE;
	}

	/** Rear end of the right wing tip. */
	public double[] tip() {
		return TIP;
	}

	/** End of the right engine. */
	public double[] nozzle() {
		return NOZZLE;
	}

	@Override
	public double size() {
		return 0.32;
	}

	/** Two or three rockets. */
	@Override
	protected float frailty() {
		return 1.5F;
	}

	/** Lighter rockets than those of the bomber. */
	@Override
	protected float punch() {
		return 0.85F;
	}

	@Override
	public int racks() {
		return 0xF;
	}

	@Override
	public int maxRockets() {
		return rails().length * 2;
	}

	@Override
	public int maxRounds() {
		return 150;
	}

	@Override
	public int seats() {
		return 1;
	}

	@Override
	public boolean hasBay() {
		return false;
	}

	@Override
	public boolean stealthy() {
		return false;
	}

	@Override
	protected Vec3 rack(int bit) {
		double[] r = pylons()[bit % pylons().length];
		return new Vec3(r[0], r[1] - 0.3, r[2]);
	}

	@Override
	protected Vec3 rail(int left) {
		double[][] all = rails();
		double[] r = all[all.length - 1 - Math.clamp((left - 1) / 2, 0, all.length - 1)];
		return new Vec3((left & 1) == 1 ? -r[0] : r[0], r[1], r[2]);
	}

	@Override
	public Vec3 muzzle(float partial) {
		double[] m = mouth();
		return toWorld(m[0], m[1], m[2], partial);
	}

	@Override
	public double[] watch() {
		return WATCH;
	}

	@Override
	protected Item item() {
		return B2Registry.JET_ITEM;
	}

	@Override
	protected void wreck(ServerLevel level, Entity attacker) {
		Blasts.crashSmall(level, this, attacker, 1);
	}

	@Override
	public Vec3 eye(int index) {
		return new Vec3(0, 4.08, -6.20);
	}

	@Override
	public Vec3 rearCamera() {
		return null;
	}

	@Override
	public Vec3 seat(int index, float partial) {
		return toWorld(0, 4.02, -5.42, partial);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		if (!has(GROUND)) return toWorld(0, 5.6, -5.5);
		Vec3 beside = toWorld(-2.4, 0.3, -5.6);
		double top = terrain.surface(beside.x, beside.y + 2, beside.z, 5);
		return new Vec3(beside.x, top == FlightModel.Terrain.NONE ? beside.y : top + 0.05, beside.z);
	}
}
