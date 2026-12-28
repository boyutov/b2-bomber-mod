package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.world.Mission;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/** The order on paper: what to do, how hard it shall be, and the signature. */
public final class OrderScreen extends Screen {
	private static final int WIDTH = 230, HEIGHT = 206, INK = 0xFF2A2620, FAINT = 0xFF7A6F5C, STAMP = 0xC8B3261C;
	private static final float TEXT = 9.5F;
	private static int difficulty = 1;
	private int x, y;

	public OrderScreen() {
		super(Component.translatable("b2.order.title"));
	}

	private static boolean running() {
		Mission.Stage stage = Briefing.stage();
		return stage != null && stage != Mission.Stage.WON && stage != Mission.Stage.LOST;
	}

	/** Something is destroyed and a bomber stands at home: the order can be handed in. */
	private boolean landed() {
		if (Briefing.mission().targets().stream().allMatch(MissionPayload.Target::standing)) return false;
		for (Entity e : minecraft.level.entitiesForRendering()) if (e instanceof B2Entity a && !(a instanceof FighterEntity) && a.has(B2Entity.GROUND) && a.position().subtract(Briefing.home()).horizontalDistance() < 260) return true;
		return false;
	}

	@Override
	protected void init() {
		x = (width - WIDTH) / 2;
		y = (height - HEIGHT) / 2;
		if (running()) {
			boolean landed = landed();
			addRenderableWidget(new Line(x + 16, y + HEIGHT - 34, 96, Component.translatable(landed ? "b2.order.hand_in" : "b2.order.cancel"), () -> send(landed ? ActionPayload.HAND_IN : ActionPayload.CANCEL_ORDER)));
			addRenderableWidget(new Line(x + WIDTH - 112, y + HEIGHT - 34, 96, Component.translatable("gui.done"), this::onClose));
			return;
		}
		for (int i = 0; i < 3; i++) {
			int level = i;
			Line choice = new Line(x + 16 + i * 67, y + 112, 64, Component.translatable("b2.mission.level" + i), () -> {
				difficulty = level;
				rebuildWidgets();
			});
			choice.active = i != difficulty;
			addRenderableWidget(choice);
		}
		addRenderableWidget(new Line(x + 16, y + HEIGHT - 34, 126, Component.translatable("b2.order.sign"), () -> send(ActionPayload.ORDER)));
		addRenderableWidget(new Line(x + WIDTH - 82, y + HEIGHT - 34, 66, Component.translatable("gui.cancel"), this::onClose));
	}

	/** A button in the style of the sheet: a thin frame around thin letters, filled with ink when it has been chosen. */
	private static final class Line extends AbstractButton {
		private final Runnable action;

		Line(int x, int y, int width, Component text, Runnable action) {
			super(x, y, width, 20, text);
			this.action = action;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			action.run();
		}

		@Override
		protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
			float k = Minecraft.getInstance().getWindow().getGuiScale(), x0 = getX() * k, y0 = getY() * k, x1 = getRight() * k, y1 = getBottom() * k;
			Draw.begin(g);
			Draw.rect(x0, y0, x1 - x0, y1 - y0, !active ? INK : isHoveredOrFocused() ? 0x302A2620 : 0x102A2620);
			frame(x0, y0, x1, y1, INK);
			Draw.text(getMessage(), (x0 + x1) / 2, (y0 + y1) / 2 + 3.4F * k, TEXT * k / Draw.s, 1, active ? INK : 0xFFF1E8D0);
			Draw.end();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	private static void frame(float x0, float y0, float x1, float y1, int colour) {
		float line = 0.45F * Minecraft.getInstance().getWindow().getGuiScale() / Draw.s;
		Draw.line(x0, y0, x1, y0, line, colour);
		Draw.line(x0, y1, x1, y1, line, colour);
		Draw.line(x0, y0, x0, y1, line, colour);
		Draw.line(x1, y0, x1, y1, line, colour);
	}

	private void send(int action) {
		ClientPlayNetworking.send(new ActionPayload(action, difficulty, 0, 0, 0));
		onClose();
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.renderBackground(g, mouseX, mouseY, partial);
		g.fill(x + 4, y + 5, x + WIDTH + 4, y + HEIGHT + 5, 0x60000000);
		g.fillGradient(x, y, x + WIDTH, y + HEIGHT, 0xFFF1E8D0, 0xFFDDCFAE);
		g.renderOutline(x + 5, y + 5, WIDTH - 10, HEIGHT - 10, 0x907A6F5C);
		// a fold across the sheet
		g.fillGradient(x, y + HEIGHT / 2 - 5, x + WIDTH, y + HEIGHT / 2, 0x00000000, 0x14000000);
		g.fillGradient(x, y + HEIGHT / 2, x + WIDTH, y + HEIGHT / 2 + 4, 0x28FFFFFF, 0x00FFFFFF);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		g.fill(x + 16, y + 33, x + WIDTH - 16, y + 34, FAINT);
		Draw.begin(g);
		write(title.getString(), x + 16, y + 26, 15, INK);
		symbol(Mark.BOMBER, x + WIDTH - 32, y + 21, 26, 0xFF4A4438);
		if (running()) {
			int line = paragraph(Component.translatable("b2.order.running"), y + 48);
			MissionPayload m = Briefing.mission();
			for (MissionPayload.Target t : m.targets()) {
				symbol(t.standing() ? Mark.DIAMOND : Mark.CHECK, x + 21, line - 3, 9, t.standing() ? 0xFFB3261C : 0xFF2F7D3A);
				write(MissionBoard.name(t).getString(), x + 30, line, TEXT, t.standing() ? INK : FAINT);
				line += 11;
			}
			if (m.targets().stream().anyMatch(t -> !t.standing())) paragraph(Component.translatable("b2.order.hand_in_hint"), line + 3);
		} else {
			paragraph(Component.translatable("b2.order.text"), y + 48);
			write(Component.translatable("b2.order.choose").getString(), x + 16, y + 107, TEXT, INK);
			paragraph(Component.translatable("b2.order.level" + difficulty), y + 144);
			// the stamp
			float k = minecraft.getWindow().getGuiScale(), cx = (x + WIDTH - 50) * k, cy = (y + 158) * k;
			Draw.turn(cx, cy, -8);
			float half = Draw.text(Component.translatable("b2.order.stamp").getString(), cx, cy + 3 * k, 8.5F * k / Draw.s, 1, 0.8F * k / Draw.s, STAMP) / 2 + 5 * k;
			frame(cx - half, cy - 6.5F * k, cx + half, cy + 6.5F * k, STAMP);
		}
		Draw.end();
	}

	/** In the thin letters of the instruments, but at the size of this sheet, which grows with the menus. */
	private void write(String text, float x, float y, float size, int colour) {
		float k = minecraft.getWindow().getGuiScale();
		Draw.text(text, x * k, y * k, size * k / Draw.s, 0, colour);
	}

	private void symbol(Mark mark, float x, float y, float size, int colour) {
		float k = minecraft.getWindow().getGuiScale();
		Draw.symbol(mark, x * k, y * k, size * k / Draw.s, 0, 0.6F * k / Draw.s, colour);
	}

	private int paragraph(Component text, int line) {
		float k = minecraft.getWindow().getGuiScale();
		StringBuilder row = new StringBuilder();
		for (String word : text.getString().split(" ")) {
			if (!row.isEmpty() && Draw.width(row + " " + word, TEXT * k / Draw.s, 0) > (WIDTH - 32) * k) {
				write(row.toString(), x + 16, line, TEXT, INK);
				line += 10;
				row.setLength(0);
			}
			row.append(row.isEmpty() ? "" : " ").append(word);
		}
		write(row.toString(), x + 16, line, TEXT, INK);
		return line + 13;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
