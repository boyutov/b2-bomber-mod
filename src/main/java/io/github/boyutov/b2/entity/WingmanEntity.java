package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The BK-52 of somebody from the story. */
public final class WingmanEntity extends JetEntity implements Puppet {
	private static final EntityDataAccessor<Integer> SIGN = SynchedEntityData.defineId(WingmanEntity.class, EntityDataSerializers.INT);
	private final Autopilot auto = new Autopilot(this);
	private boolean safe = true;
	private boolean open;
	/** Nobody sits in it, and it is there to be shot at. */
	private boolean target;

	public WingmanEntity(EntityType<? extends WingmanEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SIGN, 0);
	}

	@Override
	public Autopilot auto() {
		return auto;
	}

	@Override
	protected boolean follows() {
		return auto.follows();
	}

	@Override
	public @Nullable Who sign() {
		int n = entityData.get(SIGN);
		return n == 0 ? null : Who.values()[n - 1];
	}

	public void sign(@Nullable Who who) {
		entityData.set(SIGN, who == null ? 0 : who.ordinal() + 1);
	}

	/** The canopy stands open, and nobody is in it. */
	public void open(boolean open) {
		this.open = open;
	}

	@Override
	public void spare(boolean safe) {
		this.safe = safe;
	}

	@Override
	protected boolean vulnerable() {
		return !safe;
	}

	@Override
	protected boolean opens() {
		return open;
	}

	@Override
	public void doom() {
		safe = false;
		if (level() instanceof ServerLevel level && !wrecked()) damage(level, 59 / frailty(), 0);
		if (level() instanceof ServerLevel level && !wrecked()) damage(level, 59 / frailty(), 0);
	}

	@Override
	public boolean manned() {
		return !open && !has(DYING);
	}

	public void target(boolean target) {
		this.target = target;
		safe = !target;
	}

	@Override
	public boolean hostile() {
		return target;
	}

	@Override
	protected void glide(ServerLevel level) {
		if (has(DYING)) {
			super.glide(level);
			return;
		}
		if (!Story.held(level)) auto.tick(level);
		follow(level, false);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		return InteractionResult.PASS;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return false;
	}
}
