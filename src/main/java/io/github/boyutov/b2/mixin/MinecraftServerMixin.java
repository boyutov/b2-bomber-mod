package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.story.Places;
import io.github.boyutov.b2.story.land.StraitGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The story begins at the airbase and not in the middle of the sea. */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
	@Inject(method = "setInitialSpawn", at = @At("HEAD"), cancellable = true)
	private static void b2$home(ServerLevel level, ServerLevelData data, boolean chest, boolean debug, LevelLoadListener listener, CallbackInfo info) {
		if (!StraitGenerator.of(level)) return;
		data.setSpawn(LevelData.RespawnData.of(level.dimension(), BlockPos.containing(Places.START), Places.START_YAW, 0));
		info.cancel();
	}
}
