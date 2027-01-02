package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.story.land.Untouched;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Around a flight over the strait there is a lot of land that is only half made. It is thrown away and not saved, see {@link Untouched}. */
@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin {
	@Shadow
	private volatile boolean unsaved;
	@Shadow
	@Final
	protected LevelHeightAccessor levelHeightAccessor;
	@Shadow
	@Final
	protected ChunkPos chunkPos;

	@Inject(method = "tryMarkSaved", at = @At("HEAD"), cancellable = true)
	private void b2$throwAway(CallbackInfoReturnable<Boolean> info) {
		if (unsaved && (Object) this instanceof ProtoChunk && Untouched.again(levelHeightAccessor, chunkPos)) {
			unsaved = false;
			info.setReturnValue(false);
		}
	}
}
