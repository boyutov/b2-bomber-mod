package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.world.Blasts;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The interceptor of the missions: smaller and faster than the bomber, and always flown by the game. */
public final class FighterEntity extends B2Entity {
	private static final double[][] BOXES = {
			{-1.9, 1.7, -4.2, 1.9, 3.7, 9.8}, {-1, 1.9, -11, 1, 4.3, -4.2}, {1.9, 2.4, -2, 7.4, 3.2, 7.2}, {-7.4, 2.4, -2, -1.9, 3.2, 7.2}, {1.2, 3, 3.6, 3, 5.7, 8.6}, {-3, 3, 3.6, -1.2, 5.7, 8.6}
	};
	private static final double[][] HULL = {
			{0, 2.6, -11}, {0, 1.8, -2}, {0, 1.8, 3}, {0, 2.0, 9.8}, {7.35, 2.66, 5.5}, {-7.35, 2.66, 5.5}, {2.8, 5.6, 8}, {-2.8, 5.6, 8}, {0, 4.3, -6}
	};

	private final FighterPilot pilot = new FighterPilot(this);
	/** 0 to 2: how quickly it shoots and how well it defends itself. */
	int skill = 1;
	/** Whom it is after. */
	Predicate<ServerPlayer> foes = player -> true;

	public FighterEntity(EntityType<? extends FighterEntity> type, Level level) {
		super(type, level);
		flight.hull = HULL;
		flight.boostSpeed = 99;
		flight.diveSpeed = 97;
	}

	public void instruct(int skill, Predicate<ServerPlayer> foes) {
		this.skill = skill;
		this.foes = foes;
		setAmmo(skill == 2 ? 4 : 3, DECOYS);
	}

	/** Stands on the ground, nose towards {@code yaw}, until {@link #scramble}. */
	public void park(double x, double y, double z, float yaw) {
		setFlags(GEAR | GROUND | OPPONENT);
		place(x, y, z, yaw);
		pilot.park(yaw);
	}

	/** Takes off along its nose. */
	public void scramble(int delay) {
		pilot.scramble(delay);
	}

	/** Circles over a place until {@link #hunt}. */
	public void patrol(Vec3 around, double x, double y, double z, float yaw) {
		sendOff(x, y, z, yaw);
		pilot.patrol(around);
	}

	public void hunt() {
		pilot.hunt();
	}

	/** Breaks off, flies away and disappears once nobody is near. */
	public void leave(Vec3 towards) {
		pilot.leave(towards);
	}

	/** Flying and still after somebody. */
	public boolean hunting() {
		return !isRemoved() && !has(DYING) && pilot.hunting();
	}

	/** Still waiting on the ground. */
	public boolean parked() {
		return !isRemoved() && !has(DYING) && pilot.duty == FighterPilot.Duty.WAIT;
	}

	/** On the ground, but the order to take off has been given. */
	public boolean starting() {
		return parked() && pilot.starting();
	}

	/** Where it is and what it does, for the log. */
	public String describe() {
		return pilot.duty + " " + position() + " " + Math.round(velocity().length()) + " m/s, rockets " + rockets() + ", hull " + Math.round(hull());
	}

	@Override
	protected void glide(ServerLevel level) {
		if (has(DYING)) {
			super.glide(level);
			return;
		}
		pilot.think(level);
		if (isRemoved()) return;
		if (!pilot.onRails()) {
			damageToFlight();
			flight.tick(pilot.controls, terrain);
		}
		follow(level, !flight.onGround);
		set(GEAR, pilot.gearDown());
		if (!pilot.onRails()) impact(level, (float) flight.wheelImpact, (float) flight.hullImpact, flight.hullPoint);
	}

	@Override
	protected void wreck(ServerLevel level, Entity attacker) {
		Blasts.crashSmall(level, this, attacker);
	}

	@Override
	protected double[][] boxes() {
		return BOXES;
	}

	@Override
	public double size() {
		return 0.32;
	}

	@Override
	protected float punch() {
		return skill == 0 ? 0.4F : skill == 1 ? 0.5F : 0.6F;
	}

	/** One rocket is enough. */
	@Override
	protected float frailty() {
		return 2.2F;
	}

	@Override
	protected boolean bursts(float points) {
		return random.nextInt(5) < 2;
	}

	@Override
	public Component title() {
		return getType().getDescription();
	}

	@Override
	public boolean manned() {
		return !has(DYING) && power() > 0.02F;
	}

	/** Nothing solid between the two aircraft. */
	boolean sees(B2Entity other) {
		Vec3 from = toWorld(0, 3, 0), step = other.toWorld(0, 3, 0).subtract(from).scale(1 / 24.0);
		for (int i = 1; i < 24; i++) {
			Vec3 p = from.add(step.scale(i));
			if (LevelTerrain.loaded(level(), (int) Math.floor(p.x), (int) Math.floor(p.z)) && terrain.solid(p.x, p.y, p.z)) return false;
		}
		return true;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		return InteractionResult.PASS;
	}

	@Override
	public ItemStack getPickResult() {
		return ItemStack.EMPTY;
	}
}
