package io.github.boyutov.b2.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Stands in the middle of the enemy base and tells the games of the players where it is and which buildings are left. They draw it as long as its
 * real blocks are too far away. It does nothing else.
 */
public final class OutpostEntity extends Entity implements Distant {
	private static final EntityDataAccessor<BlockPos> ORIGIN = SynchedEntityData.defineId(OutpostEntity.class, EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Direction> ALONG = SynchedEntityData.defineId(OutpostEntity.class, EntityDataSerializers.DIRECTION);
	/** One bit for each building that has fallen. */
	private static final EntityDataAccessor<Integer> FALLEN = SynchedEntityData.defineId(OutpostEntity.class, EntityDataSerializers.INT);
	/** What the levelled ground is made of, and the colour of the grass there or -1. */
	private static final EntityDataAccessor<BlockState> TURF = SynchedEntityData.defineId(OutpostEntity.class, EntityDataSerializers.BLOCK_STATE);
	private static final EntityDataAccessor<Integer> GRASS = SynchedEntityData.defineId(OutpostEntity.class, EntityDataSerializers.INT);

	public OutpostEntity(EntityType<? extends OutpostEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	/** @param origin the surface in the middle of the runway, @param along its direction */
	public void found(BlockPos origin, Direction along, BlockState turf, int grass) {
		entityData.set(ORIGIN, origin);
		entityData.set(ALONG, along);
		entityData.set(TURF, turf);
		entityData.set(GRASS, grass);
	}

	/** @param part number of the building in the drawing */
	public void fell(int part) {
		entityData.set(FALLEN, fallen() | 1 << part);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ORIGIN, BlockPos.ZERO).define(ALONG, Direction.EAST).define(FALLEN, 0).define(TURF, Blocks.GRASS_BLOCK.defaultBlockState()).define(GRASS, -1);
	}

	public BlockPos origin() {
		return entityData.get(ORIGIN);
	}

	public Direction along() {
		return entityData.get(ALONG);
	}

	public int fallen() {
		return entityData.get(FALLEN);
	}

	public BlockState turf() {
		return entityData.get(TURF);
	}

	public int grass() {
		return entityData.get(GRASS);
	}

	@Override
	public void tick() {
	}

	/** Known to the players although no land is loaded there. */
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
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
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
