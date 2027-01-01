package io.github.boyutov.b2.mixin;

import com.mojang.serialization.Lifecycle;
import io.github.boyutov.b2.story.land.StraitGenerator;
import net.minecraft.core.Registry;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The world of the story is no experiment, although it has only one dimension: the game must not warn of it every time it is opened. */
@Mixin(WorldDimensions.Complete.class)
public abstract class WorldDimensionsMixin {
	@Shadow
	@Final
	private Registry<LevelStem> dimensions;

	@Inject(method = "lifecycle", at = @At("HEAD"), cancellable = true)
	private void b2$known(CallbackInfoReturnable<Lifecycle> info) {
		if (dimensions.getOptional(LevelStem.OVERWORLD).filter(stem -> stem.generator() instanceof StraitGenerator).isPresent()) info.setReturnValue(Lifecycle.stable());
	}
}
