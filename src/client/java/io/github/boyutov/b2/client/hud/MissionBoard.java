package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.client.Briefing;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.world.BasePlan;
import io.github.boyutov.b2.world.Mission;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The mission on the screen: a small board with the orders, marks over the targets, the way home, and the result at the end. */
final class MissionBoard {
	private static final int WIDTH = 124;
	/** Farther away the whole base gets one mark. */
	private static final double NEAR = 430;
	/** When the result appeared, or 0. */
	private static long finished;
	/** Lower edge of the board or of the result, 0 without them: other lines keep clear of it. */
	private static int bottom;

	private MissionBoard() {
	}

	static Component name(MissionPayload.Target target) {
		return Component.translatable("b2.target." + BasePlan.Kind.values()[target.kind()].name().toLowerCase(Locale.ROOT));
	}

	/** Where a line in the middle of the screen has to begin so that it does not run into the board or the result. */
	static float below(float y, int h) {
		// the voice has its place above the result
		return finished > 0 && y < h * 0.33F ? y : Math.max(y, bottom + 5);
	}

	/** @param a the aircraft of the player, or null on foot */
	static void render(GuiGraphics g, B2Entity a, int w, int h) {
		MissionPayload m = Briefing.mission();
		bottom = 0;
		if (m == null) {
			finished = 0;
			return;
		}
		Mission.Stage stage = Briefing.stage();
		if (stage == Mission.Stage.WON || stage == Mission.Stage.LOST) {
			if (finished == 0) finished = System.currentTimeMillis();
			result(g, m, stage == Mission.Stage.WON, w, h);
			return;
		}
		finished = 0;
		board(g, m, stage, a, w);
	}

	private static void board(GuiGraphics g, MissionPayload m, Mission.Stage stage, B2Entity a, int w) {
		boolean planning = stage == Mission.Stage.PLANNING, flying = a != null && !a.has(B2Entity.GROUND);
		int x = w - WIDTH - 5, y = 5, rows = planning ? 0 : m.targets().size() + 1;
		bottom = y + 22 + rows * 8;
		g.fill(x - 4, y - 2, w - 3, bottom, 0x78000000);
		g.fill(x - 4, y - 2, x - 3, bottom, m.alarm() && !planning ? Draw.RED : Draw.AMBER);
		Draw.text(g, Component.translatable("b2.mission.title", Component.translatable("b2.mission.level" + m.difficulty())), x, y, 0.7F, 0, Draw.AMBER);
		if (!planning) Draw.text(g, clock(m.seconds()), w - 6, y, 0.7F, 2, Draw.DIM);
		Vec3 at = Minecraft.getInstance().player.position();
		int base = (int) at.subtract(Briefing.base()).horizontalDistance(), home = (int) at.subtract(Briefing.home()).horizontalDistance();
		Component line = switch (stage) {
			case PLANNING -> Component.translatable("b2.mission.planning");
			case APPROACH -> a == null ? Component.translatable("b2.mission.board") : Component.translatable("b2.mission.approach", base);
			case STRIKE -> Component.translatable(flying && base > NEAR ? "b2.mission.come_back" : "b2.mission.strike", base);
			case ESCAPE -> Component.translatable("b2.mission.escape", Math.max(0, (int) Mission.TOO_FAR - base));
			default -> Component.translatable("b2.mission.return", home);
		};
		boolean urgent = stage == Mission.Stage.STRIKE || stage == Mission.Stage.ESCAPE;
		Draw.text(g, line, x, y + 9, 0.75F, 0, urgent && System.currentTimeMillis() % 700 < 350 ? Draw.AMBER : Draw.WHITE);
		if (planning) return;
		y += 20;
		for (MissionPayload.Target t : m.targets()) {
			Draw.symbol(g, t.standing() ? Draw.DIAMOND : Draw.CHECK, x + 3, y + 2.5F, 8, 0, t.standing() ? Draw.RED : Draw.GREEN);
			Draw.text(g, name(t), x + 10, y, 0.7F, 0, t.standing() ? Draw.WHITE : Draw.alpha(Draw.GREEN, 0.75F));
			y += 8;
		}
		Draw.symbol(g, Draw.PLANE, x + 3, y + 2.5F, 8, 0, m.hunters() > 0 ? Draw.RED : Draw.DIM);
		boolean waiting = m.hunters() == 0 && m.guards() > 0;
		Draw.text(g, Component.translatable(waiting ? "b2.mission.guards" : "b2.mission.fighters", waiting ? m.guards() : m.hunters(), m.down(), m.fighters()), x + 10, y, 0.7F, 0, m.hunters() > 0 ? Draw.WHITE : Draw.DIM);
	}

	private static String clock(int seconds) {
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	/** How it went, with stars that appear one after the other. */
	private static void result(GuiGraphics g, MissionPayload m, boolean won, int w, int h) {
		float t = (System.currentTimeMillis() - finished) / 1000F;
		// below the lines of the voice
		float cx = w / 2F, y = h * 0.37F;
		int all = m.targets().size(), down = (int) m.targets().stream().filter(o -> !o.standing()).count();
		int left = (int) cx - 92, right = (int) cx + 92, top = (int) y - 8, colour = won ? Draw.GREEN : Draw.RED;
		bottom = (int) y + (won ? 82 : 65);
		g.fill(left, top, right, bottom, 0xA0000000);
		g.fill(left, top, right, top + 1, colour);
		g.fill(left, bottom - 1, right, bottom, colour);
		Draw.text(g, Component.translatable(won ? "b2.mission.won" : "b2.mission.lost"), cx, y, 1.4F, 1, colour);
		y += 24;
		if (won) {
			for (int i = 0; i < 5; i++) {
				float grown = Mth.clamp((t - 0.6F - i * 0.35F) / 0.25F, 0, 1);
				boolean earned = i < m.stars() && grown > 0;
				Draw.symbol(g, earned ? Draw.STAR : Draw.NO_STAR, cx - 40 + i * 20, y, earned ? 18 + 10 * (1 - grown) : 17, 0, earned ? 0xFFFFD24A : 0x80FFFFFF);
			}
			y += 17;
		}
		String[] rows = {"b2.mission.result.targets", "b2.mission.result.fighters", won ? "b2.mission.result.hull" : "b2.mission.result.lost", "b2.mission.result.time"};
		Object[][] values = {{down, all}, {m.down(), m.fighters()}, {m.hull()}, {clock(m.seconds())}};
		for (int i = 0; i < rows.length; i++) Draw.text(g, Component.translatable(rows[i], values[i]), cx, y + i * 9, 0.85F, 1, i == 2 && !won ? Draw.RED : Draw.WHITE);
	}

	/** Marks over the buildings, or over the base from far away, and over home when it is time to return. */
	static void marks(GuiGraphics g, B2Entity a, float partial, int w, int h) {
		if (Briefing.mission() == null) return;
		Mission.Stage stage = Briefing.stage();
		Vec3 at = a.getPosition(partial);
		if (stage == Mission.Stage.RETURN || stage == Mission.Stage.ESCAPE) {
			Vec3 home = Briefing.home().add(0, 6, 0);
			int distance = (int) at.distanceTo(home);
			if (distance > 90 && !a.has(B2Entity.GROUND)) mark(g, home, Draw.HOME, 17, Draw.GREEN, Component.translatable("b2.mission.home"), distance, w, h);
			return;
		}
		List<MissionPayload.Target> targets = Briefing.targets();
		if (targets.isEmpty()) return;
		double far = at.subtract(Briefing.base()).horizontalDistance();
		if (far > NEAR) {
			mark(g, Briefing.base().add(0, 12, 0), Draw.DIAMOND, 20, Draw.AMBER, Component.translatable("b2.mission.base"), (int) far, w, h);
			return;
		}
		Vec3 locked = Sight.lockedId() < 0 ? Sight.target(partial) : null, nearest = null;
		Component aimedAt = null;
		boolean seen = false;
		List<float[]> names = new ArrayList<>();
		for (MissionPayload.Target t : targets) {
			Vec3 middle = Briefing.middle(t);
			if (locked != null && locked.distanceToSqr(middle) < 1) {
				aimedAt = name(t);
				continue;
			}
			if (nearest == null || middle.distanceToSqr(at) < nearest.distanceToSqr(at)) nearest = middle;
			float[] p = Draw.project(g, middle);
			if (p == null || p[0] < 8 || p[0] > w - 8 || p[1] < 8 || p[1] > h - 8) continue;
			seen = true;
			Draw.symbol(g, Draw.DIAMOND, p[0], p[1], 14, 0, Draw.RED);
			// from far away the buildings stand close together: only names that can be read, and none beside the locked target
			if (locked != null || names.stream().anyMatch(n -> Math.abs(n[0] - p[0]) < 46 && Math.abs(n[1] - p[1]) < 7)) continue;
			names.add(p);
			Draw.text(g, name(t), p[0], p[1] - 14, 0.55F, 1, Draw.alpha(Draw.WHITE, 0.85F));
		}
		if (aimedAt != null) {
			// its frame, or an arrow, is drawn with the other marks of the sight
			seen = true;
			float[] p = Draw.project(g, locked);
			if (p != null) Draw.text(g, aimedAt, p[0], p[1] - 22, 0.6F, 1, Draw.WHITE);
		}
		if (!seen && nearest != null) Hud.arrow(g, nearest, Draw.project(g, nearest) == null, w, h, 1, 18, (int) nearest.distanceTo(at), Draw.RED);
	}

	private static void mark(GuiGraphics g, Vec3 at, int symbol, float size, int colour, Component name, int distance, int w, int h) {
		float[] p = Draw.project(g, at);
		if (p == null || p[0] < 14 || p[0] > w - 14 || p[1] < 14 || p[1] > h - 14) {
			Hud.arrow(g, at, p == null, w, h, 1, 20, distance, colour);
			return;
		}
		Draw.symbol(g, symbol, p[0], p[1], size, 0, colour);
		Draw.text(g, name, p[0], p[1] - size * 0.5F - 8, 0.7F, 1, colour);
		Draw.text(g, Component.translatable("b2.hud.metres", distance), p[0], p[1] + size * 0.5F + 2, 0.7F, 1, colour);
	}
}
