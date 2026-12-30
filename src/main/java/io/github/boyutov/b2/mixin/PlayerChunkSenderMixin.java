package io.github.boyutov.b2.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.boyutov.b2.world.Course;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Loaded chunks go to a player one after the other, the nearest ones first. For the pilot of a fast aircraft the land that he is about to reach comes first, and at once. */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
	@Shadow
	@Final
	private LongSet pendingChunks;
	@Shadow
	@Final
	private boolean memoryConnection;
	@Shadow
	private float desiredChunksPerTick;
	@Shadow
	private float batchQuota;

	@ModifyExpressionValue(method = "sendNextChunks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
	private ChunkPos b2$ahead(ChunkPos here, ServerPlayer player) {
		return Course.ahead(player, here);
	}

	/** How many chunks may go in this tick. The game or other mods spread them over seconds so that the picture runs smoothly, but the land below a fast aircraft is gone by then. */
	@ModifyVariable(method = "sendNextChunks", at = @At("STORE"), ordinal = 0)
	private float b2$urgent(float most, ServerPlayer player) {
		// a friend's connection gets no more than it has said it can take
		float urgent = Math.min(Course.urgent(player, pendingChunks), memoryConnection ? Course.AT_ONCE : Math.min(Course.AT_ONCE, desiredChunksPerTick));
		if (urgent <= most) return most;
		batchQuota = Math.max(batchQuota, urgent);
		return urgent;
	}
}
