package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.story.Stage;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In a scene the keys do nothing, and a question is answered with numbers. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void b2$story(long window, int action, KeyEvent event, CallbackInfo info) {
		if (window == minecraft.getWindow().handle() && minecraft.screen == null && minecraft.level != null && Stage.key(event.key(), action != 0)) info.cancel();
	}
}
