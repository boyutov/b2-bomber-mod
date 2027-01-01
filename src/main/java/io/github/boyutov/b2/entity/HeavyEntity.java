package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import java.util.function.Consumer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The aircraft of the story in which no player sits: the airliner of the delegation, the bombers of the south, and one without a cockpit. */
public final class HeavyEntity extends B2Entity implements Puppet {
	public enum Kind {
		LINER(0.72, 0.5F, new double[][] {{-1.9, 1.1, -17, 1.9, 5, 16}, {1.9, 1.6, -3, 16.5, 2.6, 6}, {-16.5, 1.6, -3, -1.9, 2.6, 6}, {-0.4, 5, 10, 0.4, 10.6, 16}}),
		NEMO(0.4, 1, new double[][] {{-2, 1.2, -6, 2, 2.6, 4}, {-8.5, 1.4, -1, 8.5, 2.2, 4.5}}),
		RAIDER(0.66, 1.3F, new double[][] {{-1.5, 1.2, -14, 1.5, 4.2, 13}, {1.5, 2.6, -4, 14, 3.6, 6}, {-14, 2.6, -4, -1.5, 3.6, 6}, {-0.4, 4, 8, 0.4, 9, 13}});

		final double size;
		final float frailty;
		final double[][] boxes;

		Kind(double size, float frailty, double[][] boxes) {
			this.size = size;
			this.frailty = frailty;
			this.boxes = boxes;
		}
	}

	/** The doors of the one without a cockpit, and the cold light behind them. */
	private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(HeavyEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> SEEN = SynchedEntityData.defineId(HeavyEntity.class, EntityDataSerializers.BOOLEAN);
	private final Autopilot auto = new Autopilot(this);
	private final Kind kind;
	private boolean safe;
	/** How far the doors are open, for the picture. */
	public float doors, doorsOld;
	/** What the script wants to do when it has been shot down. */
	private @Nullable Consumer<Entity> fate;

	public HeavyEntity(EntityType<? extends HeavyEntity> type, Level level, Kind kind) {
		super(type, level);
		this.kind = kind;
		auto.limits(30, 105, 17);
		safe = kind != Kind.RAIDER;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SEEN, true);
		builder.define(OPEN, false);
	}

	@Override
	public void tick() {
		super.tick();
		doorsOld = doors;
		doors += Mth.clamp((open() ? 1 : 0) - doors, -0.05F, 0.03F);
	}

	public Kind kind() {
		return kind;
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
		return kind == Kind.LINER ? Who.CAPTAIN : null;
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
		return false;
	}

	@Override
	public void doom() {
		safe = false;
		if (level() instanceof ServerLevel level && !wrecked()) damage(level, 59 / frailty(), 0);
		if (level() instanceof ServerLevel level && !wrecked()) damage(level, 59 / frailty(), 0);
	}

	public boolean open() {
		return entityData.get(OPEN);
	}

	public void setOpen(boolean open) {
		entityData.set(OPEN, open);
	}

	/** Whether the radar shows it. */
	public void seen(boolean seen) {
		entityData.set(SEEN, seen);
	}

	@Override
	public boolean unseen() {
		return !entityData.get(SEEN);
	}

	@Override
	public boolean hostile() {
		return kind == Kind.RAIDER;
	}

	@Override
	protected double[][] boxes() {
		return kind == null ? Kind.NEMO.boxes : kind.boxes;
	}

	@Override
	public double size() {
		return kind.size;
	}

	@Override
	protected float frailty() {
		return kind.frailty;
	}

	@Override
	public int racks() {
		return 0;
	}

	@Override
	public int maxRockets() {
		return 0;
	}

	@Override
	public boolean hasBay() {
		return false;
	}

	@Override
	public boolean stealthy() {
		return kind == Kind.NEMO;
	}

	@Override
	public Vec3 rearCamera() {
		return null;
	}

	@Override
	public boolean manned() {
		return kind != Kind.NEMO;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		return InteractionResult.PASS;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return false;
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
}
