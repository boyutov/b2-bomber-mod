package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.flight.Airframe;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.world.Watch;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The interceptor of the missions: the fighter, always flown by the game. */
public final class FighterEntity extends JetEntity {
	/** Ticks without a shot after a mission has gone on: whoever comes back has to look around first. */
	public static final int GRACE = 200;
	private final FighterPilot pilot = new FighterPilot(this);
	/** 0 to 2: how quickly it shoots and how well it defends itself. */
	int skill = 1;
	/** Whom it is after. */
	Predicate<ServerPlayer> foes = player -> true;
	/** Rockets that it carries when the base has filled it up. */
	private int full = 3;
	/** Only for practice: belongs to no base, and waits in the air for whoever takes off. */
	private boolean practice;
	private int alone;

	public FighterEntity(EntityType<? extends FighterEntity> type, Level level) {
		super(type, level);
		flight.frame = Airframe.INTERCEPTOR;
	}

	public void instruct(int skill, Predicate<ServerPlayer> foes) {
		this.skill = skill;
		this.foes = foes;
		full = skill == 2 ? 4 : 3;
		setAmmo(full, DECOYS);
	}

	/**
	 * Stands on the ground, nose towards {@code yaw}, until {@link #scramble}.
	 *
	 * @param base where it returns to
	 */
	public void park(Vec3 at, float yaw, Vec3 base) {
		setFlags(GEAR | GROUND | OPPONENT);
		flight.stop();
		flight.power = 0;
		place(at.x, at.y, at.z, yaw);
		pilot.park(yaw, base);
	}

	/** What is needed to go on with it when the world is opened again, or null when it is of no use any more. */
	public @Nullable CompoundTag write() {
		if (isRemoved() || has(DYING) || pilot.task() < 0) return null;
		TagValueOutput out = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
		addAdditionalSaveData(out);
		CompoundTag t = out.buildResult();
		t.store("At", Vec3.CODEC, position());
		t.putFloat("Yaw", getYRot());
		t.putInt("Task", pilot.task());
		t.putBoolean("Eager", pilot.eager());
		t.putBoolean("Spent", pilot.spent());
		return t;
	}

	/** Goes on with one that has been written down. @param stand, yaw where it waits if it was on the ground, @param base middle of its base */
	public void resume(CompoundTag t, Vec3 stand, float yaw, Vec3 base) {
		ValueInput in = TagValueInput.create(ProblemReporter.DISCARDING, registryAccess(), t);
		int task = t.getIntOr("Task", 0);
		if (task == 0) {
			readAdditionalSaveData(in);
			park(stand, yaw, base);
			if (t.getBooleanOr("Eager", false)) scramble(40);
		} else {
			Vec3 at = t.read("At", Vec3.CODEC).orElse(base.add(0, 120, 0));
			patrol(base, at.x, Math.max(at.y, base.y + 30), at.z, t.getFloatOr("Yaw", yaw));
			// as fast and as steep as it was
			readAdditionalSaveData(in);
			if (task == 2) hunt();
		}
		pilot.exhaust(t.getBooleanOr("Spent", false));
		pilot.spare(GRACE);
	}

	/** Takes off along its nose. */
	public void scramble(int delay) {
		pilot.scramble(delay);
	}

	/** Goes for every aircraft with a player in it, gets new rockets by itself and flies away when nobody is here any more. */
	public void practise(Vec3 around, double x, double y, double z, float yaw) {
		practice = true;
		patrol(around, x, y, z, yaw);
	}

	private void wait(ServerLevel level) {
		if (tickCount % 260 == 0) supply();
		if (tickCount % 20 != 0) return;
		if (patrolling() && ready() && pilot.sees(level)) hunt();
		alone = Watch.watched(level, position(), 700) ? 0 : alone + 1;
		if (alone > 60) discard();
	}

	/** Circles over a place until {@link #hunt}. */
	public void patrol(Vec3 around, double x, double y, double z, float yaw) {
		sendOff(x, y, z, yaw);
		pilot.patrol(around);
	}

	public void hunt() {
		pilot.hunt();
	}

	/** Breaks off, flies back to the base and waits there. */
	public void goBack() {
		pilot.goBack();
	}

	/** Breaks off, flies away and disappears once nobody can see it. */
	public void leave(Vec3 towards) {
		pilot.leave(towards);
	}

	/** The same, but from the ground too: there is no base for it any more. */
	public void dismiss(Vec3 towards) {
		pilot.dismiss(towards);
	}

	/** Comes down from its circles and rolls to a place on the runway. */
	public void land(ServerLevel level, Vec3 spot, float yaw, Vec3 base) {
		pilot.land(level, spot, yaw, base);
	}

	/** On the way down to the runway, or still rolling on it. */
	public boolean landing() {
		return !isRemoved() && !has(DYING) && pilot.duty == FighterPilot.Duty.LAND;
	}

	/** Waits in the air or on the ground, and is able to fight. */
	public boolean ready() {
		return !isRemoved() && !has(DYING) && pilot.ready();
	}

	/** Has no rockets left, or is still being filled up. */
	public boolean spent() {
		return pilot.spent();
	}

	/** The base has another rocket for it. */
	public void supply() {
		pilot.supply(full);
	}

	/** Circling over the base, on the way there, or coming down to it. */
	public boolean patrolling() {
		return landing() || !isRemoved() && !has(DYING) && pilot.duty == FighterPilot.Duty.PATROL;
	}

	/** Whether the runway is whole from here on. */
	public boolean mayUse(Vec3 from, float yaw) {
		return pilot.whole(from, FighterPilot.direction(yaw));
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
		if (practice) wait(level);
		if (!isRemoved()) pilot.think(level);
		if (isRemoved()) return;
		if (!pilot.onRails()) {
			damageToFlight();
			flight.tick(pilot.controls, terrain);
		}
		follow(level, !flight.onGround);
		set(GEAR, pilot.gearDown());
		set(CHUTE, pilot.braking());
		if (!pilot.onRails()) impact(level, (float) flight.wheelImpact, (float) flight.hullImpact, flight.hullPoint);
	}

	/** It is never saved, so a chunk that is put away must not take it along. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected float punch() {
		return skill == 0 ? 0.4F : skill == 1 ? 0.5F : 0.6F;
	}

	/** Hit so badly that it falls: the story wants it. */
	public void doom() {
		if (level() instanceof ServerLevel level && !wrecked()) damage(level, 100 / frailty(), 0);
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
		return practice ? Component.translatable("b2.message.opponent_name") : getType().getDescription();
	}

	@Override
	public boolean manned() {
		return !has(DYING) && power() > 0.02F;
	}

	@Override
	public boolean hostile() {
		return true;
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
