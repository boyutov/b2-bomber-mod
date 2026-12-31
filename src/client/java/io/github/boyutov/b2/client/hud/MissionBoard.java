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
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The mission on the screen: the orders in the upper right corner, marks over the targets, the way home, and the result at the end. */
final class MissionBoard {
	/** Farther away the whole base gets one mark. */
	private static final double NEAR = 430;
	/** When the result appeared, or 0. */
	private static long finished;
	/** Lower edge of the result, pixels, 0 without it: other lines in the middle keep clear of it. */
	private static float bottom;

	private MissionBoard() {
	}

	static Component name(MissionPayload.Target target) {
		return Component.translatable("b2.target." + BasePlan.Kind.values()[target.kind()].name().toLowerCase(Locale.ROOT));
	}

	/** Where a line in the middle of the screen has to stand so that it does not run into the result. */
	static float below(float y) {
		// the voice has its place above the result
		return finished > 0 && y < Draw.h * 0.33F ? y : Math.max(y, bottom + Hud.u(30));
	}

	/** Nothing to show. */
	static void rest() {
		if (Briefing.mission() == null) finished = 0;
		bottom = 0;
	}

	/** @param a the aircraft of the player, or null on foot */
	static void render(B2Entity a) {
		MissionPayload m = Briefing.mission();
		rest();
		if (m == null) return;
		Mission.Stage stage = Briefing.stage();
		if (stage == Mission.Stage.WON || stage == Mission.Stage.LOST) {
			if (finished == 0) finished = System.currentTimeMillis();
			// on foot the cross in the middle of the screen has to stay free
			result(m, stage == Mission.Stage.WON, Draw.h * (a == null ? 0.2F : 0.36F));
			return;
		}
		finished = 0;
		board(m, stage, a);
	}

	private static void board(MissionPayload m, Mission.Stage stage, B2Entity a) {
		boolean planning = stage == Mission.Stage.PLANNING, flying = a != null && !a.has(B2Entity.GROUND), urgent = stage == Mission.Stage.STRIKE || stage == Mission.Stage.ESCAPE;
		float right = Draw.w - Hud.u(Hud.EDGE), y = Hud.u(46), row = Hud.u(24);
		Hud.shade(true, Hud.u(480), y + Hud.u(planning ? 20 : 40) + row * (planning ? 0 : m.targets().size()));
		String title = Component.translatable("b2.mission.title", Component.translatable("b2.mission.level" + m.difficulty())).getString();
		Draw.text(planning ? title : title + "   " + clock(m.seconds()), right, y, 15, 2, 0.9F, Draw.AMBER);
		Vec3 at = Minecraft.getInstance().player.position();
		int base = (int) at.subtract(Briefing.base()).horizontalDistance(), home = (int) at.subtract(Briefing.home()).horizontalDistance();
		Component line = switch (stage) {
			case PLANNING -> Component.translatable("b2.mission.planning");
			case APPROACH -> a == null ? Component.translatable("b2.mission.board") : Component.translatable("b2.mission.approach", base);
			case STRIKE -> Component.translatable(flying && base > NEAR ? "b2.mission.come_back" : "b2.mission.strike", base);
			case ESCAPE -> Component.translatable("b2.mission.escape", Math.max(0, (int) Mission.TOO_FAR - base));
			default -> Component.translatable("b2.mission.return", home);
		};
		y += Hud.u(30);
		Draw.text(line, right, y, 22, 2, urgent && System.currentTimeMillis() % 700 < 350 ? Draw.AMBER : Draw.WHITE);
		if (planning) return;
		y += Hud.u(32);
		float mark = right - Hud.u(8), end = right - Hud.u(28);
		for (MissionPayload.Target t : m.targets()) {
			Draw.symbol(t.standing() ? Mark.DIAMOND : Mark.CHECK, mark, y - Hud.u(6), t.standing() ? 22 : 24, 0, 1.4F, t.standing() ? Draw.RED : Draw.GREEN);
			Draw.text(name(t), end, y, 17, 2, t.standing() ? Draw.WHITE : Draw.alpha(Draw.GREEN, 0.7F));
			y += row;
		}
		Draw.symbol(Mark.FIGHTER, mark, y - Hud.u(6), 22, 0, m.hunters() > 0 ? Draw.RED : Draw.DIM);
		boolean waiting = m.hunters() == 0 && m.guards() > 0;
		Draw.text(Component.translatable(waiting ? "b2.mission.guards" : "b2.mission.fighters", waiting ? m.guards() : m.hunters(), m.down(), m.fighters()), end, y, 17, 2, m.hunters() > 0 ? Draw.WHITE : Draw.DIM);
	}

	private static String clock(int seconds) {
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	/** How it went, with stars that appear one after the other. */
	private static void result(MissionPayload m, boolean won, float top) {
		float t = (System.currentTimeMillis() - finished) / 1000F, cx = Draw.w / 2F, y = top + Hud.u(62), wide = Hud.u(460);
		int all = m.targets().size(), down = (int) m.targets().stream().filter(o -> !o.standing()).count(), colour = won ? Draw.GREEN : Draw.RED, shade = 0x78000000;
		bottom = top + Hud.u(won ? 266 : 208);
		// a band of shade that fades away to both sides, between two thin lines
		for (int side = -1; side <= 1; side += 2) {
			float x = side < 0 ? cx - wide : cx;
			Draw.shaded(x, top, wide, bottom - top, side < 0 ? 0 : shade, side < 0 ? shade : 0, side < 0 ? 0 : shade, side < 0 ? shade : 0);
			for (float line : new float[] {top, bottom}) Draw.shaded(x, line, wide, 1, side < 0 ? colour & 0xFFFFFF : colour, side < 0 ? colour : colour & 0xFFFFFF, side < 0 ? colour & 0xFFFFFF : colour, side < 0 ? colour : colour & 0xFFFFFF);
		}
		Draw.text(Component.translatable(won ? "b2.mission.won" : "b2.mission.lost").getString(), cx, y, 42, 1, 2.5F, colour);
		y += Hud.u(46);
		if (won) {
			for (int i = 0; i < 5; i++) {
				float grown = Mth.clamp((t - 0.6F - i * 0.35F) / 0.25F, 0, 1);
				boolean earned = i < m.stars() && grown > 0;
				Draw.swelling(earned ? Mark.STAR : Mark.NO_STAR, cx + (i - 2) * Hud.u(54), y, 48, earned ? 1.55F - 0.55F * grown : 1, 1.4F, earned ? 0xFFFFD860 : Draw.FAINT);
			}
			y += Hud.u(58);
		}
		String[] rows = {"b2.mission.result.targets", "b2.mission.result.fighters", won ? "b2.mission.result.hull" : "b2.mission.result.lost", "b2.mission.result.time"};
		Object[][] values = {{down, all}, {m.down(), m.fighters()}, {m.hull()}, {clock(m.seconds())}};
		for (int i = 0; i < rows.length; i++) Draw.text(Component.translatable(rows[i], values[i]), cx, y + i * Hud.u(26), 19, 1, i == 2 && !won ? Draw.RED : Draw.WHITE);
	}

	/** Marks over the buildings, or over the base from far away, and over home when it is time to return. */
	static void marks(B2Entity a, float partial) {
		if (Briefing.mission() == null) return;
		Mission.Stage stage = Briefing.stage();
		Vec3 at = a.getPosition(partial);
		if (stage == Mission.Stage.RETURN || stage == Mission.Stage.ESCAPE) {
			Vec3 home = Briefing.home().add(0, 6, 0);
			int distance = (int) at.distanceTo(home);
			if (distance > 90 && !a.has(B2Entity.GROUND)) mark(home, Mark.HOME, 44, Draw.GREEN, Component.translatable("b2.mission.home"), distance);
			return;
		}
		List<MissionPayload.Target> targets = Briefing.targets();
		if (targets.isEmpty()) return;
		double far = at.subtract(Briefing.base()).horizontalDistance();
		Vec3 locked = Sight.lockedId() < 0 ? Sight.target(partial) : null, nearest = null;
		if (far > NEAR && targets.stream().noneMatch(t -> locked != null && locked.distanceToSqr(Briefing.middle(t)) < 1)) {
			mark(Briefing.base().add(0, 12, 0), Mark.DIAMOND, 48, Draw.AMBER, Component.translatable("b2.mission.base"), (int) far);
			return;
		}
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
			float[] p = Draw.project(middle);
			if (!Draw.visible(p, 26)) continue;
			seen = true;
			Draw.symbol(Mark.DIAMOND, p[0], p[1], 36, 0, Draw.RED);
			// from far away the buildings stand close together: only names that can be read, and none beside the locked target
			if (locked != null || names.stream().anyMatch(n -> Math.abs(n[0] - p[0]) < Hud.u(140) && Math.abs(n[1] - p[1]) < Hud.u(20))) continue;
			names.add(p);
			Draw.text(name(t), p[0], p[1] - Hud.u(20), 15, 1, Draw.alpha(Draw.WHITE, 0.85F));
		}
		if (aimedAt != null) {
			// its frame, or an arrow, is drawn with the other marks of the sight
			seen = true;
			float[] p = Draw.project(locked);
			if (p != null) Draw.text(aimedAt, p[0], p[1] - Hud.u(44), 16, 1, Draw.WHITE);
		}
		if (!seen && nearest != null) Hud.arrow(nearest, Draw.project(nearest) == null, 1, 44, (int) nearest.distanceTo(at), Draw.RED);
	}

	private static void mark(Vec3 at, Mark symbol, float size, int colour, Component name, int distance) {
		float[] p = Draw.project(at);
		if (!Draw.visible(p, 44)) {
			Hud.arrow(at, p == null, 1, 48, distance, colour);
			return;
		}
		Draw.symbol(symbol, p[0], p[1], size, 0, colour);
		Draw.label(name, p[0], p[1] - Hud.u(size * 0.5F + 8), 16, 1, colour);
		Draw.text(Draw.distance(distance), p[0], p[1] + Hud.u(size * 0.5F + 20), 17, 1, colour);
	}
}
