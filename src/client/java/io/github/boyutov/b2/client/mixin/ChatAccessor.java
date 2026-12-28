package io.github.boyutov.b2.client.mixin;

import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What has been written in the chat, the newest first. */
@Mixin(ChatComponent.class)
public interface ChatAccessor {
	@Accessor("allMessages")
	List<GuiMessage> b2$messages();
}
