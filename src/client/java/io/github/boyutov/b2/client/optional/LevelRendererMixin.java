package io.github.boyutov.b2.client.optional;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.boyutov.b2.client.Far;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game hides whatever is above land that is still being built or that is too far away to be there. Aircraft and their crews are seen all the same. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@WrapOperation(method = "extractVisibleEntities", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean b2$ahead(LevelRenderer renderer, BlockPos at, Operation<Boolean> original, @Local Entity entity) {
		return original.call(renderer, at) || Far.ours(entity);
	}

	@WrapOperation(method = "extractVisibleEntities", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"))
	private boolean b2$hanging(EntityRenderDispatcher renderer, Entity entity, Frustum frustum, double x, double y, double z, Operation<Boolean> original) {
		return original.call(renderer, entity, frustum, x, y, z) || Far.hanging(entity, frustum, x, y, z);
	}
}
