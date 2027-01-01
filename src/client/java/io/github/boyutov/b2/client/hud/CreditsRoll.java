package io.github.boyutov.b2.client.hud;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Lines that move up over the black. */
public final class CreditsRoll {
	/** Pixels a second, as in a window with 1080 lines. */
	private static final float PACE = 58;

	private CreditsRoll() {
	}

	/**
	 * @param facts decisions, each the name of a text, separated by spaces
	 * @return whether everything has gone by
	 */
	public static boolean render(GuiGraphics g, String facts, float seconds) {
		Draw.begin(g);
		float y = Draw.h * 0.72F - seconds * Hud.u(PACE), cx = Draw.w / 2F;
		y = row("STRIKE WING", y, 20, 8, Draw.AMBER, cx, 58);
		y = row(Component.translatable("b2.menu.title").getString(), y, 62, 3, Draw.WHITE, cx, 54);
		y = row(Component.translatable("b2.credits.next").getString(), y, 27, 1, Draw.DIM, cx, 150);
		if (!facts.isBlank()) {
			y = row(Component.translatable("b2.credits.choices").getString(), y, 21, 4, Draw.AMBER, cx, 46);
			for (String f : facts.trim().split(" ")) for (String line : Draw.wrap(Component.translatable("b2.choice." + f).getString(), 25, Hud.u(900))) y = row(line, y, 25, 0, Draw.WHITE, cx, 36);
			y += Hud.u(110);
		}
		for (String block : Component.translatable("b2.credits.text").getString().split("\n\n")) {
			List<String> lines = List.of(block.split("\n"));
			for (int i = 0; i < lines.size(); i++) y = i == 0 ? row(lines.get(i), y, 20, 3, Draw.AMBER, cx, 36) : row(lines.get(i), y, 24, 0, Draw.WHITE, cx, 34);
			y += Hud.u(46);
		}
		Draw.end();
		return y < 0;
	}

	private static float row(String text, float y, float size, float spacing, int colour, float cx, float step) {
		if (y > -Hud.u(80) && y < Draw.h + Hud.u(80)) {
			float edge = Hud.u(130), k = Math.clamp(Math.min(y / edge, (Draw.h - y) / edge), 0, 1);
			Draw.text(text, cx, y, size, 1, spacing, Draw.alpha(colour, k));
		}
		return y + Hud.u(step);
	}
}
