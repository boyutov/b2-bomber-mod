package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.net.FleetPayload;
import io.github.boyutov.b2.world.Watch;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The settings of the mod. The world stays visible behind them. */
public final class SettingsScreen extends Screen {
	private static final int WIDTH = 240, STEP = 512, EDGE = 10;
	private final @Nullable Screen before;
	private List<FormattedCharSequence> note = List.of();
	private int y, tall;

	public SettingsScreen(@Nullable Screen before) {
		super(Component.translatable("b2.settings.title"));
		this.before = before;
	}

	@Override
	protected void init() {
		int x = (width - WIDTH) / 2;
		note = font.split(Component.translatable("b2.settings.distance.note"), WIDTH);
		boolean story = Stage.here();
		tall = 16 + 20 + 24 + 6 + note.size() * 10 + 6 + 12 + (story ? 0 : 22) + 6 + 20 + (story ? 24 : 0);
		y = Math.max(EDGE, height - tall - 26);
		addRenderableWidget(new Distance(x, y + 16));
		int third = (WIDTH - 8) / 3;
		addRenderableWidget(CycleButton.onOffBuilder(Settings.get().film).create(x, y + 40, third, 20, Component.translatable("b2.settings.film"), (button, on) -> Settings.get().film = on));
		addRenderableWidget(CycleButton.onOffBuilder(Settings.get().blood).create(x + third + 4, y + 40, third, 20, Component.translatable("b2.settings.blood"), (button, on) -> Settings.get().blood = on));
		addRenderableWidget(CycleButton.onOffBuilder(Settings.get().breath).create(x + third * 2 + 8, y + 40, third, 20, Component.translatable("b2.settings.breath"), (button, on) -> Settings.get().breath = on));
		if (story) addRenderableWidget(Button.builder(Component.translatable("b2.menu.restart"), button -> {
			Stage.again();
			minecraft.setScreen(null);
		}).bounds(x, y + tall - 44, WIDTH, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds(x, y + tall - 20, WIDTH, 20).build());
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float part) {
		if (minecraft.level == null) super.renderBackground(graphics, mouseX, mouseY, part);
		else graphics.fill((width - WIDTH) / 2 - EDGE, y - EDGE + 2, (width + WIDTH) / 2 + EDGE, y + tall + EDGE - 2, 0xA0101010);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float part) {
		super.render(graphics, mouseX, mouseY, part);
		graphics.drawCenteredString(font, title, width / 2, y, 0xFFFFFFFF);
		int line = y + 66;
		for (FormattedCharSequence text : note) {
			graphics.drawCenteredString(font, text, width / 2, line, 0xFFB8B8B8);
			line += 10;
		}
		if (minecraft.level == null) return;
		graphics.drawCenteredString(font, Component.translatable("b2.settings.state", minecraft.getFps(), Far.count()), width / 2, line + 6, 0xFFE0E0E0);
		// on foot there is no radar that shows where it stands; the story has marks of its own
		Vec3 here = minecraft.player.position();
		FleetPayload.Craft own = Stage.here() ? null : Fleet.nearest(here);
		if (own == null) return;
		for (FormattedCharSequence text : font.split(Component.translatable("b2.settings.own", Fleet.name(own), (int) Fleet.distance(own, here), Fleet.side(own, here)), WIDTH)) {
			graphics.drawCenteredString(font, text, width / 2, line + 18, 0xFF9CE89C);
			line += 10;
		}
	}

	/** On foot the world goes on and shows the change at once, but nobody wants to fall out of the sky because of a setting. */
	@Override
	public boolean isPauseScreen() {
		return Hud.aircraft() != null;
	}

	/** The key that has opened it closes it as well. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!Keys.MENU.matches(event)) return super.keyPressed(event);
		onClose();
		return true;
	}

	@Override
	public void onClose() {
		Settings.save();
		minecraft.setScreen(before);
	}

	private static final class Distance extends AbstractSliderButton {
		Distance(int x, int y) {
			super(x, y, WIDTH, 20, CommonComponents.EMPTY, share());
			updateMessage();
		}

		private static double share() {
			return (double) (Settings.get().distance - Watch.LEAST) / (Watch.MOST - Watch.LEAST);
		}

		@Override
		protected void updateMessage() {
			int halves = Settings.get().distance * 2 / 1024;
			setMessage(Component.translatable("b2.settings.distance", halves % 2 == 0 ? String.valueOf(halves / 2) : Component.translatable("b2.settings.half", halves / 2)));
		}

		@Override
		protected void applyValue() {
			Settings.get().distance = Watch.LEAST + (int) Math.round(value * (Watch.MOST - Watch.LEAST) / STEP) * STEP;
			value = share();
		}
	}
}
