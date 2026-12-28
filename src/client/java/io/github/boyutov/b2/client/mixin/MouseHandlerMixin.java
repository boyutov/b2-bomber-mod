package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.Head;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While flying the wheel changes the picture and not the item in the hand. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void b2$zoom(long window, double x, double y, CallbackInfo info) {
		if (window == minecraft.getWindow().handle() && minecraft.screen == null && minecraft.getOverlay() == null && Head.wheel(y)) info.cancel();
	}
}
