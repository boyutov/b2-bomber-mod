package io.github.boyutov.b2.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.boyutov.b2.client.render.CrewTilt;
import io.github.boyutov.b2.entity.B2Entity;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The crew leans with the aircraft. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void b2$rememberAttitude(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo info) {
		((FabricRenderState) state).setData(CrewTilt.KEY, entity.getVehicle() instanceof B2Entity aircraft ? aircraft.attitude(partial) : null);
	}

	@Inject(method = "setupRotations", at = @At("HEAD"))
	private void b2$lean(LivingEntityRenderState state, PoseStack stack, float bodyRot, float scale, CallbackInfo info) {
		Quaternionf attitude = ((FabricRenderState) state).getData(CrewTilt.KEY);
		if (attitude == null) return;
		// the game turns the body by its heading afterwards, so that part of the attitude is taken out here
		stack.translate(0, CrewTilt.EYES, 0);
		stack.mulPose(new Quaternionf(attitude).mul(Axis.YP.rotationDegrees(180 - bodyRot).conjugate()));
		stack.translate(0, -CrewTilt.EYES, 0);
	}
}
