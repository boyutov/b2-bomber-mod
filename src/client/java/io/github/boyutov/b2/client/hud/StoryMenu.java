package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.client.Settings;
import io.github.boyutov.b2.client.SettingsScreen;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.client.story.StoryWorld;
import io.github.boyutov.b2.story.Choices;
import io.github.boyutov.b2.story.Episodes;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.episode.Free;
import io.github.boyutov.b2.story.land.StraitGenerator;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** The door to the story: go on, begin again, or see a part of it once more. A radar turns beside it, and now and then it shows one mark too many. */
public final class StoryMenu extends Screen {
	private enum Page { MAIN, AGAIN, EPISODES, PARTS, FREE }

	private final Screen before;
	private Page page = Page.MAIN;
	private final StoryWorld.@Nullable Saved saved;
	/** The story is running behind this screen, which only helps to choose a part of it. */
	private final boolean inside;
	private String episode = "";
	/** The radar makes room for the parts of an episode, 0 to 1. */
	private float aside;
	private final long opened = System.currentTimeMillis();

	public StoryMenu(Screen before) {
		super(Component.translatable("b2.menu.title"));
		this.before = before;
		inside = Stage.here();
		saved = inside ? StoryWorld.running() : StoryWorld.saved();
		if (inside) page = Stage.free() ? Page.FREE : Page.EPISODES;
		else StraitGenerator.warm();
	}

	/** The top of the lines: an episode has many parts. */
	private int top() {
		return page == Page.PARTS || page == Page.FREE ? Math.max(84, height / 2 - 60) : Math.max(96, height / 2 - 20);
	}

	private List<String> parts(String episode) {
		return saved == null ? List.of() : Episodes.PARTS.stream().filter(p -> p.startsWith(episode + "/") && saved.places().contains(p)).toList();
	}

	private static Component named(String part) {
		return Component.translatable("b2.part." + part.substring(part.indexOf('/') + 1));
	}

	@Override
	protected void init() {
		int x = Math.max(24, width / 12), y = top(), wide = Math.min(230, width / 2 - 20);
		List<Row> rows = new ArrayList<>();
		switch (page) {
			case MAIN -> {
				if (Stage.mute()) rows.add(new Row("b2.menu.mute", Component.translatable("b2.menu.mute.note"), () -> {
					Stage.unmute();
					rebuildWidgets();
				}));
				if (saved != null) rows.add(new Row("b2.menu.continue", Component.translatable("b2.episode." + saved.episode()).append(saved.places().contains(saved.place()) ? Component.literal(" · ").append(named(saved.place())) : Component.empty()), () -> play(null)));
				rows.add(new Row("b2.menu.new", null, () -> {
					if (saved == null) play(Story.NEW);
					else show(Page.AGAIN);
				}));
				if (saved != null && !saved.places().isEmpty()) rows.add(new Row("b2.menu.episodes", null, () -> show(Page.EPISODES)));
				rows.add(new Row("b2.menu.free", null, () -> show(Page.FREE)));
				rows.add(new Row("b2.menu.settings", null, () -> minecraft.setScreen(new SettingsScreen(this))));
				rows.add(new Row(null, CommonComponents.GUI_BACK, this::onClose));
			}
			case AGAIN -> {
				rows.add(new Row("b2.menu.again", null, () -> play(Story.NEW)));
				rows.add(new Row(null, CommonComponents.GUI_CANCEL, () -> show(Page.MAIN)));
			}
			case EPISODES -> {
				for (String e : Episodes.PARTS.stream().map(p -> p.substring(0, p.indexOf('/'))).distinct().toList()) if (!parts(e).isEmpty()) rows.add(new Row(null, Component.translatable("b2.episode." + e), () -> {
					episode = e;
					show(Page.PARTS);
				}));
				rows.add(new Row(null, CommonComponents.GUI_BACK, this::onClose));
			}
			case PARTS -> {
				List<String> parts = parts(episode);
				int half = (parts.size() + 1) / 2, column = Math.min(150, width / 4);
				for (int i = 0; i < parts.size(); i++) {
					String p = parts.get(i);
					addRenderableWidget(new Line(x + i / half * (column + 6), y + i % half * 21, column, new Row(null, named(p), () -> play(p))));
				}
				y += half * 21 + 6;
				rows.add(new Row(null, CommonComponents.GUI_BACK, this::onClose));
			}
			case FREE -> {
				for (Choices c : Choices.values()) {
					addRenderableWidget(new Choice(x, y, wide, c));
					y += 21;
				}
				y += 6;
				rows.add(new Row("b2.menu.takeoff", null, this::fly));
				rows.add(new Row(null, CommonComponents.GUI_BACK, this::onClose));
			}
		}
		for (Row r : rows) {
			addRenderableWidget(new Line(x, y, wide, r));
			y += r.key != null && r.detail != null ? 32 : 21;
		}
	}

	private void show(Page page) {
		this.page = page;
		rebuildWidgets();
	}

	/** Off without a story. */
	private void fly() {
		Settings.save();
		String wish = Choices.place(Free.ID + "/" + Free.PART, Settings.get().free);
		if (inside) {
			Stage.go(wish);
			minecraft.setScreen(null);
			return;
		}
		Story.wish = wish;
		StoryWorld.free(this);
	}

	private void play(@Nullable String wish) {
		if (inside) {
			if (wish != null) Stage.go(wish);
			minecraft.setScreen(null);
			return;
		}
		Story.wish = wish;
		StoryWorld.play(this);
	}

	@Override
	public void onClose() {
		if (page == Page.PARTS) show(Page.EPISODES);
		else if (page == Page.MAIN || inside) minecraft.setScreen(before);
		else show(Page.MAIN);
	}

	private record Row(@Nullable String key, @Nullable Component detail, Runnable action) {
	}

	/** A line of the menu: thin letters, and a bright edge when it is chosen. */
	private static class Line extends AbstractButton {
		private final Row row;
		float warm;

		Line(int x, int y, int width, Row row) {
			super(x, y, width, row.key != null && row.detail != null ? 28 : 18, row.key == null ? row.detail : Component.translatable(row.key));
			this.row = row;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			row.action.run();
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			warm += ((isHoveredOrFocused() ? 1 : 0) - warm) * 0.3F;
			float k = Minecraft.getInstance().getWindow().getGuiScale(), x = getX() * k, y = getY() * k, h = getHeight() * k, size = 13F * k / Draw.scale();
			Draw.begin(g);
			Draw.shaded(x, y, getWidth() * k, h, Draw.alpha(0xFFFFFFFF, 0.10F * warm), 0xFFFFFF, Draw.alpha(0xFFFFFFFF, 0.10F * warm), 0xFFFFFF);
			Draw.rect(x, y, Math.max(1, k * (0.5F + warm)), h, Draw.alpha(Draw.AMBER, 0.25F + 0.75F * warm));
			float at = x + (9 + 4 * warm) * k;
			Draw.text(getMessage(), at, y + 12.8F * k, size, 0, warm > 0.4F ? Draw.WHITE : Draw.DIM);
			if (row.key != null && row.detail != null) Draw.text(row.detail, at, y + 23.5F * k, size * 0.68F, 0, Draw.alpha(Draw.AMBER, 0.85F));
			Draw.end();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	/** A line with something to choose: a click or the wheel takes the next one. */
	private static final class Choice extends Line {
		private final Choices choice;

		Choice(int x, int y, int width, Choices choice) {
			super(x, y, width, new Row(null, choice.title(), () -> turn(choice, 1)));
			this.choice = choice;
		}

		private static void turn(Choices choice, int by) {
			int[] all = Settings.get().free;
			all[choice.ordinal()] = Math.floorMod(all[choice.ordinal()] + by, choice.count);
		}

		@Override
		public boolean mouseScrolled(double x, double y, double across, double down) {
			if (!isMouseOver(x, y) || down == 0) return false;
			turn(choice, down > 0 ? -1 : 1);
			return true;
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			super.renderContents(g, mouseX, mouseY, partial);
			float k = Minecraft.getInstance().getWindow().getGuiScale(), right = (getX() + getWidth() - 9) * k, y = (getY() + 12.8F) * k, size = 13F * k / Draw.scale();
			Draw.begin(g);
			Draw.text(choice.name(Settings.get().free[choice.ordinal()]), right, y, size, 2, warm > 0.4F ? Draw.AMBER : Draw.WHITE);
			Draw.end();
		}
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		g.fillGradient(0, 0, width, height, 0xFF0B141B, 0xFF05090D);
		Draw.begin(g);
		float s = Draw.scale(), t = (System.currentTimeMillis() - opened) / 1000F;
		aside += ((page == Page.PARTS || page == Page.FREE ? 1 : 0) - aside) * 0.12F;
		radar(Draw.w * (0.72F + 0.12F * aside), Draw.h * 0.5F, Math.min(Draw.h * 0.40F, Draw.w * 0.24F) * (1 - 0.42F * aside), t);
		float k = Minecraft.getInstance().getWindow().getGuiScale(), x = Math.max(24, width / 12) * k, y = top() * k;
		Draw.text("STRIKE WING", x, y - 62 * k, 9.5F * k / s, 0, 7, Draw.AMBER);
		Draw.text(page == Page.FREE ? Component.translatable("b2.menu.free").getString() : title.getString(), x, y - 32 * k, 29F * k / s, 0, 1, Draw.WHITE);
		Draw.text(page == Page.AGAIN ? Component.translatable("b2.menu.sure") : page == Page.PARTS ? Component.translatable("b2.episode." + episode) : Component.translatable(page == Page.EPISODES ? "b2.menu.episodes" : page == Page.FREE ? "b2.menu.free.note" : "b2.menu.part"), x, y - 14 * k, 9.5F * k / s, 0, page == Page.AGAIN ? Draw.AMBER : Draw.DIM);
		Draw.end();
	}

	/** Two marks belong there. The third one is seen for a moment only. */
	private static void radar(float cx, float cy, float r, float t) {
		int green = 0xFF7CE8B0;
		for (int i = 1; i <= 4; i++) Draw.ring(cx, cy, r * i / 4, 1.1F, Draw.alpha(green, i == 4 ? 0.55F : 0.18F));
		for (int i = 0; i < 12; i++) {
			float a = i * Mth.PI / 6, in = i % 3 == 0 ? 0 : 0.94F;
			Draw.line(cx + Mth.sin(a) * r * in, cy - Mth.cos(a) * r * in, cx + Mth.sin(a) * r, cy - Mth.cos(a) * r, 1, Draw.alpha(green, 0.16F));
		}
		float turn = t * 62 % 360;
		for (int i = 0; i < 9; i++) Draw.sector(cx, cy, r, turn - (i + 1) * 9, turn - i * 9, Draw.alpha(green, 0.17F * (8 - i) / 9), Draw.alpha(green, 0.17F * (9 - i) / 9));
		Draw.line(cx, cy, cx + Mth.sin(turn * Mth.DEG_TO_RAD) * r, cy - Mth.cos(turn * Mth.DEG_TO_RAD) * r, 1.6F, Draw.alpha(green, 0.8F));
		float drift = (t * 0.006F) % 0.5F;
		float[][] marks = {{-0.10F, 0.30F - drift, 1}, {0.03F, 0.36F - drift, 1}, {0.16F, 0.12F - drift * 0.6F, t % 23 > 10 && t % 23 < 21 ? 2 : 0}};
		for (float[] m : marks) {
			if (m[2] == 0) continue;
			float x = cx + m[0] * r, y = cy + m[1] * r, angle = Mth.positiveModulo((float) Mth.atan2(m[0], -m[1]) * Mth.RAD_TO_DEG, 360), age = Mth.positiveModulo(turn - angle, 360) / 360, glow = Mth.clamp(1.1F - age * 1.1F, 0.16F, 1);
			int colour = m[2] == 2 ? Draw.RED : Draw.WHITE;
			Draw.symbol(Mark.DOT, x, y, 12, 0, Draw.alpha(colour, glow));
			if (m[2] == 2) Draw.ring(x, y, Draw.scale() * 13, 1.2F, Draw.alpha(colour, glow * 0.7F));
		}
	}
}
