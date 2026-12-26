package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.flight.Airframe;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.world.Blasts;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Su-57. Everything it carries hangs inside: bombs in the front bay, four rockets in the bay behind it, one more under the root of each
 * wing. With its doors shut and its wheels up it is noticed nearly as late as the bomber. Its nozzles turn.
 */
public final class SukhoiEntity extends JetEntity {
	private static final double[][] BOXES = {
			{-1, 1.6, -11.4, 1, 3.7, -3.6}, {-3.1, 1.25, -3.6, 3.1, 3.05, 6.4}, {3.1, 2, -1.4, 7.1, 2.6, 5}, {-7.1, 2, -1.4, -3.1, 2.6, 5}, {-5, 1.7, 4.2, 5, 2.7, 8.6}, {2.2, 2.6, 3.2, 3.5, 4.7, 6.4}, {-3.5, 2.6, 3.2, -2.2, 4.7, 6.4}
	};
	private static final double[][] RAILS = {{0.235, 2.04, 3.15}, {0.235, 2.37, 3.15}, {2.70, 2.06, -0.55}};
	private static final double[][] RACKS = {{0.235, 2.08, -2.62}, {0.235, 2.08, -0.5}, {-0.235, 2.08, -2.62}, {-0.235, 2.08, -0.5}};
	private static final double[] MUZZLE = {1.02, 2.52, -5.7}, TIP = {7.05, 2.3, 4.2}, NOZZLE = {1.444, 2.27, 7.4}, WATCH = {17, 3.7, 22};

	public SukhoiEntity(EntityType<? extends SukhoiEntity> type, Level level) {
		super(type, level);
		flight.frame = Airframe.SUKHOI;
	}

	@Override
	protected double[][] boxes() {
		return BOXES;
	}

	@Override
	public double[][] rails() {
		return RAILS;
	}

	@Override
	public double[][] pylons() {
		return RACKS;
	}

	@Override
	public double[] mouth() {
		return MUZZLE;
	}

	@Override
	public double[] tip() {
		return TIP;
	}

	@Override
	public double[] nozzle() {
		return NOZZLE;
	}

	@Override
	public boolean internal() {
		return true;
	}

	@Override
	public boolean stealthy() {
		return !has(BAY) && !has(GEAR) && !has(AFT) && !has(FLANK);
	}

	@Override
	public double echo() {
		return 1.25;
	}

	@Override
	public double[] watch() {
		return WATCH;
	}

	@Override
	protected Item item() {
		return B2Registry.SUKHOI_ITEM;
	}

	@Override
	protected void wreck(ServerLevel level, Entity attacker) {
		Blasts.crashSmall(level, this, attacker, 2);
	}

	@Override
	public Vec3 view(int index, float partial) {
		return toWorld(0, 3.30, -6.98, partial);
	}

	@Override
	public Vec3 seat(int index, float partial) {
		return toWorld(0, 3.24, -6.66, partial);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		if (!has(GROUND)) return toWorld(0, 4.9, -6.8);
		Vec3 beside = toWorld(-2.3, 0.3, -7);
		double top = terrain.surface(beside.x, beside.y + 2, beside.z, 5);
		return new Vec3(beside.x, top == FlightModel.Terrain.NONE ? beside.y : top + 0.05, beside.z);
	}
}
