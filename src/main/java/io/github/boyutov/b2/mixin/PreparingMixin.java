package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.story.Story;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game makes the land around the place where somebody has left the world before it lets him in. The story may go on far away from there, and
 * he would wait for land that he never sees. So he comes in where it goes on.
 */
@Mixin(targets = "net.minecraft.server.network.config.PrepareSpawnTask$Preparing")
public abstract class PreparingMixin {
	@Shadow
	@Final
	private ServerLevel spawnLevel;

	@Shadow
	@Final
	@Mutable
	private CompletableFuture<Vec3> spawnPosition;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void b2$entrance(CallbackInfo ci) {
		Vec3 at = Story.entrance(spawnLevel);
		if (at == null) return;
		spawnPosition.cancel(false);
		spawnPosition = CompletableFuture.completedFuture(at);
	}
}
