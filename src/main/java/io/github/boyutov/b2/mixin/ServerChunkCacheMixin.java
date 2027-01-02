package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.story.Story;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Whoever comes into the story high in the air does not have to wait for the ground. */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	ServerLevel level;

	@ModifyVariable(method = "addTicketAndLoadWithRadius", at = @At("HEAD"), argsOnly = true)
	private int b2$little(int radius, TicketType type, ChunkPos middle) {
		return type == TicketType.PLAYER_SPAWN && Story.aloft(level) ? 0 : radius;
	}
}
