package io.github.boyutov.b2.client.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The short text above the hotbar and how many ticks it stays. */
@Mixin(Gui.class)
public interface GuiAccessor {
	@Accessor("overlayMessageString")
	Component b2$note();

	@Accessor("overlayMessageTime")
	int b2$noteTime();
}
