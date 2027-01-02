package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Settings;
import io.github.boyutov.b2.client.Threats;
import io.github.boyutov.b2.client.audio.Air;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import io.github.boyutov.b2.story.Who;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The breath of the one whom the player plays. He never says a word, because everybody thinks his own, but he is alive: in the scenes, when he has run, and under his mask. */
public final class Breath {
	/** How he breathes: ticks until the air is in and until it is out again, how long he waits then, how loud it is, and how far he opens his mouth. */
	private enum Way {
		CALM(19, 25, 30, 0.32F, 0), RUN(8, 9, 3, 0.66F, 0.42F), FEAR(12, 14, 5, 0.62F, 0.30F), MASK(18, 20, 46, 1, 0);

		final String name = name().toLowerCase(Locale.ROOT);
		final int in, out, rest;
		final float loud, open;

		Way(int in, int out, int rest, float loud, float open) {
			this.in = in;
			this.out = out;
			this.rest = rest;
			this.loud = loud;
			this.open = open;
		}
	}

	/** Something that happens once. In the first part of its ticks the air goes in, in the rest of them it goes out. */
	private enum Once {
		GASP(9, 9, 0.85F), SIGH(54, 19, 0.28F), RELIEF(25, 0, 0.34F), PAIN(30, 11, 0.32F), SOB(42, 18, 0.48F), PUFF(10, 0, 0), PRESS(14, 6, 0);

		final int ticks, in;
		final float open;

		Once(int ticks, int in, float open) {
			this.ticks = ticks;
			this.in = in;
			this.open = open;
		}
	}

	/** Nobody hears him from farther away, blocks. */
	private static final double NEAR = 7;
	/** So many breaths pass before he sighs or sobs again. */
	private static final int SELDOM = 6;

	/** Who it is: somebody in a scene, or -1 for the player himself. */
	private static int whose = -1;
	private static @Nullable Mood felt;
	/** How full his lungs are, and where that goes: to this level, in so many ticks. */
	private static float full, fullOld, goal, step;
	/** How far his mouth is open, and how far it will be for so many ticks. */
	private static float open, openOld, wide;
	private static int mouthFor;
	private static int wait, turn, breaths, pressed, flinched;
	private static boolean drawn;
	/** How far he has run, and how much he has to bear in the cockpit, 0 to 1. */
	private static float effort, tense;

	private Breath() {
	}

	static void clear() {
		whose = -1;
		felt = null;
		full = fullOld = goal = effort = tense = open = openOld = 0;
		wait = turn = breaths = pressed = flinched = 0;
		drawn = false;
	}

	/** How full the lungs of somebody are, 0 to 1, or -1 when it is not he whose breath is heard. */
	public static float lungs(int id, float partial) {
		return id == whose && id >= 0 ? Mth.lerp(partial, fullOld, full) : -1;
	}

	/** How far his mouth is open, 0 to 1: nobody gasps with his lips shut. */
	public static float mouth(int id, float partial) {
		return id == whose && id >= 0 ? Mth.lerp(partial, openOld, open) : 0;
	}

	/** Something that he does now, because the story wants it: gasp, sigh, relief, pain, sob. */
	static void once(String what) {
		for (Once o : Once.values()) if (o.name().equalsIgnoreCase(what)) once(o, him(), 0.8F);
	}

	/** Something has blown up beside him. */
	static void flinch() {
		if (Minecraft.getInstance().player == null || Minecraft.getInstance().player.getVehicle() != null || Director.active() || flinched > 0) return;
		flinched = 90;
		once(Once.GASP, null, 0.65F);
	}

	public static void tick(Minecraft game) {
		if (flinched > 0) flinched--;
		fullOld = full;
		full = Mth.approach(full, goal, step);
		openOld = open;
		float lips = --mouthFor > 0 ? wide : 0;
		open += (lips - open) * (lips > open ? 0.55F : 0.22F);
		// what has gone in goes out again
		if (turn > 0 && --turn == 0) go(0, Math.max(6, wait - 6));
		if (game.player == null || !Settings.get().breath) return;
		PersonEntity him = him();
		int id = him == null ? -1 : him.getId();
		if (id != whose) {
			// another scene: he does not begin with a sigh there
			whose = id;
			felt = him == null ? null : him.mood();
			wait = Math.min(wait, 6);
			drawn = false;
		}
		effort = Mth.clamp(effort + (game.player.isSprinting() && game.player.getVehicle() == null ? 1 / 200F : -1 / 240F), 0, 1);
		wait--;
		if (him != null) seen(him);
		else if (Director.active()) tense *= 0.99F;
		else if (game.player.getVehicle() instanceof B2Entity a) fly(a);
		else if (Stage.here() && effort > 0.22F && game.options.getCameraType().isFirstPerson()) next(Way.RUN, null, effort, 1 + (1 - effort) * 4);
	}

	/** Who stands for him in this scene, if the camera is near enough to hear him. */
	private static @Nullable PersonEntity him() {
		Minecraft game = Minecraft.getInstance();
		if (!Director.active() || game.level == null) return null;
		Vec3 eye = game.gameRenderer.getMainCamera().position();
		B2Entity ride = Director.ride();
		PersonEntity best = null;
		double least = NEAR;
		for (Entity e : game.level.entitiesForRendering()) {
			// with friends in the same scene everybody hears himself
			if (!(e instanceof PersonEntity p) || p.who() != Who.YOU || p.stands() >= 0 && p.stands() != game.player.getId()) continue;
			// what flies along with the camera is somewhere else between two ticks
			double far = p.carrier() != null && p.carrier() == ride ? 2 : p.getEyePosition().distanceTo(eye);
			// he is left out of the picture when it is seen with his eyes
			if (far < least && (far < 1.5 || !Director.without(p.getId()))) {
				least = far;
				best = p;
			}
		}
		return best;
	}

	/** In a scene he breathes as he feels, and whatever he begins to feel is heard at once. */
	private static void seen(PersonEntity p) {
		Mood now = p.mood(), was = felt;
		felt = now;
		if (now != was && was != null) {
			boolean bad = was == Mood.FEAR || was == Mood.PAIN || was == Mood.CRY || was == Mood.SAD || was == Mood.WORRY || was == Mood.SURPRISE;
			Once o = switch (now) {
				case SURPRISE -> Once.GASP;
				case FEAR -> was == Mood.SURPRISE ? null : Once.GASP;
				case PAIN -> Once.PAIN;
				case CRY -> Once.SOB;
				case SAD -> Once.SIGH;
				case TIRED -> Once.RELIEF;
				case ANGRY, STERN -> Once.PUFF;
				case CALM, TENDER, SMILE, GRIN -> bad ? Once.RELIEF : null;
				default -> null;
			};
			if (o != null) {
				once(o, p, 0.8F);
				return;
			}
		}
		boolean runs = p.getDeltaMovement().horizontalDistance() > 0.16 || new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo).length() > 0.16;
		if (runs) next(Way.RUN, p, 1, 1);
		else switch (now) {
			case FEAR, SURPRISE -> next(Way.FEAR, p, 1, 1);
			case PAIN -> next(Way.FEAR, p, 0.9F, 2, Once.PAIN);
			case CRY -> next(Way.FEAR, p, 0.65F, 4.5F, Once.SOB);
			case WORRY -> next(Way.FEAR, p, 0.5F, 4);
			case TIRED -> next(Way.CALM, p, 1.1F, 0.8F, Once.SIGH);
			case ANGRY -> next(Way.CALM, p, 1.2F, 0.5F);
			case SAD -> next(Way.CALM, p, 1, 1, Once.SIGH);
			case ASLEEP -> next(Way.CALM, p, 0.9F, 1.5F);
			default -> next(Way.CALM, p, 0.7F, 1);
		}
	}

	/** Under the mask, or without one in a bomber: the more there is to bear, the faster. In a tight turn he presses. */
	private static void fly(B2Entity a) {
		float load = Math.abs(a.load()), bears = Math.max(Mth.clamp((load - 3) / 4, 0, 1), Mth.clamp((38 - a.hull()) / 38, 0, 0.8F));
		if (!Threats.rockets.isEmpty()) bears = Math.max(bears, 0.9F);
		// nothing that he looks at works any more
		if (Stage.here()) bears = Math.max(bears, Math.min(0.75F, Stage.noise() * 1.1F));
		tense += (bears - tense) * (bears > tense ? 0.07F : 0.006F);
		if (!Air.inside(a) || a.has(B2Entity.DYING)) return;
		pressed = load > 5.2F ? pressed + 1 : 0;
		boolean mask = !a.hasBay();
		if (mask && pressed > 9) {
			if (wait <= 0) once(Once.PRESS, null, 0.75F);
			return;
		}
		// in calm flight one can just make it out
		float loud = 0.045F + 0.5F * tense;
		next(mask ? Way.MASK : tense > 0.4F ? Way.FEAR : Way.CALM, null, mask ? loud : loud * 0.9F, 1 - 0.94F * tense);
	}

	private static void next(Way way, @Nullable PersonEntity who, float loud, float rest) {
		next(way, who, loud, rest, null);
	}

	/** In or out, when it is time. @param rest how much longer than usual he waits before he draws breath again, @param also what he does now and then instead */
	private static void next(Way way, @Nullable PersonEntity who, float loud, float rest, @Nullable Once also) {
		if (wait > 0) return;
		drawn = !drawn;
		turn = 0;
		if (drawn && also != null && ++breaths % SELDOM == 0) {
			once(also, who, 0.65F);
			return;
		}
		int ticks = drawn ? way.in : way.out;
		float slower = way == Way.MASK ? 1.15F - 0.35F * tense : 1;
		go(drawn ? 1 : 0, ticks);
		speak(way.open, ticks);
		wait = Math.round(ticks * slower) + (drawn ? 1 : Math.round(way.rest * rest * (0.85F + 0.3F * (float) Math.random())));
		play("breath_" + way.name + (drawn ? "_in" : "_out"), who, loud * way.loud);
	}

	private static void once(Once o, @Nullable PersonEntity who, float loud) {
		turn = o.in;
		go(o.in > 0 ? 1 : 0, o.in > 0 ? o.in : o.ticks);
		speak(o.open, o.ticks);
		wait = o.ticks + 6;
		drawn = false;
		play("breath_" + o.name().toLowerCase(Locale.ROOT), who, loud);
	}

	private static void go(float to, int ticks) {
		goal = to;
		step = Math.max(0.01F, Math.abs(to - full) / Math.max(1, ticks));
	}

	private static void speak(float how, int ticks) {
		wide = how;
		mouthFor = ticks;
	}

	private static void play(String name, @Nullable PersonEntity who, float loud) {
		// whoever speaks is more important
		if (Stage.others() < 0.9F) loud *= 0.4F;
		Minecraft game = Minecraft.getInstance();
		if (who != null && who.carrier() == null) loud *= (float) Mth.clamp(1.3 - who.getEyePosition().distanceTo(game.gameRenderer.getMainCamera().position()) / NEAR, 0, 1);
		if (loud > 0.02F) game.getSoundManager().play(Speaker.of(B2Registry.sound(name), who, loud, 0.97F + 0.06F * (float) Math.random()));
	}
}
