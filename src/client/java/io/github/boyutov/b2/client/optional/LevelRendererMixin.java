package io.github.boyutov.b2.client.optional;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.boyutov.b2.B2Mod;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game hides whatever is above ground that is still being built. A fast aircraft is often there first and would vanish for a moment. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@WrapOperation(method = "extractVisibleEntities", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean b2$ahead(LevelRenderer renderer, BlockPos at, Operation<Boolean> original, @Local Entity entity) {
		return original.call(renderer, at) || B2Mod.ID.equals(EntityType.getKey(entity.getType()).getNamespace());
	}
}
