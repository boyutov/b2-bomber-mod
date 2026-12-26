package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.world.Mission;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;

/** The order on paper: what to do, how hard it shall be, and the signature. */
public final class OrderScreen extends Screen {
	private static final int WIDTH = 230, HEIGHT = 206, INK = 0xFF2A2620, FAINT = 0xFF7A6F5C, STAMP = 0xC8B3261C;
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
			addRenderableWidget(Button.builder(Component.translatable(landed ? "b2.order.hand_in" : "b2.order.cancel"), b -> send(landed ? ActionPayload.HAND_IN : ActionPayload.CANCEL_ORDER)).bounds(x + 16, y + HEIGHT - 34, 96, 20).build());
			addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x + WIDTH - 112, y + HEIGHT - 34, 96, 20).build());
			return;
		}
		for (int i = 0; i < 3; i++) {
			int level = i;
			Button button = Button.builder(Component.translatable("b2.mission.level" + i), b -> {
				difficulty = level;
				rebuildWidgets();
			}).bounds(x + 16 + i * 67, y + 112, 64, 20).build();
			button.active = i != difficulty;
			addRenderableWidget(button);
		}
		addRenderableWidget(Button.builder(Component.translatable("b2.order.sign"), b -> send(ActionPayload.ORDER)).bounds(x + 16, y + HEIGHT - 34, 126, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x + WIDTH - 82, y + HEIGHT - 34, 66, 20).build());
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
		g.pose().pushMatrix();
		g.pose().translate(x + 16, y + 15);
		g.pose().scale(1.3F, 1.3F);
		g.drawString(font, title, 0, 0, INK, false);
		g.pose().popMatrix();
		Draw.symbol(g, Draw.PLANE, x + WIDTH - 30, y + 24, 24, 0, 0xFF4A4438);
		g.fill(x + 16, y + 33, x + WIDTH - 16, y + 34, FAINT);
		int line = y + 40;
		if (running()) {
			line = paragraph(g, Component.translatable("b2.order.running"), line);
			MissionPayload m = Briefing.mission();
			for (MissionPayload.Target t : m.targets()) {
				Draw.symbol(g, t.standing() ? Draw.DIAMOND : Draw.CHECK, x + 21, line + 4, 9, 0, t.standing() ? 0xFFB3261C : 0xFF2F7D3A);
				g.drawString(font, MissionBoard.name(t), x + 30, line, t.standing() ? INK : FAINT, false);
				line += 11;
			}
			if (m.targets().stream().anyMatch(t -> !t.standing())) paragraph(g, Component.translatable("b2.order.hand_in_hint"), line + 3);
			return;
		}
		line = paragraph(g, Component.translatable("b2.order.text"), line);
		g.drawString(font, Component.translatable("b2.order.choose"), x + 16, y + 100, INK, false);
		paragraph(g, Component.translatable("b2.order.level" + difficulty), y + 137);
		// the stamp
		g.pose().pushMatrix();
		g.pose().translate(x + WIDTH - 56, y + 158);
		g.pose().rotate(-0.13F);
		Component secret = Component.translatable("b2.order.stamp");
		int half = font.width(secret) / 2 + 4;
		g.pose().scale(0.85F, 0.85F);
		g.renderOutline(-half, -7, half * 2, 14, STAMP);
		g.drawString(font, secret, -half + 4, -4, STAMP, false);
		g.pose().popMatrix();
	}

	private int paragraph(GuiGraphics g, Component text, int line) {
		for (FormattedCharSequence row : font.split(text, WIDTH - 32)) {
			g.drawString(font, row, x + 16, line, INK, false);
			line += 10;
		}
		return line + 3;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
