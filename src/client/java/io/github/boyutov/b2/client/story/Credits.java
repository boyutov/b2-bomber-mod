package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.client.hud.CreditsRoll;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The end of this part of the story: what was decided, and who took part. */
public final class Credits extends Screen {
	private final String facts;
	private final long opened = System.currentTimeMillis();
	private float faster;

	Credits(String facts) {
		super(Component.translatable("b2.credits.title"));
		this.facts = facts;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		g.fill(0, 0, width, height, 0xFF000000);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		if (CreditsRoll.render(g, facts, (System.currentTimeMillis() - opened) / 1000F + faster)) leave();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_SPACE) {
			faster += 1.2F;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		leave();
	}

	private void leave() {
		if (minecraft.level != null) minecraft.disconnectFromWorld(Component.translatable("menu.savingLevel"));
		else minecraft.setScreen(new TitleScreen());
	}
}
