package io.github.boyutov.b2.story.episode;

import static io.github.boyutov.b2.entity.PersonEntity.RUN;
import static io.github.boyutov.b2.entity.PersonEntity.STROLL;
import static io.github.boyutov.b2.entity.PersonEntity.WALK;
import static io.github.boyutov.b2.story.land.Skala.F;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.story.Lines;
import io.github.boyutov.b2.story.Rings;
import io.github.boyutov.b2.story.Shot;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.story.land.Port;
import io.github.boyutov.b2.story.land.Ruin;
import io.github.boyutov.b2.story.land.Skala;
import io.github.boyutov.b2.world.Land;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The first morning of the war: bombers over the strait, a runway full of craters, and a recording that somebody wants to have. */
public final class Alarm extends Air {
	private static final Vec3 HANGAR = new Vec3(Skala.HANGAR_X, F, Skala.HANGAR_Z[0] + 0.5);
	/** The northern end of the old taxiway. The way from here to the sea is long enough. */
	private static final Vec3 END_OF_TAXIWAY = new Vec3(Skala.TAXI_X + 0.5, F, -2352);
	/** The way down to the old taxiway from the sea. */
	private static final List<Vec3> GLIDE = Peace.GLIDE.stream().map(p -> new Vec3(Skala.TAXI_X + 0.5, p.y, p.z)).toList();
	/** What the bombers can hit when they come through. */
	private static final List<Vec3> AIMS = List.of(new Vec3(-4357, F + 2, -2444), new Vec3(-4378, F + 6, -2132), new Vec3(-4430, F + 6, -2264), new Vec3(-4470, F, -2200));

	/** From here on, by its z, a bomber cannot be stopped any more. */
	private static final double DROP = -1960;
	/** About how many seconds everybody watches what happens in the first one that burns. */
	private static final double SCENE = 22;

	/** Where the players are when they begin with a part in the air. */
	private static final Vec3 RAID = new Vec3(-4520, 210, -1720), FIGHTERS = new Vec3(-4520, 400, 200), RAM = new Vec3(-4520, 380, 700), BACK = new Vec3(-4520, 300, 1050);

	/** One of the four, and what has become of it. */
	private static final class Bomber {
		HeavyEntity it;
		boolean down, through;
	}

	private final List<Bomber> bombers = new ArrayList<>();
	private final List<FighterEntity> hunters = new ArrayList<>();
	/** Bombers that have got through and whose bombs have not fallen yet. */
	private int falling;
	private boolean told, filming, inside;
	/** The camera is in the burning aircraft, and the friends speak with each other: neither may interrupt the other. */
	private boolean burns, calls;
	private WingmanEntity oskar, nora;

	public Alarm(Story story) {
		super(story, "alarm");
		part("siren", this::siren);
		part("scramble", this::scramble);
		part("raid", this::raid);
		part("fighters", this::fighters);
		part("ram", this::ram);
		part("return", this::back);
		part("ashes", this::ashes);
		part("tape", this::tape);
		part("veil", this::veil);
	}

	@Override
	protected String surroundings(String part) {
		return switch (part) {
			case "siren", "tape", "veil" -> "";
			case "return", "ashes" -> "ash";
			default -> "war";
		};
	}

	@Override
	protected Vec3 opens(String part) {
		return switch (part) {
			case "raid" -> RAID;
			case "fighters" -> FIGHTERS;
			case "ram" -> RAM;
			case "return" -> BACK;
			default -> super.opens(part);
		};
	}

	@Override
	protected String next() {
		return "alarm";
	}

	@Override
	protected String downed() {
		return "down";
	}

	/** It is his first battle. */
	@Override
	protected float tender() {
		return super.tender() * 0.8F;
	}

	// ---- the siren ---------------------------------------------------------------------------------------------------------------------------

	/** The base as it is from this morning on. */
	private void craters() {
		List<Vec3> holes = new ArrayList<>();
		for (int i = 0; i < 5; i++) holes.add(new Vec3(Skala.RUNWAY_X + (i % 2 == 0 ? -4 : 5), F, -2330 + i * 72));
		// the canteen and the quarters
		List<Vec3> places = new ArrayList<>(List.of(new Vec3(-4440, F, -2057), new Vec3(-4370, F, -2078)));
		places.addAll(holes);
		// the land has to be there before, or the whole game would stand still and wait for it
		until(90, () -> there(places, 26));
		game(() -> {
			for (int i = 0; i < 5; i++) if (flying()) scar(holes.get(i), i > 2);
			else crater(holes.get(i), i > 2);
			Ruin.canteen(level);
			Ruin.panes(level);
		});
	}

	private void siren() {
		park();
		asleep();
		PersonEntity guard = person(Who.GUARD, -4406, F, -2088, 150), yuna = person(Who.YUNA, HANGAR.x + 6, F, HANGAR.z + 6, 90);
		game(() -> yuna.hurt(true));
		note("craters", 1);
		place(new Vec3(-4397, F, -2079), 90, 0);
		look(guard, lead());
		guard.act(Gesture.BECKON);
		mood(guard, Mood.FEAR);
		settle(5);
		light(0.4);
		title("alarm", 4);
		tell("alarm.guard1");
		goal("hangar");
		hint("run");
		mark("hangar", HANGAR.add(2, 1, 4), "hangar");
		beside(this::bombs);
		// they lie where it has caught them
		fallen(Who.TECH, -4418.5, -2083.5, 40, Gesture.PRONE);
		fallen(Who.GUARD, -4430.5, -2079.2, -70, Gesture.FALLEN);
		PersonEntity hurt = fallen(Who.GUARD, -4409.4, -2075.6, 110, Gesture.WOUNDED);
		mood(hurt, Mood.PAIN);
		send(guard, RUN, new Vec3(-4411, F, -2093), new Vec3(-4419, F, -2101.5));
		until(60, () -> far(-4417, -2100) < 9 || far(-4441, -2122) < 16);
		noMark("hangar");
		noHint();
		noGoal();
		hush();
		friend(guard);
		mark("hangar", HANGAR.add(2, 1, 4), "hangar");
		goal("hangar");
		until(() -> far(HANGAR.x + 4, HANGAR.z + 2) < 17 || aboard());
		noMark("hangar");
		look(yuna, lead());
		mood(yuna, Mood.FEAR);
		tell("alarm.yuna1");
		goal("board");
		hint("board");
		mark("jet", plane(), "jet");
		until(this::aboard);
		noMark("jet");
		noHint();
		done();
		silence();
		into(yuna);
		empty();
	}

	/** Somebody is still up there. */
	private void bombs() {
		while (true) {
			pause(4 + 5 * Math.random());
			double a = Math.random() * Math.PI * 2;
			Vec3 at = new Vec3(-4640 + Math.cos(a) * 60, F, -2250 + Math.sin(a) * 160);
			sound("bomb_fall", at.add(0, 12, 0), 2, 1);
			pause(0.7);
			game(() -> crater(at, false));
		}
	}

	/** Somebody whose name the player does not know. */
	private PersonEntity somebody(Who who, Vec3 at, float yaw, Gesture how) {
		return game(() -> {
			PersonEntity p = new PersonEntity(B2Registry.PERSON, level);
			p.who(who);
			p.nameless = true;
			p.put(at, yaw);
			p.stay(how);
			return add(p);
		});
	}

	private PersonEntity fallen(Who who, double x, double z, float yaw, Gesture how) {
		PersonEntity p = somebody(who, new Vec3(x, F, z), yaw, how);
		game(() -> p.hurt(true));
		return p;
	}

	/** The last quiet minutes: one of them sleeps, and one of them bakes a cake. */
	private void asleep() {
		hour(4.75);
		weather(0, 0);
		music(null, 1);
		Vec3 bed = new Vec3(-4389.75, F + 5.06, -2084.5), floor = new Vec3(-4387.3, F + 4, -2082.6);
		vanish(-4398, F - 6, -2078);
		scene(() -> {
			tone("dawn");
			PersonEntity me = self(bed, -90);
			me.stay(Gesture.SLEEP);
			mood(me, Mood.ASLEEP);
			open(Shot.of(8).steady().key(-4388.0, F + 6.05, -2081.6, -4390.2, F + 5.25, -2084.3, 42).key(-4388.7, F + 5.95, -2082.4, -4390.5, F + 5.28, -2084.4, 34).sharp(me).soft(0.7));
			light(1.8);
			sound("gulls", 0.35, 1);
			caption("siren");
			pause(5.2);
			bakes();
			// the wave is there before the sound
			hour(5.2);
			ink();
			black();
			pause(0.55);
			tone("war");
			mood(me, Mood.PAIN);
			film(Shot.of(6).steady().key(-4385.2, F + 4.6, -2081.9, floor.x - 0.6, F + 4.5, floor.z - 0.4, 50).key(-4385.5, F + 4.5, -2081.8, floor.x - 0.4, F + 4.4, floor.z - 0.2, 44).sharp(me).hand(1.8));
			game(() -> Ruin.panes(level));
			fling(me, floor, Gesture.PRONE);
			air("dust");
			light(0.05);
			jolt(2.4);
			sound("glass", 0.9, 0.8);
			sound("rumble", 1, 0.8);
			sound("ringing", 0.9, 1);
			pause(2.3);
			me.stay(Gesture.DUCK);
			mood(me, Mood.FEAR);
			pause(0.9);
			me.stay(Gesture.NONE);
			sound("siren", new Vec3(-4474, F + 30, -2090), 6, 1);
			music("battle", 6);
			tell("alarm.vera1");
			game(() -> me.walk(WALK, List.of(new Vec3(-4389.9, F + 4, -2082.9))));
			pause(0.8);
			// there is fire behind the window
			look(me, new Vec3(-4440, F + 3, -2070));
			film(Shot.of(5).steady().key(-4387.9, F + 5.72, -2082.3, -4391.5, F + 5.45, -2083.1, 46).key(-4388.5, F + 5.70, -2082.5, -4391.5, F + 5.45, -2083.0, 42).sharp(me).hand(1.2));
			pause(1.3);
			mood(me, Mood.SURPRISE);
			film(Shot.of(4).steady().key(-4391.1, F + 5.62, -2081.2, me.getX(), F + 5.5, me.getZ(), 34).key(-4391.0, F + 5.62, -2081.4, me.getX(), F + 5.52, me.getZ(), 31).sharp(me).hand(1.2));
			pause(1.7);
			remove(me);
			air("ash");
			runway();
			dark(0.4);
		});
		empty();
	}

	/** In the kitchen. It is going to be for Saturday. */
	private void bakes() {
		double x = -4456, z = -2068;
		dark(0.7);
		aside(new Vec3(x + 12, F, z + 12));
		tone("lamp");
		PersonEntity cook = person(Who.COOK, x + 23.62, F, z + 2.55, 90);
		game(() -> {
			cook.look(new Vec3(x + 21.0, F + 1.42, z + 3.0));
			cook.aim(new Vec3(x + 22.75, F + 1.62, z + 2.45));
			cook.stay(Gesture.TAKE);
		});
		mood(cook, Mood.TENDER);
		open(Shot.of(10).steady().key(x + 20.9, F + 1.84, z + 3.9, x + 23.3, F + 1.40, z + 2.55, 42).key(x + 21.4, F + 1.76, z + 3.5, x + 23.4, F + 1.45, z + 2.55, 37).sharp(cook).soft(0.8));
		light(0.8);
		breathe("fx.cook.hum", 1.9);
		say("alarm.cook1");
		pause(0.9);
		// the cups begin to tremble
		sound("rumble", 0.5, 1.3);
		jolt(0.25);
		pause(0.5);
		mood(cook, Mood.SURPRISE);
		game(() -> {
			cook.stay(Gesture.NONE);
			cook.noAim();
			cook.look(new Vec3(x + 9.5, F + 3, z - 6));
		});
		jolt(0.4);
		film(Shot.of(3).steady().key(x + 22.1, F + 1.72, z + 1.35, x + 23.62, F + 1.5, z + 2.55, 34).key(x + 22.25, F + 1.70, z + 1.5, x + 23.62, F + 1.52, z + 2.55, 29).sharp(cook));
		sound("jet_low", 1, 1);
		pause(1.25);
		show("flash", "short");
		ink();
		// and from outside
		remove(cook);
		PersonEntity one = somebody(Who.TECH, new Vec3(-4437.5, F, -2072.5), 20, Gesture.NONE), two = somebody(Who.GUARD, new Vec3(-4442.5, F, -2074.0), -60, Gesture.NONE);
		film(Shot.of(4).steady().key(-4415.5, F + 1.3, -2083.5, -4435, F + 3.5, -2066, 54).key(-4415, F + 1.4, -2084, -4435, F + 4.5, -2066, 56).hand(1.5));
		game(() -> {
			crater(new Vec3(-4429, F + 1, -2063), true);
			crater(new Vec3(-4434, F + 2, -2060), true);
			Ruin.canteen(level);
			one.hurt(true);
			two.hurt(true);
		});
		sound("hit_low", 1, 0.9);
		around("war");
		jolt(3);
		fling(one, new Vec3(-4431.5, F, -2079.6), Gesture.PRONE);
		fling(two, new Vec3(-4438.0, F, -2080.8), Gesture.FALLEN);
		pause(1.9);
	}

	/** Two of them come in low over the bay and leave the runway behind them in pieces. */
	private void runway() {
		aside(new Vec3(-4538, F, -2130));
		WingmanEntity a = intruder(new Vec3(-4592, 128, -1660), new Vec3(0, 0, -100)), b = intruder(new Vec3(-4562, 136, -1590), new Vec3(0, 0, -100));
		game(() -> {
			a.auto().fly(20, List.of(new Vec3(-4596, 112, -1900), new Vec3(-4600, 108, -2350), new Vec3(-4640, 230, -3000)), 104);
			b.auto().fly(20, List.of(new Vec3(-4570, 118, -1900), new Vec3(-4590, 112, -2350), new Vec3(-4480, 240, -3000)), 104);
		});
		PersonEntity one = somebody(Who.TECH, new Vec3(-4551, F, -2127), 160, Gesture.NONE), two = somebody(Who.GUARD, new Vec3(-4556, F, -2131), 170, Gesture.NONE);
		game(() -> {
			one.mood(Mood.FEAR);
			two.mood(Mood.FEAR);
		});
		send(one, RUN, new Vec3(-4544, F, -2146));
		send(two, RUN, new Vec3(-4549, F, -2152));
		// they come nearer, roar past, and the ground goes up behind them
		film(Shot.of(9).watch(a, Shot.PLACE).key(-4538, F + 3, -2136, 0, 2, 0, 30).key(-4538, F + 3, -2136, 0, 2, 0, 52).key(-4538, F + 3.2, -2137, 0, 2, 0, 60).hand(1.2));
		until(8, () -> a.getZ() < -1965);
		for (int i = 0; i < 5; i++) {
			int n = 4 - i;
			game(() -> crater(new Vec3(Skala.RUNWAY_X + (n % 2 == 0 ? -4 : 5), F, -2330 + n * 72), n > 2));
			jolt(1.6);
			exactly(0.42);
			if (i == 1) {
				film(Shot.of(5).key(-4538, F + 2.2, -2137, -4598, F + 8, -2150, 58).key(-4540, F + 2.6, -2139, -4604, F + 12, -2290, 54).hand(1.8));
				game(() -> {
					one.hurt(true);
					two.hurt(true);
				});
				fling(two, new Vec3(-4546, F, -2149.5), Gesture.PRONE);
			}
			if (i == 2) fling(one, new Vec3(-4543.4, F, -2145.0), Gesture.FALLEN);
		}
		pause(2.4);
		remove(a);
		remove(b);
	}

	/** He wanted to marry on Saturday. */
	private void friend(PersonEntity guard) {
		Vec3 p = new Vec3(-4420, F, -2102), hit = p.add(6.5, 0, 6);
		aside(p);
		scene(() -> {
			tone("war");
			air("ash");
			PersonEntity me = self(p.add(7.6, 0, 6.4), 142);
			mood(me, Mood.FEAR);
			jump(guard, p.add(3.6, 0, 5.4), p);
			mood(guard, Mood.FEAR);
			send(me, RUN, p.add(1.9, 0, -0.2));
			send(guard, RUN, p.add(-1.6, 0, -1.9));
			film(Shot.of(3).steady().key(p.x - 3.7, F + 0.95, p.z - 5.2, p.x + 3.0, F + 1.35, p.z + 3.6, 44).key(p.x - 4.1, F + 0.95, p.z - 5.8, p.x + 0.6, F + 1.30, p.z + 0.4, 42).sharp(guard).hand(1.9));
			pause(1.15);
			sound("bomb_fall", p.add(0, 14, 0), 1.6, 1.2);
			pause(0.45);
			// he hears it first
			game(() -> {
				guard.walk(0, List.of());
				guard.look(p.add(6, 18, 12));
				me.look(guard);
			});
			film(Shot.of(2).steady().key(p.x - 2.9, F + 1.64, p.z - 3.3, guard.getX(), F + 1.52, guard.getZ(), 34).key(p.x - 2.7, F + 1.62, p.z - 3.1, guard.getX(), F + 1.54, guard.getZ(), 29).sharp(guard).hand(1.6));
			tell("alarm.guard2");
			pause(0.55);
			Vec3 mine = game(me::position);
			slow(0.45);
			film(Shot.of(1.4).steady().key(mine.x - 3.4, F + 0.7, mine.z + 1.2, mine.x - 0.3, F + 1.3, mine.z - 0.4, 46).key(mine.x - 3.6, F + 0.7, mine.z + 1.1, mine.x, F + 1.0, mine.z - 0.2, 46).hand(1.2));
			fling(guard, mine.add(-0.35, 0, 0.1), Gesture.PRONE);
			me.stay(Gesture.DUCK);
			pause(0.28);
			game(() -> crater(hit, false));
			slow(1);
			show("flash", "short");
			ink();
			black();
			hush();
			sound("hit_low", 1, 0.8);
			sound("ringing", 1, 1);
			music(null, 0.5);
			jolt(3);
			fires(p, new double[][] {{4.5, 0.5}, {5.5, 3}, {3.5, 7.5}, {-5.5, 5}, {-6.5, -1}, {1.5, -6}, {8.5, 0.5}, {-2.5, 8}, {7, -4}, {-4, -5.5}});
			// he lies with his feet to the fire, and the other one kneels at his left side
			Vec3 lies = p.add(-0.75, 0, 1.35), feet = new Vec3(0.309, 0, 0.951), side = new Vec3(0.951, 0, -0.309);
			game(() -> {
				me.put(p.add(0.9, 0, 0.3), 100);
				me.stay(Gesture.PRONE);
				me.mood(Mood.ASLEEP);
				guard.put(lies, -18);
				guard.hurt(true);
				guard.stay(Gesture.WOUNDED);
				guard.mood(Mood.PAIN);
				guard.look((Entity) null);
			});
			pause(1.6);
			// the world comes back without any sound
			film(at(me, 0.42, 0.80 * cheek(me), 0.10, 46, 0.12, 5).soft(1.1).without(cheek(me) > 0 ? guard : null));
			light(1.1);
			pause(0.9);
			mood(me, Mood.PAIN);
			pause(1.4);
			look(me, guard);
			me.stay(Gesture.DUCK);
			pause(0.8);
			mood(me, Mood.FEAR);
			game(() -> {
				me.put(lies.add(feet.scale(0.10)).add(side.scale(0.74)), 109);
				me.stay(Gesture.PRESS);
				me.aim(lies.subtract(feet.scale(0.24)).add(0, 0.30, 0));
				me.look(guard);
				guard.look(me);
			});
			music("loss", 4);
			// over his head to the one who tries to stop the blood
			Vec3 head = head(guard), mine2 = head(me), chest = lies.subtract(feet.scale(0.4)).add(side.scale(0.2)).add(0, 0.55, 0);
			Vec3 over = head.subtract(feet.scale(0.95)).subtract(side.scale(1.15)).add(0, 0.60, 0), to = mine2.subtract(0, 0.16, 0);
			film(Shot.of(6).steady().key(over, to, 44).key(over.add(to.subtract(over).scale(0.10)), to, 41).sharp(me).hand(1.3));
			pause(1.8);
			mood(guard, Mood.TENDER);
			Vec3 face = head.add(feet.scale(0.08)).add(0, 0.07, 0), near = face.add(feet.scale(0.27)).add(side.scale(0.80)).add(0, 0.55, 0);
			film(Shot.of(8).steady().key(near, face, 43, 28).key(near.add(face.subtract(near).scale(0.10)), face, 40, 26).sharp(guard).hand(1.0));
			say("alarm.guard3");
			mood(me, Mood.CRY);
			// how he sees him
			Vec3 up = head.add(feet.scale(0.12)).add(0, 0.22, 0);
			film(Shot.of(4).steady().key(up, mine2, 50).key(up.add(mine2.subtract(up).scale(0.08)), mine2, 46).sharp(me).without(guard).hand(1.0));
			me.act(Gesture.SHAKE);
			pause(1.5);
			// and how he is seen
			Vec3 eyes = face.add(feet.scale(0.68)).add(side.scale(0.05)).add(0, 0.70, 0);
			look(guard, eyes);
			film(Shot.of(11).steady().key(eyes, face, 42).key(eyes.add(face.subtract(eyes).scale(0.15)), face, 39).sharp(guard).without(me).hand(0.9));
			mood(guard, Mood.CRY);
			say("alarm.guard4");
			mood(guard, Mood.TENDER);
			pause(0.7);
			breathe("fx.guard.breath", 0);
			guard.stay(Gesture.GONE);
			pause(0.5);
			mood(guard, Mood.CALM);
			sound("heart", 0.9, 0.8);
			pause(1.7);
			// his hand has opened
			Vec3 ring = lies.add(feet.scale(0.14)).subtract(side.scale(0.92));
			Entity gold = prop(new ItemStack(Items.GOLD_NUGGET), ring.add(0, 0.03, 0), new Quaternionf().rotationX((float) Math.PI / 2).rotateZ(0.6F), 0.30F);
			pause(0.1);
			film(Shot.of(4).steady().key(ring.add(feet.scale(0.46)).subtract(side.scale(0.52)).add(0, 0.34, 0), ring.add(side.scale(0.12)).add(0, 0.05, 0), 40).key(ring.add(feet.scale(0.40)).subtract(side.scale(0.44)).add(0, 0.28, 0), ring.add(side.scale(0.08)).add(0, 0.05, 0), 36).without(me).hand(0.7));
			pause(1.9);
			film(Shot.of(4).steady().key(up, mine2, 46).key(up.add(mine2.subtract(up).scale(0.12)), mine2, 41).sharp(me).without(guard).hand(0.8));
			pause(1.2);
			mood(me, Mood.CRY);
			pause(0.9);
			remove(gold);
			game(() -> {
				me.noAim();
				me.stay(Gesture.CRADLE);
				me.hold(new ItemStack(Items.GOLD_NUGGET));
			});
			// nobody hears it, not even he himself
			sound("ringing", 0.9, 0.9);
			pause(0.5);
			mood(me, Mood.PAIN);
			game(() -> me.look(lies.add(0, 9, -2)));
			film(Shot.of(6.5).steady().key(chest.subtract(side.scale(1.9)).add(0, 0.9, 0), chest.add(0, 0.35, 0), 42).key(p.x - 6.0, F + 7.5, p.z - 5.0, p.x - 0.5, F + 0.8, p.z + 1.2, 48).key(p.x - 10, F + 16, p.z - 11, p.x + 1, F + 1, p.z + 9, 56).sharp(me).soft(0.4).hand(0.8));
			pause(4.6);
			music("battle", 5);
			sound("siren", new Vec3(-4474, F + 30, -2090), 6, 1);
			tell("alarm.vera14");
			game(() -> {
				me.look((Entity) null);
				me.put(p.add(0.6, 0, 0.2), 130);
				me.stay(Gesture.HOLD_UP);
				me.hold(new ItemStack(Items.GOLD_NUGGET));
			});
			mood(me, Mood.SAD);
			film(Shot.of(4).steady().key(p.x - 0.5, F + 1.58, p.z - 0.9, p.x + 0.5, F + 1.34, p.z + 0.1, 34).key(p.x - 0.42, F + 1.58, p.z - 0.8, p.x + 0.5, F + 1.38, p.z + 0.1, 30).sharp(me));
			pause(1.9);
			mood(me, Mood.ANGRY);
			pause(1.0);
			until(3, this::quiet);
			// somebody has to be held back from the fire
			PersonEntity tech = person(Who.TECH, -4434.6, F, -2077.5, 20), other = somebody(Who.GUARD, new Vec3(-4436.6, F, -2078.6), 20, Gesture.NONE);
			mood(tech, Mood.CRY);
			mood(other, Mood.FEAR);
			look(tech, new Vec3(-4430, F + 2, -2064));
			tech.stay(Gesture.REACH);
			film(Shot.of(5).steady().key(-4437.2, F + 1.5, -2084.5, -4434, F + 1.9, -2072, 42).key(-4436.9, F + 1.5, -2083.6, -4434, F + 1.8, -2072, 40).sharp(tech).hand(1.7));
			send(other, RUN, new Vec3(-4435.3, F, -2078.2));
			tell("alarm.tech1");
			pause(0.8);
			game(() -> other.face(new Vec3(-4434, F, -2074)));
			other.stay(Gesture.HUG);
			pause(1.0);
			until(3, this::quiet);
			breathe("fx.tech.cry", 1.1);
			wake(me);
		});
		note("ring", 1);
		remember(Who.GUARD, "ring", 1);
	}

	/** Flames on the grass, in some places around another one. */
	private void fires(Vec3 at, double[][] where) {
		game(() -> {
			for (double[] w : where) {
				BlockPos b = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at.x + w[0], at.y, at.z + w[1]));
				if (Math.abs(b.getY() - at.y) > 2 || !level.getBlockState(b).isAir()) continue;
				level.setBlockAndUpdate(b, Blocks.FIRE.defaultBlockState());
				Story.scarred(level, ChunkPos.asLong(b));
			}
		});
	}

	/** The glass closes. Nothing is as it was the evening before. */
	private void into(PersonEntity yuna) {
		scene(() -> {
			tone("war");
			JetEntity mine = plane();
			if (mine == null) return;
			PersonEntity me = pilot(Who.YOU, mine);
			mood(me, Mood.SAD);
			mood(yuna, Mood.CRY);
			look(yuna, mine);
			film(Shot.of(5).steady().key(HANGAR.x + 8.6, F + 1.5, HANGAR.z + 4.0, yuna.getX(), F + 1.5, yuna.getZ(), 36).key(HANGAR.x + 8.4, F + 1.5, HANGAR.z + 4.3, yuna.getX(), F + 1.52, yuna.getZ(), 31).sharp(yuna).hand(1.1));
			pause(0.4);
			say("alarm.yuna2");
			film(panel(mine, me, 3));
			sound("switch", 0.8, 1);
			pause(1.2);
			film(eyes(mine, me, 4));
			pause(0.9);
			mood(me, Mood.ANGRY);
			sound("switch", 0.8, 1.2);
			pause(1.3);
			dark(0.5);
		});
	}

	/** An aircraft of the south that only flies by. */
	private WingmanEntity intruder(Vec3 at, Vec3 speed) {
		WingmanEntity w = wingman(null, at, 180);
		game(() -> {
			w.paint(JetEntity.SOUTH);
			w.target(true);
			w.spare(true);
			w.auto().wheels(false);
			w.auto().put(at, speed);
		});
		return w;
	}

	private void scramble() {
		hour(5.4);
		weather(0, 0);
		music("battle", 4);
		if (cold) craters();
		queue(END_OF_TAXIWAY, 0, 24);
		settle(8);
		light(0.8);
		tell("alarm.vera2");
		goal("scramble");
		hint("throttle");
		beside(this::chase);
		until(() -> speed() > 60 || flying());
		hint("straight");
		until(() -> speed() > 138 || flying());
		if (!flying()) hint("rotate");
		until(() -> flying() && height() > 40);
		done();
		hint("gear_up");
		until(14, () -> !plane().has(B2Entity.GEAR));
		noHint();
		silence();
	}

	/** One of them comes back over the airfield while the player rolls, and what he drops falls beside the taxiway. */
	private void chase() {
		until(() -> speed() > 16);
		WingmanEntity a = intruder(new Vec3(-4470, 175, -2990), new Vec3(-6, 0, 108));
		game(() -> a.auto().fly(16, List.of(new Vec3(-4540, 122, -2420), new Vec3(-4556, 116, -2100), new Vec3(-4500, 170, -1500), new Vec3(-3900, 330, -200), new Vec3(-3000, 420, 1500)), 108));
		until(12, () -> a.getZ() > -2330);
		for (int i = 0; i < 6; i++) {
			game(() -> crater(new Vec3(a.getX() - 6 + Math.random() * 12, F, a.getZ() - 34), Math.random() < 0.3));
			pause(0.3);
		}
		pause(14);
		remove(a);
	}

	// ---- the battle --------------------------------------------------------------------------------------------------------------------------------

	private void raid() {
		bombers.clear();
		hunters.clear();
		falling = 0;
		inside = false;
		if (cold) {
			hour(5.5);
			weather(0, 0);
			music("battle", 4);
			launch(RAID, 0, 74);
			beside(this::craters);
			settle(6);
			light(0.8);
		}
		hour(5.5, 6.3, 240);
		game(() -> plane().fill());
		friends();
		for (int i = 0; i < 4; i++) bombers.add(bomber(new Vec3(-4500 + (i % 2 == 0 ? -46 : 46) + (i > 1 ? 160 : 0), 430 + i * 12, i < 2 ? 5150 : 6450)));
		watch();
		tell("alarm.oskar1", "alarm.nora1", "alarm.vera3");
		goal("bombers", 4);
		hint("bombers");
		beside(() -> {
			pause(16);
			noHint();
		});
		boolean[] others = {false};
		beside(() -> {
			skirmish();
			others[0] = true;
		});
		beside(this::spent);
		// the first fighter comes when the first bomber burns, or a little later by itself
		until(58 + 14 * tries(), () -> down() > Math.min(1, tries()));
		until(() -> !filming);
		hunter(0, 700);
		until(() -> left() <= 2);
		// whoever has done his part gets help with the last ones
		boolean[] help = {false};
		beside(() -> {
			until(48, () -> left() == 0);
			help[0] = true;
			game(() -> {
				for (Bomber b : bombers) if (!b.down && !b.through) {
					oskar.auto().hunt(b.it);
					break;
				}
			});
			until(16, () -> left() == 0);
			for (Bomber b : bombers) if (!b.down && !b.through && down() < 4) {
				game(b.it::doom);
				break;
			}
		});
		until(() -> left() == 0);
		done();
		int through = (int) bombers.stream().filter(b -> b.through).count();
		note("bombers_down", down());
		note("bombers_through", through);
		if (through >= 3) {
			game(() -> fail("base"));
			until(() -> false);
		}
		noHint();
		// what happens to the others comes to its end before the next mark
		until(50, () -> falling == 0 && others[0]);
	}

	/** The bombers are gone, one way or the other. Their escort is not. */
	private void fighters() {
		if (cold) {
			hour(5.8);
			weather(0, 0);
			music("battle", 4);
			launch(FIGHTERS, 0, 80);
			beside(this::craters);
			settle(6);
			light(0.8);
			hunters.clear();
			game(() -> plane().fill());
			oskar = ally(Who.OSKAR, new Vec3(-4150, 440, 0), 20);
			dance(oskar, new Vec3(-3900, 480, -300), 480, 3);
			// one after the other
			hunter(0, 700);
			hunter(1, 1900);
			pause(3);
		}
		hour(hour(), 6.3, 110);
		beside(this::spent);
		if (hunting() > 0) {
			goal("fighters", hunting());
			hint("fighters");
			beside(() -> {
				int n = hunting();
				while (n > 0) {
					int before = n;
					until(() -> hunting() < before);
					n = hunting();
					if (n > 0) goal("fighters", n);
				}
			});
			beside(this::rescue);
			// they do not stay for ever once their bombers are gone, and not at all when nobody can shoot back
			int[] spent = {0};
			until(80, () -> hunting() == 0 || aboard() && plane().rockets() == 0 && plane().rounds() == 0 && ++spent[0] > 26 * 20);
		}
		game(() -> {
			hunters.forEach(h -> h.leave(new Vec3(0, 0, 1)));
			for (Bomber b : bombers) if (b.through && b.it != null) b.it.discard();
		});
		noHint();
		noGoal();
		silence();
		music("after", 8);
		say("alarm.vera9");
		pause(0.8);
		say("alarm.vera10");
		if (fact("bombers_through") == 0) remember(Who.VERA, "saved", 1);
		say("alarm.oskar5");
	}

	/** Oskar takes one of two fighters over. */
	private void rescue() {
		pause(5);
		if (hunting() < 2) return;
		FighterEntity his = game(() -> hunters.stream().filter(this::fights).max(Comparator.comparingDouble(this::far)).orElseThrow());
		tell("alarm.oskar6");
		game(() -> oskar.auto().hunt(his));
		until(30, () -> !fights(his) || oskar.distanceTo(his) < 130);
		pause(2.5);
		game(() -> {
			if (fights(his)) his.doom();
		});
	}

	private Bomber bomber(Vec3 at) {
		Bomber b = new Bomber();
		// slower for somebody who has not caught them in time
		double pace = 46 - 4 * Math.min(3, tries());
		b.it = heavy(B2Registry.RAIDER, at, new Vec3(0, 0, -pace));
		game(() -> {
			b.it.auto().wheels(false);
			b.it.auto().fly(3, List.of(at.add(0, 0, -900), new Vec3(at.x, at.y - 40, -600), new Vec3(-4480 + (at.x + 4500) * 0.5, at.y - 90, -1900), new Vec3(-4440, at.y - 90, -2420), new Vec3(-5600, at.y + 60, -3600), new Vec3(-7600, at.y + 160, -2400)), pace);
		});
		return b;
	}

	private int down() {
		return (int) bombers.stream().filter(b -> b.down).count();
	}

	/** Bombers that are still on their way. */
	private int left() {
		return (int) bombers.stream().filter(b -> !b.down && !b.through).count();
	}

	/** Counts the bombers, and tells everybody when one has gone. */
	private void watch() {
		beside(() -> {
			String[] words = {"alarm.vera4", "alarm.vera5", "alarm.vera6"};
			while (true) {
				int before = left();
				game(() -> {
					for (Bomber b : bombers) {
						if (b.down || b.through) continue;
						if (b.it.isRemoved() || b.it.has(B2Entity.DYING)) b.down = true;
						else if (b.it.getZ() < DROP) b.through = true;
					}
				});
				if (left() < before) {
					goal("bombers", left());
					Bomber last = bombers.stream().filter(b -> b.through && b.it != null && !b.it.isRemoved()).findFirst().orElse(null);
					if (last != null) hit(last);
					else if (down() <= 3) {
						tell(down() == 1 ? words[0] : left() == 1 ? words[2] : words[1]);
						// two of them may fall at the same moment
						if (!inside) burning(bombers.stream().filter(b -> b.down).findFirst().orElse(null));
					}
				}
				pause(0.3);
			}
		});
	}

	/** What it is like in there. They speak on an open channel, and everybody hears it. */
	private void burning(Bomber b) {
		if (b == null || b.it == null || !aboard()) return;
		filming = inside = true;
		HeavyEntity it = b.it;
		until(1.6, it::isRemoved);
		// whoever is speaking comes to his end first
		until(10, () -> it.isRemoved() || !calls && quiet());
		burns = true;
		// nobody can stop the others meanwhile, so they do not win anything by it
		long since = game(level::getGameTime);
		game(() -> late(SCENE));
		scene(() -> {
			hush();
			tone("fire");
			SetEntity nose = room(SetEntity.Kind.BOMBER, plane(), new Vec3(0, -58, 0), 0);
			PersonEntity south = aboard(Who.SOUTH, nose, -0.68, -0.12, 0.06, 0, Gesture.YOKE), flyer = aboard(Who.FLYER, nose, 0.68, -0.12, 0.06, 0, Gesture.YOKE), me = pilot(Who.YOU, plane());
			game(() -> {
				nose.flicker(0.9F);
				south.turnHead(26, 4);
				flyer.turnHead(-20, 6);
			});
			mood(south, Mood.FEAR);
			mood(flyer, Mood.PAIN);
			mood(me, Mood.FOCUS);
			sound("alarm", 0.5, 0.9);
			film(Shot.of(4).steady().on(nose, Shot.BODY).watch(nose, Shot.BODY).sharp(south).key(0.10, 1.56, -1.22, -0.18, 1.27, 0.2, 66).key(0.02, 1.55, -1.10, -0.28, 1.29, 0.2, 60).hand(2.4));
			shown(south);
			tell("alarm.south1");
			jolt(1.2);
			pause(1.1);
			jolt(0.9);
			until(4, this::quiet);
			shown(null);
			// one of them cannot get out
			mood(south, Mood.CRY);
			game(() -> {
				south.turnHead(25, -6);
				south.stay(Gesture.REACH);
			});
			film(Shot.of(5).steady().on(nose, Shot.BODY).watch(nose, Shot.BODY).sharp(south).key(-0.04, 1.55, -1.16, -0.60, 1.32, 0.08, 50).key(-0.12, 1.53, -1.02, -0.64, 1.34, 0.08, 43).hand(3.0));
			shown(south);
			tell("alarm.south2");
			jolt(1.0);
			pause(1.3);
			jolt(0.7);
			sound("dying", 0.8, 0.9);
			pause(0.7);
			shown(null);
			game(() -> chutes(it, Who.FLYER, 2));
			if (game(() -> !it.isRemoved())) {
				film(Shot.of(6).steady().on(it, Shot.PLACE).watch(it, Shot.PLACE).key(26, 15, 44, 0, 0, 0, 48).key(44, 34, 62, 0, 0, 0, 44).hand(0.8));
				pause(1.2);
			}
			tone("war");
			mood(me, Mood.FEAR);
			film(eyes(plane(), me, 5));
			until(5, this::quiet);
			mood(me, Mood.SAD);
			pause(0.5);
			remove(south);
			remove(flyer);
			remove(nose);
			remove(me);
		});
		game(() -> late((level.getGameTime() - since) / 20.0 - SCENE));
		tell("alarm.vera15", "alarm.oskar2");
		burns = false;
		// a moment to take the stick again, before the first fighter comes
		beside(() -> {
			pause(5);
			filming = false;
		});
	}

	/** The bombers that are still on their way come later to the base. */
	private void late(double seconds) {
		if (seconds > 0.5) for (Bomber b : bombers) if (!b.down && !b.through && b.it != null) b.it.auto().late(seconds, p -> p.z < DROP);
	}

	/** He has nothing left but the cannon. */
	private void spent() {
		until(() -> aboard() && plane().rockets() == 0 && !burns);
		if (!told) tell("alarm.vera13");
		told = true;
	}

	/** One of them has got through. */
	private void hit(Bomber b) {
		int n = (int) bombers.stream().filter(o -> o.through).count();
		falling++;
		beside(() -> {
			Vec3 aim = AIMS.get(Math.min(n - 1, AIMS.size() - 1));
			until(20, () -> b.it.isRemoved() || Math.abs(b.it.getZ() - aim.z) < 90);
			for (int i = 0; i < 4; i++) {
				int k = i;
				game(() -> crater(aim.add((k % 2) * 13 - 6, 0, k * 9 - 14), true));
				pause(0.35);
			}
			until(() -> !burns);
			tell(n == 1 ? "alarm.vera7" : "alarm.vera8");
			falling--;
			pause(14);
			remove(b.it);
			b.it = null;
		});
	}

	private void friends() {
		oskar = ally(Who.OSKAR, new Vec3(-4150, 420, -900), 20);
		nora = ally(Who.NORA, new Vec3(-4900, 460, -1000), -10);
	}

	private WingmanEntity ally(Who who, Vec3 at, float yaw) {
		double r = Math.toRadians(yaw);
		WingmanEntity w = wingman(who, at, yaw);
		game(() -> {
			w.auto().wheels(false);
			w.auto().put(at, new Vec3(-Math.sin(r), 0, Math.cos(r)).scale(74));
		});
		return w;
	}

	/** Wild turns over the sea, for somebody who has another one behind him. */
	private void dance(WingmanEntity who, Vec3 centre, double wide, int seed) {
		game(() -> {
			List<Vec3> way = new ArrayList<>();
			for (int i = 0; i < 90; i++) {
				double a = i * 0.62 + Math.sin(i * 1.7 + seed) * 0.8, r = wide * (0.6 + 0.4 * Math.sin(i * 0.9 + seed));
				way.add(centre.add(Math.cos(a) * r, Math.sin(i * 1.1 + seed) * 90, Math.sin(a) * r));
			}
			who.auto().limits(40, 125, 60);
			who.auto().fly(9, way, 82);
		});
	}

	/** What the friends do while the player looks after the bombers. */
	private void skirmish() {
		WingmanEntity first = intruder(new Vec3(-4100, 520, 900), new Vec3(0, 0, -80)), second = intruder(new Vec3(-5000, 540, 1000), new Vec3(0, 0, -80));
		dance(first, new Vec3(-3700, 460, 0), 520, 1);
		dance(second, new Vec3(-5300, 480, 0), 520, 5);
		game(() -> {
			oskar.auto().hunt(first);
			nora.auto().hunt(second);
		});
		pause(46);
		game(first::doom);
		dance(oskar, new Vec3(-3900, 480, -300), 480, 3);
		pause(8);
		until(() -> quiet() && !burns);
		calls = true;
		call("alarm.nora2", -1);
		game(nora::doom);
		call("alarm.oskar3", 2);
		call("alarm.nora3", -1);
		game(() -> chutes(nora, Who.NORA, 1));
		pause(1);
		call("alarm.oskar4", -1);
		calls = false;
		remove(second);
		hunter(1, 700);
	}

	/** Over the radio. When a bomber has to burn in the middle of it, he says it again afterwards. */
	private void call(String key, int breath) {
		for (int i = 0; i < 2; i++) {
			until(() -> !burns);
			long since = game(level::getGameTime);
			say(key, breath);
			if (!burns || game(level::getGameTime) - since > Lines.of(key).ticks() * 0.8) return;
		}
	}

	/** A fighter that is after the player. @param ahead blocks between them */
	private void hunter(int n, double ahead) {
		game(() -> {
			FighterEntity f = new FighterEntity(B2Registry.FIGHTER, level);
			f.paint(JetEntity.SOUTH);
			f.instruct(n == 0 ? 0 : 1, p -> true);
			B2Entity a = plane();
			Vec3 at = a == null ? new Vec3(-4500, 420, 900) : a.position(), on = new Vec3(at.x + (n == 0 ? 420 : -460), Math.max(300, at.y + 60), Math.max(at.z + ahead, 300));
			f.patrol(on, on.x, on.y, on.z, 180);
			add(f);
			f.hunt();
			hunters.add(f);
		});
	}

	private int hunting() {
		return (int) hunters.stream().filter(this::fights).count();
	}

	private boolean fights(FighterEntity f) {
		return !f.isRemoved() && !f.has(B2Entity.DYING);
	}

	// ---- a fifth one ------------------------------------------------------------------------------------------------------------------------------------

	/** Where the two of them meet, and where the players are meanwhile. */
	private static final Vec3 MEET = new Vec3(-4330, 94, -1700), NEAR = new Vec3(-4290, 150, -1620);

	private void ram() {
		if (cold) {
			hour(6.15);
			weather(0, 0);
			launch(RAM, 0, 76);
			beside(this::craters);
			settle(6);
			light(0.8);
		}
		music(null, 2);
		Vec3 way = new Vec3(-51, 0, -31);
		HeavyEntity fifth = heavy(B2Registry.RAIDER, new Vec3(-3050, 86, -930), way);
		game(() -> {
			fifth.auto().wheels(false);
			fifth.auto().fly(3, List.of(MEET), 60);
		});
		pause(0.7);
		sound("ping", 1, 0.7);
		mark("fifth", fifth, "fifth");
		goal("fifth");
		tell("ram.vera1", "ram.vera2");
		until(12, this::quiet);
		noMark("fifth");
		noGoal();
		hour(6.05, 6.25, 60);
		scene(() -> his(fifth));
		note("oskar", 1);
		remove(fifth);
		remove(oskar);
		oskar = null;
	}

	/** Somebody flies on at the same place, while the camera has been elsewhere. */
	private void again(WingmanEntity who, Vec3 at, Vec3 speed) {
		game(() -> {
			who.auto().put(at, speed);
			who.auto().fly(3, List.of(at.add(speed.scale(40))), speed.length());
		});
		// until it has arrived there on every screen
		pause(0.1);
	}

	/** Oskar Lund, fifty-four years old, is nearer than anybody else. */
	private void his(HeavyEntity fifth) {
		dark(0.35);
		remove(oskar);
		game(() -> {
			JetEntity a = plane();
			if (a != null) a.discard();
		});
		vanish(NEAR.x, NEAR.y, NEAR.z);
		tone("dawn");
		air("");
		Vec3 low = new Vec3(-4060, 78, -1550), run = new Vec3(-51, 0, -31), high = new Vec3(-4420, 250, -1900), calm = new Vec3(3, 0, 21), sky = new Vec3(-4180, 270, -1400), south = new Vec3(0, 0, 22);
		game(() -> {
			fifth.auto().put(low, run);
			fifth.auto().fly(3, List.of(low.add(run.scale(30))), 60);
		});
		WingmanEntity jet = wingman(Who.OSKAR, high, 0), own = wingman(Who.YOU, sky, 0);
		game(() -> {
			jet.auto().wheels(false);
			own.auto().wheels(false);
		});
		again(jet, high, calm);
		again(own, sky, south);
		PersonEntity oskar = pilot(Who.OSKAR, jet), me = pilot(Who.YOU, own);
		game(() -> oskar.hurt(true));
		mood(oskar, Mood.FOCUS);
		mood(me, Mood.FEAR);
		SetEntity room = room(SetEntity.Kind.RADAR, lead(), new Vec3(0, 130, 0), 0), nose = room(SetEntity.Kind.BOMBER, lead(), new Vec3(40, 60, 0), 90);
		PersonEntity vera = aboard(Who.VERA, room, 0, -0.18, 0.10, 0, Gesture.SIT), right = aboard(Who.SOUTH, nose, 0.68, -0.12, 0.06, 0, Gesture.YOKE), left = aboard(Who.FLYER, nose, -0.68, -0.12, 0.06, 0, Gesture.YOKE);
		game(() -> {
			room.state(3);
			vera.turnHead(0, 17);
		});
		mood(vera, Mood.FEAR);
		mood(right, Mood.FOCUS);
		mood(left, Mood.FOCUS);
		open(Shot.of(4).steady().on(fifth, Shot.FACING).watch(fifth, Shot.FACING).key(-22, -6.5, -40, 0, 1.5, 0, 42).key(-25, -4.5, -26, 0, 1.5, 0, 44).hand(0.9));
		game(() -> fifth.auto().put(low, run));
		music("dread", 2);
		light(0.4);
		pause(2.3);
		again(jet, high, calm);
		film(side(jet, oskar, 4));
		shown(oskar);
		pause(0.6);
		say("ram.oskar1");
		pause(0.3);
		film(listens(vera, 5));
		shown(vera);
		say("ram.vera3", 6);
		again(jet, high, calm);
		film(eyes(jet, oskar, 5));
		shown(oskar);
		game(() -> oskar.turnHead(0, 14));
		pause(0.7);
		mood(oskar, Mood.SMILE);
		game(() -> oskar.turnHead(0, 0));
		say("ram.oskar2");
		music("hero", 3);
		// he has understood before anybody says it
		again(own, sky, south);
		film(eyes(own, me, 4));
		pause(0.5);
		mood(me, Mood.SURPRISE);
		pause(1.2);
		again(jet, high, calm);
		film(face(jet, oskar, 7));
		mood(oskar, Mood.TENDER);
		say("ram.oskar3");
		again(own, sky, south);
		film(face(own, me, 4));
		mood(me, Mood.CRY);
		me.act(Gesture.SHAKE);
		pause(1.5);
		again(jet, high, calm);
		film(side(jet, oskar, 8));
		say("ram.oskar4");
		pause(0.4);
		mood(vera, Mood.CRY);
		game(() -> vera.turnHead(0, 2));
		film(near(room, vera, 5).key(-0.42, 1.44, -1.28, 0, 1.33, 0.05, 37).key(-0.33, 1.42, -1.10, 0, 1.34, 0.05, 33).hand(1.5));
		shown(vera);
		say("ram.vera4", 2);
		again(jet, high, calm);
		film(eyes(jet, oskar, 9));
		shown(oskar);
		mood(oskar, Mood.TENDER);
		breathe("fx.oskar.breath", 0.6);
		say("ram.oskar5");
		mood(oskar, Mood.ANGRY);
		pause(0.5);
		shown(null);
		// he lets her fall
		Vec3 above = MEET.add(70, 150, -260), down = MEET.subtract(above).normalize().scale(88);
		again(jet, above, down);
		film(Shot.of(3).steady().on(jet, Shot.FACING).watch(jet, Shot.FACING).key(-7, 7, 21, 0, 1.5, -30, 50).key(-5, 5.5, 17, 0, 1.5, -30, 56).hand(1.6));
		sound("jet_low", 0.9, 1.1);
		pause(1.3);
		mood(right, Mood.FEAR);
		mood(left, Mood.SURPRISE);
		game(() -> {
			right.turnHead(48, -14);
			left.turnHead(40, -12);
		});
		tone("alarm");
		film(Shot.of(4).steady().on(nose, Shot.BODY).watch(nose, Shot.BODY).sharp(right).key(-0.12, 1.56, -1.22, 0.22, 1.28, 0.2, 66).key(-0.02, 1.55, -1.10, 0.32, 1.30, 0.2, 60).hand(1.8));
		shown(right);
		say("ram.south1", 1);
		mood(left, Mood.PAIN);
		film(Shot.of(3).steady().on(nose, Shot.BODY).watch(nose, Shot.BODY).sharp(left).key(-0.06, 1.54, -1.20, -0.58, 1.33, 0.10, 52).key(-0.14, 1.53, -1.08, -0.62, 1.35, 0.10, 46).hand(2.2));
		shown(left);
		tell("ram.flyer1");
		jolt(0.8);
		exactly(Math.max(0.6, lasts("ram.flyer1") * 0.45));
		breathe("fx.south.scream");
		exactly(Math.max(0.4, lasts("ram.flyer1") * 0.25));
		shown(null);
		// the last second takes a long time
		tone("dawn");
		Vec3 come = MEET.subtract(run.normalize().scale(62)), dive = MEET.subtract(down.normalize().scale(88));
		game(() -> {
			fifth.auto().put(come, run);
			fifth.auto().fly(3, List.of(MEET.add(run)), 60);
			jet.auto().put(dive, down);
			jet.auto().fly(3, List.of(MEET.add(down)), 88);
		});
		hush();
		slow(0.3);
		sound("riser", 0.8, 1.2);
		film(Shot.of(1.1).steady().key(MEET.x - 44, MEET.y - 17, MEET.z + 46, MEET.x + 12, MEET.y + 6, MEET.z - 6, 52).key(MEET.x - 36, MEET.y - 18, MEET.z + 38, MEET.x + 2, MEET.y + 2, MEET.z, 44).hand(0.5));
		pause(0.72);
		film(Shot.of(0.4).on(jet, Shot.BODY).watch(jet, Shot.BODY).sharp(oskar).key(0.30, 4.12, -6.36, 0.02, 4.06, -5.4, 30).key(0.26, 4.12, -6.30, 0.02, 4.06, -5.4, 28));
		mood(oskar, Mood.CALM);
		pause(0.28);
		slow(1);
		ink();
		show("flash", "short");
		black();
		music(null, 0.3);
		remove(oskar);
		remove(right);
		remove(left);
		remove(nose);
		pause(2.3);
		// from the shore there is light first, and the sound comes later
		tone("war");
		film(Shot.of(7).steady().key(-4388, 65.4, -1806, MEET.x + 4, MEET.y - 4, MEET.z, 44).key(-4389, 65.6, -1809, MEET.x + 2, MEET.y + 8, MEET.z, 48).hand(0.8));
		game(() -> {
			fifth.doom();
			jet.doom();
			Net.blast(level, new BlastPayload(BlastPayload.CRASH, MEET.add(3, 2, 2), 2.2F, run));
			Net.blast(level, new BlastPayload(BlastPayload.BOMB, MEET.add(-7, 6, -4), 1.6F, Vec3.ZERO));
		});
		beside(() -> {
			for (int i = 0; i < 6; i++) {
				pause(0.16 + 0.22 * Math.random());
				Vec3 at = MEET.add(-34 * Math.random() + 12, 14 - 22 * Math.random(), 20 * Math.random() - 10);
				game(() -> Net.blast(level, new BlastPayload(BlastPayload.SECONDARY, at, 1.3F, Vec3.ZERO)));
			}
		});
		light(0.05);
		pause(0.9);
		sound("explosion_huge", 1, 0.85);
		sound("hit_low", 1, 0.8);
		jolt(2.6);
		pause(3.4);
		// two marks less
		tone("dawn");
		game(() -> room.state(1));
		film(desk(vera, 5));
		shown(vera);
		pause(0.8);
		say("ram.vera5");
		film(screen(vera, 3));
		pause(1.2);
		film(listens(vera, 6));
		say("ram.vera6");
		pause(1.1);
		shown(null);
		again(own, sky, south);
		film(eyes(own, me, 5));
		mood(me, Mood.CRY);
		game(() -> me.turnHead(0, 18));
		pause(2.0);
		shown(vera);
		film(near(room, vera, 6).key(-0.46, 1.44, -1.36, 0, 1.30, 0.05, 36).key(-0.56, 1.50, -1.72, 0, 1.28, 0.05, 40));
		game(() -> vera.turnHead(0, 30));
		say("ram.vera7");
		breathe("fx.vera.cry");
		exactly(Math.max(1.3, takes("fx.vera.cry") * 0.65));
		shown(null);
		remove(me);
		remove(own);
		film(Shot.of(8).steady().key(-4400, 90, -1850, -4200, 92, -1500, 48).key(-4410, 104, -1880, -4150, 96, -1480, 50).hand(0.5));
		pause(3.6);
		dark(1.8);
		remove(vera);
		remove(room);
		game(() -> jet.discard());
	}

	// ---- home again ----------------------------------------------------------------------------------------------------------------------------------------

	private void back() {
		if (cold || plane() == null) {
			hour(6.4);
			weather(0, 0);
			music("after", 4);
			launch(BACK, 180, 66);
			if (cold) beside(this::craters);
			settle(6);
			light(1);
		}
		tell("alarm.vera11");
		goal("taxiway");
		hint("narrow");
		mark("runway", new Vec3(Skala.TAXI_X + 0.5, F + 2, -1990), "taxiway");
		rings(22, GLIDE);
		until(() -> far(-4520, -910) < 700);
		hint("approach");
		while (true) {
			until(() -> aboard() && !flying() && speed() < 230 || aboard() && flying() && plane().getZ() < -2400 && height() > 40);
			if (!flying()) break;
			tell("land.vera3");
			rings(22, GLIDE);
			until(() -> far(-4520, -1370) > 1500 || !flying());
		}
		hint("brake");
		noRings();
		until(() -> speed() < 9);
		sigh("relief");
		noHint();
		noMark("runway");
		done();
		say("alarm.vera12");
		dark(1.4);
	}

	// ---- what is left ------------------------------------------------------------------------------------------------------------------------------------------

	private void ashes() {
		hour(6.67);
		weather(0, 0);
		music("loss", 5);
		empty();
		if (cold) craters();
		park();
		boolean many = fact("bombers_through") > 0;
		// the first of them lies in front of the hangar
		double x = HANGAR.x - 15, z = HANGAR.z - 6.4;
		aside(new Vec3(x, F, z + 7));
		scene(() -> {
			tone("war");
			air("ash");
			for (int i = 0; i < (many ? 16 : 8); i++) {
				int n = i;
				somebody(Who.GUARD, new Vec3(x - n / 8 * 3.4, F, z + n % 8 * 1.6), 90 + (n * 37 % 9 - 4), Gesture.COVERED);
			}
			stretcher(x, z);
			held();
			names(x, z, many);
		});
		empty();
	}

	/** Nora has come back, and asks for the one who has not. */
	private void stretcher(double x, double z) {
		Vec3 at = new Vec3(HANGAR.x - 4.5, F, HANGAR.z + 7.5);
		PersonEntity nora = person(Who.NORA, at.x, F, at.z, 0), tech = person(Who.TECH, at.x + 1.15, F, at.z - 0.5, 90), me = self(at.add(-9, 0, -3.5), -70);
		game(() -> {
			nora.hurt(true);
			nora.stay(Gesture.STRETCHER);
			tech.stay(Gesture.KNEEL);
			tech.look(nora);
			tech.hurt(true);
			me.stay(Gesture.HELMET);
		});
		mood(nora, Mood.PAIN);
		mood(tech, Mood.SAD);
		mood(me, Mood.TIRED);
		open(Shot.of(8).steady().key(x - 13, F + 1.1, z - 7, x + 4, F + 3.2, z + 8, 46).key(x - 11, F + 1.3, z - 5, x + 6, F + 2.8, z + 9, 42).hand(0.7));
		light(2);
		caption("ash");
		send(me, STROLL, at.add(-1.35, 0, -1.1));
		pause(4.2);
		film(at(nora, 1.00, 0.10, 0.78, 46, 0.12, 6));
		pause(1.3);
		film(at(nora, 0.62, -0.92, 0.56, 42, 0.10, 6, -34));
		game(() -> nora.look(me));
		pause(0.5);
		say("ash.nora1");
		look(me, nora);
		until(5, () -> !me.walking());
		look(tech, me);
		Vec3 hers = head(nora).add(-0.1, 0.10, 0.05), his = head(me);
		film(Shot.of(5).steady().key(hers, his, 44).key(hers.add(his.subtract(hers).scale(0.1)), his, 40).sharp(me).without(nora));
		mood(me, Mood.SAD);
		pause(2.1);
		mood(nora, Mood.CRY);
		film(at(nora, 0.50, -0.90, 0.56, 42, 0.14, 6, -36).hand(1.3));
		say("ash.nora2");
		breathe("fx.nora.cry");
		exactly(Math.max(0.6, takes("fx.nora.cry") * 0.5));
		look(tech, nora);
		game(() -> me.look(at.add(-2, 1, -8)));
		mood(me, Mood.CRY);
		film(Shot.of(4).steady().key(at.x + 2.3, F + 1.55, at.z + 1.5, at.x - 0.8, F + 1.2, at.z - 1.0, 42).key(at.x + 2.7, F + 1.65, at.z + 1.9, at.x - 0.8, F + 1.2, at.z - 1.0, 42).sharp(me));
		pause(2.2);
		dark(0.9);
	}

	/** Yuna can repair everything. */
	private void held() {
		Vec3 her = new Vec3(HANGAR.x + 10.7, F, Skala.HANGAR_Z[0] - 14.6), his = her.add(-1.15, 0, 0);
		PersonEntity yuna = person(Who.YUNA, her.x, F, her.z, 0), me = self(his.add(-3, 0, 5), 160);
		game(() -> {
			yuna.hurt(true);
			yuna.stay(Gesture.FLOOR);
			yuna.look(her.add(0, 0.5, 1.4));
			me.stay(Gesture.NONE);
			me.look(yuna);
		});
		mood(yuna, Mood.SAD);
		mood(me, Mood.TIRED);
		tone("lamp");
		film(at(yuna, 1.50, 0.72, -0.30, 42, 0.14, 6));
		light(1);
		send(me, STROLL, his.add(0, 0, 0.9));
		pause(2.2);
		until(4, () -> !me.walking());
		game(() -> {
			me.put(his, 0);
			me.stay(Gesture.FLOOR);
			me.look(yuna);
		});
		film(Shot.of(8).steady().key(her.x - 0.5, F + 0.78, her.z + 2.9, her.x - 0.58, F + 0.84, her.z + 0.1, 42).key(her.x - 0.5, F + 0.78, her.z + 2.5, her.x - 0.58, F + 0.86, her.z + 0.1, 40).sharp(yuna));
		pause(1.2);
		say("ash.yuna1");
		pause(0.9);
		mood(yuna, Mood.CRY);
		game(() -> {
			yuna.hold(new ItemStack(Items.PUMPKIN_PIE));
			yuna.look(her.add(0.5, 1.9, 2.0));
		});
		film(at(yuna, 1.20, 0.55, -0.22, 42, 0.15, 7));
		say("ash.yuna2");
		mood(me, Mood.CRY);
		pause(1.0);
		// somebody has found something
		PersonEntity tech = person(Who.TECH, her.x - 3.5, F, her.z + 6.5, 150);
		game(() -> {
			tech.hurt(true);
			tech.hold(new ItemStack(Items.PAPER));
			tech.look(me);
		});
		mood(tech, Mood.SAD);
		send(tech, STROLL, his.add(-0.15, 0, 1.75));
		film(Shot.of(6).steady().key(his.x + 0.60, F + 0.66, his.z + 0.20, his.x - 0.5, F + 1.34, his.z + 2.8, 50).key(his.x + 0.55, F + 0.70, his.z + 0.12, his.x - 0.15, F + 1.36, his.z + 1.75, 48).sharp(tech));
		until(6, () -> !tech.walking());
		look(me, tech);
		tech.stay(Gesture.GIVE);
		game(() -> tech.aim(his.add(0.1, 0.85, 0.6)));
		say("ash.tech1");
		pause(0.3);
		music("memory", 2);
		photo("burnt");
		sound("paper", 0.7, 0.9);
		pause(5.2);
		photo("");
		dark(1);
		tone("war");
		remove(tech);
		remove(yuna);
	}

	/** The colonel reads what is on his sheet, and one place stays empty. */
	private void names(double x, double z, boolean many) {
		music("loss", 3);
		Vec3 place = new Vec3(x, F, z + 8 * 1.6);
		PersonEntity holt = person(Who.HOLT, x + 2.9, F, z + 5.6, 90), me = self(place.add(3.4, 0, 1.6), 110);
		game(() -> {
			holt.stay(Gesture.HOLD);
			holt.hold(new ItemStack(Items.PAPER));
			holt.look(new Vec3(x, F + 0.2, z + 5));
			me.hold(new ItemStack(Items.FISHING_ROD));
			me.look(place);
		});
		mood(holt, Mood.SAD);
		mood(me, Mood.SAD);
		film(Shot.of(9).steady().key(x - 2.1, F + 0.42, z - 2.4, x + 0.4, F + 0.45, z + 4, 46).key(x - 2.0, F + 0.46, z + 2.6, x + 0.9, F + 0.8, z + 8.5, 44).sharp(holt).soft(0.5));
		light(1.2);
		pause(1.6);
		tell("ash.holt1");
		pause(1.9);
		// the ninth one has nobody under it
		send(me, STROLL, place.add(1.25, 0, 0.1));
		film(Shot.of(6).steady().key(place.x - 1.5, F + 0.62, place.z + 1.9, place.x + 1.2, F + 1.1, place.z + 0.2, 42).key(place.x - 1.4, F + 0.60, place.z + 1.7, place.x + 0.9, F + 0.8, place.z + 0.1, 38).sharp(me));
		until(6, () -> !me.walking());
		game(() -> me.face(place));
		me.stay(Gesture.KNEEL);
		pause(1.1);
		game(() -> me.hold(ItemStack.EMPTY));
		prop(new ItemStack(Items.FISHING_ROD), place.add(0.1, 0.05, 0), new Quaternionf().rotationX((float) Math.PI / 2).rotateZ(0.35F), 1.15F);
		sound("click", 0.5, 0.7);
		mood(me, Mood.CRY);
		pause(1.5);
		silence();
		film(Shot.of(6).steady().key(x + 0.7, F + 1.60, z + 6.7, holt.getX(), F + 1.5, holt.getZ(), 32).key(x + 0.9, F + 1.60, z + 6.6, holt.getX(), F + 1.52, holt.getZ(), 28).sharp(holt));
		pause(0.9);
		game(() -> holt.look(new Vec3(x - 30, F + 2, z + 4)));
		mood(holt, Mood.CRY);
		breathe("fx.holt.sigh", 0.5);
		say(many ? "ash.holt2b" : "ash.holt2");
		pause(0.9);
		film(Shot.of(9).steady().key(x - 4, F + 3.6, z + 17, x + 1, F + 0.6, z + 5, 48).key(x - 9, F + 9.5, z + 24, x + 4, F + 2, z + 2, 52).sharp(me).soft(0.4).hand(0.5));
		pause(5);
		dark(2);
		pause(0.6);
	}

	// ---- the recording ---------------------------------------------------------------------------------------------------------------------------------------

	private void tape() {
		hour(6.95);
		weather(0, 0);
		music("after", 4);
		empty();
		if (cold) craters();
		park();
		ahead(Port.TOWER_X, Port.TOWER_Z);
		double x = HANGAR.x, z = HANGAR.z;
		Vec3 him = new Vec3(x + 6.9, F, z + 8.4), her = new Vec3(x + 9.4, F, z + 7.0), guest = new Vec3(x + 4.4, F, z + 7.5);
		aside(him);
		scene(() -> {
			tone("grey");
			PersonEntity me = self(him, -120), yuna = person(Who.YUNA, her.x, F, her.z, 60);
			game(() -> yuna.hurt(true));
			yuna.stay(Gesture.CROSSED);
			mood(yuna, Mood.TIRED);
			mood(me, Mood.TIRED);
			look(yuna, me);
			look(me, yuna);
			open(Shot.of(8).steady().key(x + 27, F + 6.2, z + 11.5, x + 9, F + 1.4, z + 5, 46).key(x + 20, F + 3.8, z + 12, x + 8, F + 1.3, z + 6.6, 42).hand(0.5));
			light(1.4);
			caption("tape");
			pause(3.2);
			talk(() -> {
				say("tape.yuna1");
				pause(0.3);
				say("tape.yuna2");
				yuna.act(Gesture.WIPE);
				pause(1.1);
				// somebody stands in the light of the door
				PersonEntity holt = person(Who.HOLT, x - 8, F, z + 7.2, -90);
				mood(holt, Mood.FOCUS);
				send(holt, WALK, guest);
				look(yuna, holt);
				look(me, holt);
				film(Shot.of(6).steady().key(x + 11.1, F + 1.72, z + 5.4, x - 1, F + 1.3, z + 7.6, 42).key(x + 10.9, F + 1.70, z + 5.4, x + 3, F + 1.4, z + 7.7, 38).sharp(holt).soft(0.7));
				until(9, () -> !holt.walking());
				look(holt, me);
				leaves(yuna);
				joins(holt);
				say("tape.holt1");
				me.act(Gesture.NOD);
				pause(0.5);
				say("tape.holt2");
				mood(yuna, Mood.WORRY);
				film(Shot.of(2).steady().key(him.x + 0.9, F + 1.62, him.z + 1.0, her.x, F + 1.5, her.z, 34).key(him.x + 1.0, F + 1.62, him.z + 0.9, her.x, F + 1.5, her.z, 32).sharp(yuna));
				pause(1.1);
				int n = ask("tape.a1", "tape.a2", "tape.a3");
				note("recording", n + 1);
				switch (n) {
					case 0 -> {
						me.act(Gesture.NOD);
						say("tape.holt3a");
						remember(Who.HOLT, "gave", 1);
					}
					case 1 -> {
						joins(yuna);
						yuna.stay(Gesture.NONE);
						mood(yuna, Mood.SLY);
						say("tape.yuna3b");
						look(holt, yuna);
						holt.act(Gesture.WATCH);
						pause(0.6);
						say("tape.holt3b");
						leaves(yuna);
					}
					default -> {
						me.act(Gesture.SHAKE);
						pause(0.9);
						say("tape.holt3c");
						remember(Who.HOLT, "refused", -1);
					}
				}
				game(() -> holt.look((Entity) null));
				send(holt, WALK, new Vec3(x - 3, F, z + 7.4), new Vec3(x - 26, F, z + 12));
				film(Shot.of(6).steady().key(x + 10.9, F + 1.70, z + 5.4, x + 3, F + 1.4, z + 7.7, 38).key(x + 11.2, F + 1.74, z + 5.3, x - 2, F + 1.3, z + 7.7, 42).sharp(holt).soft(0.7));
				look(me, holt);
				look(yuna, holt);
				pause(2.8);
				leaves(holt);
				if (n == 1) {
					joins(yuna);
					look(yuna, me);
					look(me, yuna);
					sound("tape", 0.8, 1);
					byHand(() -> {
						film(Shot.of(4).steady().key(him.x + 1.0, F + 1.56, him.z - 2.6, him.x + 1.2, F + 1.26, him.z - 0.6, 40).key(him.x + 1.05, F + 1.54, him.z - 2.3, him.x + 1.2, F + 1.28, him.z - 0.6, 37));
						give(yuna, me, new ItemStack(Items.MUSIC_DISC_11));
					});
					say("tape.yuna4b");
					note("copy", 1);
					remember(Who.YUNA, "copy", 1);
					pause(0.6);
					game(() -> me.hold(ItemStack.EMPTY));
					me.stay(Gesture.NONE);
				}
				dark(0.7);
				remove(holt);
				her(me, guest);
			}, yuna, me);
			dark(1.8);
		});
		empty();
	}

	/** Vera has come down from her tower, and what she has to say is not for everybody. */
	private void her(PersonEntity me, Vec3 guest) {
		double x = HANGAR.x, z = HANGAR.z;
		PersonEntity yuna = game(() -> find(Who.YUNA));
		if (yuna != null) {
			leaves(yuna);
			remove(yuna);
		}
		PersonEntity vera = person(Who.VERA, x - 5, F, z + 6.6, -90);
		mood(vera, Mood.WORRY);
		game(() -> {
			me.stay(Gesture.NONE);
			me.look(vera);
		});
		joins(vera);
		film(Shot.of(5).steady().key(x + 11.0, F + 1.70, z + 5.4, x + 0, F + 1.4, z + 7.3, 38).key(x + 10.8, F + 1.70, z + 5.4, x + 3, F + 1.4, z + 7.6, 35).sharp(vera).soft(0.7));
		light(0.7);
		send(vera, WALK, guest.add(0.5, 0, 0.2));
		until(9, () -> !vera.walking());
		look(vera, me);
		say("tape.vera1");
		// she looks round before she goes on
		look(vera, new Vec3(x - 12, F + 1.5, z + 2));
		byHand(() -> {
			film(Shot.of(3).steady().key(vera.getX() - 0.3, F + 1.58, vera.getZ() - 1.9, vera.getX(), F + 1.5, vera.getZ(), 32).key(vera.getX() - 0.2, F + 1.58, vera.getZ() - 1.75, vera.getX(), F + 1.5, vera.getZ(), 30).sharp(vera));
			pause(1.1);
		});
		look(vera, me);
		mood(vera, Mood.FEAR);
		say("tape.vera2");
		boolean honest = ask("tape.b1", "tape.b2") == 0;
		note("told_vera", honest ? 1 : 2);
		if (honest) {
			me.act(Gesture.NOD);
			mood(vera, Mood.CRY);
			pause(0.6);
			say(fact("told_holt") == 1 ? "tape.vera3c" : "tape.vera3a");
			vera.act(Gesture.WIPE);
			remember(Who.VERA, "vera_truth", 1);
		} else {
			look(me, new Vec3(x - 2, F + 1.5, z + 3));
			mood(vera, Mood.ANGRY);
			pause(0.6);
			say("tape.vera3b");
		}
		pause(0.9);
		film(Shot.of(6).steady().key(x + 20, F + 3.8, z + 12, x + 8, F + 1.3, z + 6.6, 42).key(x + 25, F + 5.4, z + 11.6, x + 9, F + 1.4, z + 5.6, 45));
		pause(2.2);
	}

	// ---- somebody else ---------------------------------------------------------------------------------------------------------------------------------------------

	private void veil() {
		music("storm", 4);
		hour(19.2);
		weather(0, 0);
		double x = Port.TOWER_X, y = Port.OFFICE_Y, z = Port.TOWER_Z;
		vanish(x + 8, y + 8, z + 30);
		PersonEntity veil = person(Who.VEIL, x + 2.2, y, z + 9.2, 0);
		veil.stay(Gesture.BEHIND);
		scene(() -> {
			tone("office");
			hour(19.0);
			// the room behind the glass has to be there as soon as the camera goes in
			glance(Shot.of(1).key(x + 7.4, y + 1.9, z - 2.4, x + 1.0, y + 1.3, z + 9.4, 44));
			open(Shot.of(11).steady().key(x + 50, y - 34, z + 74, x, y - 8, z + 6, 48).key(x + 16, y + 3, z + 44, x + 1, y + 1.5, z + 8, 42).hand(0.4));
			light(2);
			caption("veil");
			pause(6);
			tell(fact("bombers_through") > 0 ? "veil.voice1b" : "veil.voice1");
			pause(4.4);
			// his back, the long table, and all the lights of the harbour below
			film(Shot.of(11).steady().key(x + 7.4, y + 1.9, z - 2.4, x + 1.0, y + 1.3, z + 9.4, 44).key(x + 6.2, y + 1.75, z + 0.2, x + 1.6, y + 1.35, z + 9.4, 37).sharp(veil).soft(0.6));
			silence();
			pause(0.8);
			say("veil.veil1");
			say("veil.voice2");
			// the voice comes from the lantern on his table
			game(() -> veil.look(new Vec3(x + 3.5, y + 1.3, z + 2.5)));
			pause(0.4);
			game(() -> veil.face(-150));
			film(Shot.of(14).steady().key(x + 5.0, y + 1.5, z + 5.2, x + 2.2, y + 1.50, z + 9.2, 32).key(x + 4.2, y + 1.55, z + 6.2, x + 2.2, y + 1.52, z + 9.2, 25).sharp(veil));
			say("veil.veil2");
			say("veil.voice3");
			mood(veil, Mood.SMILE);
			pause(0.9);
			game(() -> {
				veil.face(0);
				veil.look((Entity) null);
			});
			// in the glass there is the harbour, and himself
			film(Shot.of(8).steady().key(x + 3.3, y + 1.62, z + 6.9, x + 1.9, y + 1.40, z + 10.5, 40).key(x + 3.1, y + 1.62, z + 6.6, x + 1.8, y + 1.38, z + 10.5, 43).sharp(veil));
			say("veil.veil3");
			pause(1.2);
			dark(2.2);
			sound("hit_low", 1, 1);
			title("next", 6.5);
			music(null, 5);
			pause(7);
		});
		show("credits", decisions(this::fact));
		// somebody who comes back finds the last talk again
		game(() -> story.point("tape"));
		until(() -> false);
	}

	/** Names of the decisions so far, for the end. */
	static String decisions(ToIntFunction<String> fact) {
		List<String> all = new ArrayList<>();
		if (fact.applyAsInt("promise") == 1) all.add("promise");
		if (fact.applyAsInt("said_three") > 0) all.add(fact.applyAsInt("said_three") == 1 ? "three" : "silent");
		if (fact.applyAsInt("no_war") == 0 || fact.applyAsInt("told_holt") > 0) {
			if (fact.applyAsInt("told_holt") > 0) all.add(fact.applyAsInt("flew_on") == 2 ? "late" : "home");
			if (fact.applyAsInt("told_holt") > 0) all.add(fact.applyAsInt("told_holt") == 1 ? "told" : "obeyed");
			if (fact.applyAsInt("bombers_down") > 0) all.add(fact.applyAsInt("bombers_through") == 0 ? "all4" : "hit");
			if (fact.applyAsInt("recording") > 0) all.add(fact.applyAsInt("recording") == 1 ? "gave" : fact.applyAsInt("recording") == 2 ? "copy" : "refused");
		}
		return String.join(" ", all);
	}
}
