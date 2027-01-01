package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.hud.StoryBoard;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The story lies on top of everything else on the screen, and its black stays when F1 hides the rest. Other mods draw their boxes together with the
 * subtitles of the game, which come last, so it waits for them. Only a menu lies above the story.
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Unique
	private @Nullable Runnable b2$later;

	@Inject(method = "render", at = @At("TAIL"))
	private void b2$story(GuiGraphics graphics, DeltaTracker delta, CallbackInfo info) {
		b2$later = null;
		if (minecraft.screen instanceof LevelLoadingScreen) return;
		float partial = delta.getGameTimeDeltaPartialTick(false);
		if (minecraft.screen == null) b2$later = () -> StoryBoard.render(graphics, partial);
		else StoryBoard.render(graphics, partial);
	}

	@Inject(method = "renderDeferredSubtitles", at = @At("TAIL"))
	private void b2$last(CallbackInfo info) {
		if (b2$later != null) b2$later.run();
		b2$later = null;
	}
}
