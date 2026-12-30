package io.github.boyutov.b2.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.boyutov.b2.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A chest or a vault that changes looks for comparators beside it. When their chunk is still missing the whole server waits for it, and that
 * takes seconds while a fast aircraft keeps it busy. A comparator that is not there has nothing to measure.
 */
@Mixin(Level.class)
public abstract class LevelMixin {
	@WrapOperation(method = "updateNeighbourForOutputSignal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState b2$beside(Level level, BlockPos at, Operation<BlockState> look) {
		return level instanceof ServerLevel server && !Land.here(server, at.getX(), at.getZ()) ? Blocks.AIR.defaultBlockState() : look.call(level, at);
	}
}
