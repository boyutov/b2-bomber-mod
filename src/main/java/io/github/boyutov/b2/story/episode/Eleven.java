package io.github.boyutov.b2.story.episode;

import static io.github.boyutov.b2.entity.PersonEntity.RUN;
import static io.github.boyutov.b2.entity.PersonEntity.STROLL;
import static io.github.boyutov.b2.entity.PersonEntity.WALK;
import static io.github.boyutov.b2.story.land.Skala.F;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import io.github.boyutov.b2.story.Rings;
import io.github.boyutov.b2.story.Shot;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.story.land.Nine;
import io.github.boyutov.b2.story.land.Skala;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The night over the strait: an airliner, a friend, a storm, and eleven seconds. */
public final class Eleven extends Air {
	/** Where the airliner comes from. */
	private static final Vec3 START = new Vec3(-6300, 850, -2900);
	/** Its way: from the north-west over the base, across the strait, and along the isles as long as nothing has happened. */
	private static final List<Vec3> ROUTE = List.of(new Vec3(-4600, 860, -2150), new Vec3(-2300, 880, -1040), new Vec3(240, 900, -70), new Vec3(2700, 900, 300), new Vec3(5200, 900, -700), new Vec3(3600, 900, -1200), new Vec3(-400, 900, -500));
	private static final Vec3 HANGAR = new Vec3(Skala.HANGAR_X, F, Skala.HANGAR_Z[0] + 0.5), VANISHED = new Vec3(240, 900, -70);
	/** Where the players are when they begin with a part in the air. */
	private static final Vec3 LATE = new Vec3(-3300, 872, -1520), ALONE = VANISHED.add(-150, -10, -80), HOME = VANISHED.add(-300, -40, -120), DARK = VANISHED.add(100, -20, 0);
	/** The north-western corner of the headquarters. */
	private static final double SX = -4394, SZ = -2148;
	/** How long the third mark is seen, ticks. */
	private static final int SECONDS = 11;

	private HeavyEntity liner, nemo;
	private WingmanEntity marek;

	public Eleven(Story story) {
		super(story, "eleven");
		part("brief", this::brief);
		part("rain", this::rain);
		part("night", this::night);
		part("third", this::third);
		part("alone", this::alone);
		part("dark", this::dark);
		part("nine", this::nine);
		part("home", this::home);
		part("after", this::after);
	}

	@Override
	protected Vec3 opens(String part) {
		return switch (part) {
			case "night" -> START;
			case "third" -> LATE;
			case "alone" -> ALONE;
			case "dark" -> DARK;
			case "nine" -> new Vec3(Nine.SHED_X + 7, Nine.F, Nine.SHED_Z + 12);
			case "home" -> HOME;
			default -> super.opens(part);
		};
	}

	@Override
	protected String next() {
		return "alarm";
	}

	// ---- before the flight -----------------------------------------------------------------------------------------------------------------

	private void storm(double rain) {
		weather(rain, rain > 0.5 ? 1 : 0);
	}

	private void brief() {
		hour(22.1);
		storm(1);
		music("storm", 4);
		PersonEntity holt = person(Who.HOLT, SX + 20.6, F, SZ + 7.4, 90), mate = person(Who.MAREK, SX + 16.35, F, SZ + 8.8, -90);
		mate.stay(Gesture.CROSSED);
		holt.stay(Gesture.BEHIND);
		aside(new Vec3(SX + 12, F, SZ + 8));
		look(mate, holt);
		scene(() -> {
			tone("cold");
			open(Shot.of(7).steady().key(SX + 45, F + 13.5, SZ + 51, SX + 12, F + 6, SZ + 8, 46).key(SX + 39, F + 11.5, SZ + 43, SX + 12, F + 5.4, SZ + 8, 44).hand(0.5));
			light(1.6);
			title("eleven", 5);
			pause(1.2);
			bolt(new Vec3(SX - 180, 63, SZ - 260));
			caption("brief");
			pause(4);
			dark(0.5);
			tone("lamp");
			PersonEntity me = self(new Vec3(SX + 16.35, F, SZ + 6.4), -90);
			look(me, holt);
			mood(me, Mood.FOCUS);
			talk(() -> {
				byHand(() -> {
					// between the two of them, across the map
					film(Shot.of(9).steady().key(SX + 12.9, F + 2.15, SZ + 7.75, SX + 19.4, F + 1.20, SZ + 7.45, 46).key(SX + 14.1, F + 1.95, SZ + 7.70, SX + 19.6, F + 1.30, SZ + 7.42, 42).sharp(holt).soft(0.6));
					light(0.5);
					look(holt, me);
					pause(0.5);
					say("brief.holt1");
				});
				holt.stay(Gesture.NONE);
				holt.act(Gesture.POINT);
				say("brief.holt2");
				look(mate, me);
				byHand(() -> {
					film(Shot.of(6).steady().key(SX + 17.5, F + 1.66, SZ + 6.95, holt.getX(), F + 1.48, holt.getZ(), 33).key(SX + 17.8, F + 1.65, SZ + 7.0, holt.getX(), F + 1.50, holt.getZ(), 29).sharp(holt));
					say("brief.holt3");
				});
				look(mate, holt);
				mood(mate, Mood.SLY);
				say("brief.marek1", 14);
				mood(me, Mood.SMILE);
				byHand(() -> {
					// nobody laughs, and then somebody nearly does
					film(Shot.of(4).steady().key(SX + 18.3, F + 1.66, SZ + 7.9, holt.getX(), F + 1.52, holt.getZ(), 26).key(SX + 18.5, F + 1.65, SZ + 7.85, holt.getX(), F + 1.53, holt.getZ(), 23).sharp(holt));
					pause(1.1);
					mood(holt, Mood.SMILE);
					pause(0.7);
					mood(holt, Mood.FOCUS);
					say("brief.holt4");
				});
				film(Shot.of(3).steady().key(SX + 19.7, F + 1.62, SZ + 7.9, SX + 16.35, F + 1.42, SZ + 7.6, 42).key(SX + 19.5, F + 1.62, SZ + 7.9, SX + 16.35, F + 1.42, SZ + 7.6, 41).sharp(mate));
				mate.stay(Gesture.NONE);
				mate.act(Gesture.SALUTE);
				me.act(Gesture.SALUTE);
				pause(1.3);
			}, holt, mate, me);
			out();
		});
		empty();
	}

	/** Two of them run through the rain to their aircraft, as they have done a hundred times. */
	private void out() {
		dark(0.4);
		tone("cold");
		double x = SX - 5.5, z = SZ + 12;
		aside(new Vec3(x, F, z + 14));
		PersonEntity me = self(new Vec3(x + 0.9, F, z - 1.5), 0), mate = person(Who.MAREK, x - 0.9, F, z - 2.6, 0);
		mood(mate, Mood.LAUGH);
		mood(me, Mood.SMILE);
		look(mate, me);
		send(me, RUN, new Vec3(x + 0.7, F, z + 26));
		send(mate, RUN, new Vec3(x - 1.1, F, z + 25));
		film(Shot.of(5).steady().key(x - 2.6, F + 0.85, z + 13.5, x, F + 1.5, z - 1, 36).key(x - 3.0, F + 0.8, z + 18.5, x, F + 1.4, z + 8, 38).sharp(mate).hand(0.9));
		light(0.35);
		pause(1.0);
		bolt(new Vec3(x + 90, 63, z - 320));
		pause(2.2);
		dark(0.6);
	}

	private void rain() {
		hour(22.4);
		storm(1);
		music("storm", 4);
		park();
		place(new Vec3(HANGAR.x + 4, F, HANGAR.z + 10), -115, 2);
		PersonEntity yuna = person(Who.YUNA, HANGAR.x + 11.2, F, HANGAR.z + 5.2, 60);
		settle(8);
		light(1);
		Vec3 start = place(START, ROUTE.getFirst());
		ahead(start.x, start.z);
		look(yuna, lead());
		goal("board");
		pause(0.8);
		tell("rain.yuna1");
		if (is("paper_plane")) {
			spot("yuna", yuna, "talk");
			until(() -> used("yuna") || aboard());
			noSpot("yuna");
			if (!aboard()) {
				silence();
				PersonEntity me = before(yuna, 1.5);
				talk(() -> {
					tone("lamp");
					me.hold(new ItemStack(B2Registry.PAPER_PLANE));
					me.stay(Gesture.HOLD_UP);
					mood(yuna, Mood.TENDER);
					say("rain.yuna2");
					boolean on = ask("rain.a1", "rain.a2") == 0;
					note("plane_on_panel", on ? 1 : 0);
					panel();
					mood(me, Mood.SMILE);
					me.act(Gesture.NOD);
					if (on) {
						yuna.act(Gesture.THUMB);
						sound("paper", 0.8, 1);
					}
					pause(0.9);
					wake(me);
				}, yuna, me);
			}
		}
		mark("jet", plane(), "jet");
		hint("board");
		until(this::aboard);
		noMark("jet");
		noHint();
		noGoal();
		silence();
		into(yuna);
		empty();
	}

	/** The glass closes, and two aircraft leave the ground one after the other. */
	private void into(PersonEntity yuna) {
		scene(() -> {
			tone("cold");
			JetEntity mine = plane();
			if (mine == null) return;
			PersonEntity me = pilot(Who.YOU, mine);
			mood(me, Mood.FOCUS);
			film(panel(mine, me, 4));
			pause(0.6);
			sound("switch", 0.8, 1);
			pause(0.6);
			if (is("plane_on_panel")) sound("paper", 0.7, 1.1);
			pause(0.8);
			film(face(mine, me, 4));
			sound("switch", 0.8, 1.15);
			bolt(HANGAR.add(-420, -F + 63, 160));
			pause(1.7);
			Vec3 her = yuna.position().add(0, 1.5, 0), to = mine.position().subtract(yuna.position()).multiply(1, 0, 1).normalize(), from = her.add(to.scale(2.2)).add(-to.z * 0.75, 0.06, to.x * 0.75);
			film(Shot.of(3).steady().key(from, her, 34).key(from.add(her.subtract(from).scale(0.08)), her, 31).sharp(yuna));
			look(yuna, mine);
			yuna.act(Gesture.WAVE);
			mood(yuna, Mood.WORRY);
			pause(1.7);
			dark(0.5);
			remove(me);
			aside(runway(210, 15, 0));
			WingmanEntity one = wingman(Who.YOU, runway(120, 4.5, 0), 0), two = wingman(Who.MAREK, runway(66, -6.5, 0), 0);
			List<Vec3> up = List.of(runway(270, 4, 0), runway(340, 3, 6), runway(440, 0, 34), runway(630, -10, 96));
			game(() -> {
				one.auto().put(one.position(), new Vec3(0, 0, 50));
				two.auto().put(two.position(), new Vec3(0, 0, 50));
				one.auto().fly(9, up, 56, 62, 66, 72);
				two.auto().fly(9, up.stream().map(v -> v.add(-12, 0, 0)).toList(), 56, 62, 66, 72);
			});
			// the first one roars past the camera, and the second one comes out of the spray behind it
			open(Shot.of(4).steady().watch(one, Shot.PLACE).key(runway(206, 13.5, 0.9), new Vec3(0, 2.2, 0), 30).key(runway(206.5, 13.5, 1.0), new Vec3(0, 2.4, 0), 50).key(runway(207, 13.4, 1.1), new Vec3(0, 2.4, 0), 44).hand(1.1).soft(0.5));
			light(0.35);
			pause(1.0);
			bolt(runway(330, -260, -F + 63));
			pause(0.9);
			sound("jet_low", 0.8, 1);
			pause(0.7);
			film(Shot.of(4).steady().key(runway(214, -1.2, 1.15), runway(330, -3, 9), 50).key(runway(217, -1.2, 1.3), runway(480, -5, 46), 42).hand(1.3).soft(0.4));
			pause(0.9);
			bolt(runway(900, -420, -F + 63));
			pause(2.5);
			dark(1);
		});
	}

	// ---- the flight ---------------------------------------------------------------------------------------------------------------------------

	/** Lightning somewhere around the player, more often far away than near. */
	private void lightning() {
		beside(() -> {
			while (true) {
				pause(4 + 9 * Math.random());
				double a = Math.random() * Math.PI * 2, r = 320 + 900 * Math.random();
				Vec3 at = game(() -> lead() == null ? Vec3.ZERO : lead().position());
				bolt(new Vec3(at.x + Math.cos(a) * r, 63, at.z + Math.sin(a) * r));
				// often a second one follows at once
				if (Math.random() < 0.35) {
					pause(0.3 + 0.5 * Math.random());
					bolt(new Vec3(at.x + Math.cos(a + 0.3) * r * 1.3, 63, at.z + Math.sin(a + 0.3) * r * 1.3));
				}
			}
		});
	}

	/** Where the player begins when the big one flies from one place to another: on its left and behind it. */
	private static Vec3 place(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1).normalize(), right = new Vec3(-way.z, 0, way.x);
		return from.subtract(right.scale(150)).subtract(way.scale(120)).add(0, -14, 0);
	}

	/** The aircraft of the convoy in the air, and the player on the left of the big one. */
	private void convoy(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1).normalize(), right = new Vec3(-way.z, 0, way.x);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		liner = heavy(B2Registry.LINER, from, way.scale(66));
		game(() -> liner.auto().wheels(false));
		marek = wingman(Who.MAREK, from.add(right.scale(74)), yaw);
		game(() -> {
			marek.auto().wheels(false);
			marek.auto().put(from.add(right.scale(74)), way.scale(66));
			marek.auto().beside(liner, new Vec3(74, 3, 26));
		});
		launch(place(from, to), yaw, 68);
	}

	private void night() {
		hour(22.6);
		storm(1);
		music("storm", 5);
		convoy(START, ROUTE.getFirst());
		game(() -> liner.auto().fly(4, ROUTE, 66));
		settle(6);
		lightning();
		scene(() -> {
			tone("cold");
			PersonEntity friend = pilot(Who.MAREK, marek), me = pilot(Who.YOU, plane());
			mood(friend, Mood.SMILE);
			mood(me, Mood.FOCUS);
			film(Shot.of(7.5).steady().on(liner, Shot.FACING).watch(liner, Shot.FACING).key(-58, -6, -66, 6, 4, 0, 44).key(-68, 2, -36, 10, 4, 6, 44).hand(0.6));
			light(1.6);
			caption("night");
			pause(1.5);
			flash(-520, 600);
			tell("night.captain1");
			pause(3.0);
			film(face(plane(), me, 4));
			pause(1.9);
			film(panel(plane(), me, 4));
			pause(1.7);
			remove(friend);
			remove(me);
		});
		stay();
		tell("night.vera1");
		goal("formation");
		hint("formation");
		mark("liner", liner, "liner");
		int[] held = {0};
		boolean soon = until(26, () -> held(held, 60));
		if (!soon) {
			tell("night.join1");
			if (!until(30, () -> held(held, 60))) tell("night.join2");
			until(() -> held(held, 50));
		}
		noMark("liner");
		done();
		noHint();
		silence();
		pause(0.8);
		window();
		goal("escort");
		pause(1.5);
		scene(() -> {
			tone("cold");
			PersonEntity friend = pilot(Who.MAREK, marek);
			mood(friend, Mood.GRIN);
			film(side(marek, friend, 7));
			shown(friend);
			game(() -> friend.turnHead(-34, 4));
			say("night.marek1");
			shown(null);
			remove(friend);
		});
		goal("wings");
		forget("wings");
		hint("wings");
		until(40, () -> done("wings") > 0);
		noHint();
		done();
		game(() -> marek.auto().rock());
		pause(0.9);
		say("night.marek2");
		pause(0.3);
		scene(() -> {
			tone("cold");
			PersonEntity vera = tower(2);
			mood(vera, Mood.SMILE);
			film(desk(vera, 6));
			shown(vera);
			pause(0.4);
			say("night.vera2");
			film(screen(vera, 3));
			pause(1.3);
			shown(null);
			close(vera);
		});
		pause(0.8);
		say("night.captain2");
		say("night.marek3");
		goal("wave");
		forget("wings");
		hint("wings");
		boolean waved = until(24, () -> done("wings") > 0);
		noHint();
		if (waved) done();
		else noGoal();
		note("waved", waved ? 1 : 2);
		pause(0.5);
		if (waved) saw();
		goal("escort");
		pause(2.5);
	}

	/** In the cabin: somebody is proud of somebody. */
	private void window() {
		scene(() -> {
			tone("warm");
			PersonEntity[] in = cabin();
			PersonEntity ida = in[0], teo = in[1];
			mood(ida, Mood.TENDER);
			mood(teo, Mood.SMILE);
			film(glass(ida, 4));
			pause(1.9);
			flash(-300, 500);
			game(() -> teo.turnHead(-50, 0));
			pause(0.8);
			film(aisle(teo, 5));
			say("night.teo1");
			game(() -> ida.turnHead(38, 4));
			mood(ida, Mood.SMILE);
			film(seat(ida, 6));
			pause(0.5);
			tell("night.ida1");
			pause(1.5);
			game(() -> ida.turnHead(-80, 0));
			// what she sees
			pause(0.5);
			film(Shot.of(4).on(liner, Shot.FACING).watch(plane(), Shot.PLACE).key(-9, 4, -10, 0, 1.6, 0, 17).key(-9, 4, -10, 0, 1.6, 0, 13).hand(0.5).soft(0.2));
			pause(0.5);
			flash(-460, 260);
			silence();
			game(() -> ida.turnHead(30, 6));
			mood(teo, Mood.TENDER);
			game(() -> teo.turnHead(-22, 10));
			film(aisle(teo, 7));
			say("night.teo2");
			game(() -> ida.turnHead(-80, 0));
			film(near(around(ida), ida, 4).key(-0.30, 1.50, 0.95, -1.70, 1.28, -0.55, 50).key(-0.36, 1.49, 0.88, -1.70, 1.28, -0.55, 46));
			pause(1.6);
			close(ida, teo);
		});
	}

	/** He has rocked his wings for her. */
	private void saw() {
		scene(() -> {
			tone("warm");
			PersonEntity[] in = cabin();
			PersonEntity ida = in[0], teo = in[1];
			mood(ida, Mood.LAUGH);
			mood(teo, Mood.SMILE);
			film(Shot.of(3).on(liner, Shot.FACING).watch(plane(), Shot.PLACE).key(-9, 4, -10, 0, 1.6, 0, 15).key(-9, 4, -10, 0, 1.6, 0, 13).hand(0.5).soft(0.2));
			pause(1.3);
			film(glass(ida, 4));
			ida.act(Gesture.WAVE);
			pause(1.5);
			game(() -> {
				ida.turnHead(40, 2);
				teo.turnHead(-50, 0);
			});
			film(seat(ida, 4));
			say("night.ida2");
			pause(0.4);
			game(() -> ida.turnHead(-80, 0));
			mood(ida, Mood.TENDER);
			pause(1.1);
			close(ida, teo);
		});
	}

	private boolean held(int[] n, int enough) {
		// left of the big one, and not far away
		JetEntity a = plane();
		if (a == null || liner == null) return false;
		Vec3 v = liner.velocity().multiply(1, 0, 1).normalize(), off = a.position().subtract(liner.position());
		double side = off.x * -v.z + off.z * v.x;
		n[0] = off.length() < 175 && side < -18 ? n[0] + 1 : Math.max(0, n[0] - 3);
		return n[0] > enough;
	}

	/** Somebody who leaves the aircraft that he is meant to protect does not see how the story goes on. */
	private void stay() {
		beside(() -> {
			while (true) {
				until(() -> far(liner) > 900);
				tell("night.join2");
				if (!until(28, () -> far(liner) < 700)) {
					game(() -> fail("liner"));
					until(() -> false);
				}
			}
		});
	}

	/** The third mark. */
	private void third() {
		if (cold) {
			hour(22.65);
			storm(1);
			music("storm", 3);
			convoy(LATE, ROUTE.get(1));
			game(() -> liner.auto().fly(4, ROUTE.subList(1, ROUTE.size()), 66));
			settle(6);
			light(1);
			goal("escort");
			pause(2);
		}
		lightning();
		stay();
		nemo = heavy(B2Registry.NEMO, liner.position().add(0, -160, 0), liner.velocity());
		game(() -> {
			nemo.seen(false);
			nemo.auto().wheels(false);
			nemo.auto().limits(20, 150, 90);
			nemo.auto().beside(liner, new Vec3(46, -58, 34));
		});
		flash(210, 420);
		pause(1.1);
		// it is there for the blink of an eye
		game(() -> nemo.seen(true));
		sound("ping", 0.9, 0.8);
		sigh("gasp");
		pause(0.6);
		game(() -> nemo.seen(false));
		pause(0.8);
		say("night.vera3");
		hint("answer");
		int answer = ask(9, 1, "night.a1", "night.a2");
		noHint();
		note("said_three", answer == 0 ? 1 : 2);
		noGoal();
		music(null, 1);
		scene(this::seconds);
		sound("hit_low", 1, 1);
		show("flash", "white");
		noise(1);
		empty();
		show("static", "on");
	}

	/** Eleven seconds, and everybody who lives through them: one after the other, although all of it happens at once. */
	private void seconds() {
		tone("cold");
		PersonEntity vera = tower(2), friend = pilot(Who.MAREK, marek);
		PersonEntity[] in = cabin();
		PersonEntity ida = in[0], teo = in[1];
		SetEntity room = around(ida), dark = around(vera);
		game(() -> marek.auto().beside(nemo, new Vec3(-24, 16, 66)));
		mood(vera, Mood.WORRY);
		mood(friend, Mood.FOCUS);
		mood(ida, Mood.TENDER);
		// two marks. wait. now three
		film(listens(vera, 4));
		shown(vera);
		tell("night.vera4");
		pause(1.5);
		film(screen(vera, 4));
		pause(0.5);
		game(() -> {
			dark.state(3);
			nemo.seen(true);
		});
		sound("ping", 1, 0.7);
		noise(0.25);
		double gasp = takes("fx.marek.gasp") * 0.75, all = Math.max(SECONDS, lasts("night.vera4") / 3 + gasp + lasts("night.marek4", "night.vera5", "night.ida3", "night.teo3", "night.captain3", "night.vera11", "night.marek5") + 1.5);
		show("clock", SECONDS + "/" + String.format(java.util.Locale.ROOT, "%.1f", all));
		long start = game(level::getGameTime);
		beside(() -> {
			for (int i = 0; i < SECONDS; i++) {
				sound("tick", 0.8, 1);
				if (i > 5) sound("heart", 0.9, 1);
				if (i == 7) noise(0.5);
				if (i == 9) noise(0.8);
				exactly(all / SECONDS);
			}
		});
		pause(0.8);
		mood(vera, Mood.FEAR);
		film(listens(vera, 3));
		until(4, this::quiet);
		shown(friend);
		// what he has below him
		film(side(marek, friend, 5));
		game(() -> friend.turnHead(-44, 30));
		tell("night.marek4");
		pause(0.8);
		flash(-420, 900);
		mood(friend, Mood.SURPRISE);
		pause(0.7);
		film(Shot.of(5).on(nemo, Shot.FACING).watch(nemo, Shot.FACING).key(26, 15, 36, -6, 12, -6, 60).key(18, 9, 24, -1, 4, -3, 48).hand(1.2));
		beside(() -> {
			pause(0.5);
			flash(-560, 720);
			pause(0.7);
			flash(-700, 640);
			pause(0.8);
			flash(-380, 1000);
		});
		pause(2.1);
		film(eyes(marek, friend, 3));
		mood(friend, Mood.FEAR);
		game(() -> {
			friend.turnHead(4, 4);
			ida.turnHead(24, -12);
			teo.turnHead(-30, 0);
		});
		until(6, this::quiet);
		shown(vera);
		film(desk(vera, 2));
		say("night.vera5", 2);
		// where the light goes out
		tone("alarm");
		game(() -> room.flicker(0.85F));
		mood(ida, Mood.WORRY);
		mood(teo, Mood.FOCUS);
		film(seat(ida, 3).hand(1.3));
		sound("rumble", 0.7, 1.2);
		say("night.ida3", 3);
		game(() -> {
			teo.turnHead(12, 24);
			ida.turnHead(52, 6);
			nemo.auto().beside(liner, new Vec3(20, -25, 6));
		});
		mood(teo, Mood.FEAR);
		film(near(room, teo, 4).key(0.52, 1.50, -2.34, 1.61, 1.33, -1.06, 40).key(0.62, 1.49, -2.24, 1.61, 1.34, -1.06, 36).hand(1.3));
		say("night.teo3", 3);
		game(() -> ida.turnHead(-80, 14));
		mood(ida, Mood.FEAR);
		tell("night.captain3");
		film(glass(ida, 4).hand(1.1));
		pause(1.5);
		// it opens its eye
		game(() -> nemo.setOpen(true));
		film(Shot.of(4).on(liner, Shot.FACING).watch(nemo, Shot.PLACE).key(8, 2, -26, 0, 1.6, 0, 50).key(8, 1, -22, 0, 1.6, 0, 38).hand(1.4));
		flash(360, 700);
		pause(0.9);
		flash(520, 560);
		until(6, this::quiet);
		tone("cold");
		shown(null);
		mood(vera, Mood.CRY);
		game(() -> dark.state(3));
		film(near(dark, vera, 4).key(-0.38, 1.42, -1.18, 0, 1.33, 0.05, 36).key(-0.30, 1.41, -1.04, 0, 1.34, 0.05, 32).hand(0.8));
		say("night.vera11", 2);
		// no man could bear this turn
		game(() -> {
			Vec3 at = nemo.position(), v = nemo.velocity().normalize(), r = new Vec3(-v.z, 0, v.x);
			nemo.auto().fly(60, List.of(at.add(v.scale(70)).add(r.scale(24)).add(0, -8, 0), at.add(v.scale(60)).add(r.scale(70)).add(0, 40, 0), at.add(v.scale(20)).add(r.scale(30)).add(0, 78, 0), at.add(v.scale(220)).subtract(r.scale(20)).add(0, 70, 0)), 95);
		});
		shown(friend);
		breathe("fx.marek.gasp");
		film(Shot.of(3).on(liner, Shot.FACING).watch(nemo, Shot.PLACE).key(12, 6, -14, 0, 1.6, 0, 50).key(13, 7, -18, 0, 1.6, 0, 40).hand(1.2));
		exactly(gasp);
		tell("night.marek5");
		pause(1.2);
		game(() -> friend.turnHead(6, -14));
		tone("alarm");
		film(eyes(marek, friend, 3).hand(1.6));
		jolt(0.7);
		flash(-260, 420);
		// the last second comes while he is still speaking
		until(8, () -> level.getGameTime() - start >= all * 20);
		hush();
		shown(null);
		ink();
	}

	/** Lightning at a place measured from the player. @param right blocks to the right of his way, @param ahead and in front of him */
	private void flash(double right, double ahead) {
		Vec3 at = game(() -> {
			Vec3 v = plane() == null ? new Vec3(0, 0, 1) : plane().velocity().multiply(1, 0, 1).normalize(), p = lead() == null ? Vec3.ZERO : lead().position();
			return p.add(v.scale(ahead)).add(-v.z * right, 0, v.x * right);
		});
		bolt(new Vec3(at.x, 63, at.z));
	}

	// ---- nobody else is there -------------------------------------------------------------------------------------------------------------------

	private void alone() {
		if (cold) {
			hour(22.7);
			storm(1);
			launch(ALONE, -70, 68);
			noise(1);
			settle(6);
			light(1);
		}
		lightning();
		scene(() -> {
			tone("cold");
			PersonEntity me = pilot(Who.YOU, plane());
			mood(me, Mood.SURPRISE);
			sound("ringing", 0.5, 1);
			// one of them is left
			film(eyes(plane(), me, 4));
			pause(1.3);
			game(() -> me.turnHead(52, 0));
			pause(1.1);
			film(side(plane(), me, 3));
			game(() -> me.turnHead(-50, 0));
			mood(me, Mood.FEAR);
			pause(1.5);
			film(Shot.of(8).steady().on(plane(), Shot.FACING).watch(plane(), Shot.FACING).key(-26, 9, 58, 0, 2, -20, 44).key(-64, 26, 148, 0, 2, -40, 44).hand(0.7));
			tell("night.vera6");
			pause(1.2);
			flash(-700, 900);
			pause(1.6);
			PersonEntity vera = tower(1);
			mood(vera, Mood.WORRY);
			shown(vera);
			film(desk(vera, 4));
			silence();
			pause(0.5);
			film(screen(vera, 4));
			pause(1.3);
			mood(vera, Mood.CRY);
			film(listens(vera, 5));
			say("night.vera7");
			breathe("fx.vera.cry");
			exactly(Math.max(0.9, takes("fx.vera.cry") * 0.6));
			shown(null);
			close(vera);
			remove(me);
		});
		pause(0.6);
		say("night.staff1");
		hint("answer");
		int answer = ask(24, 0, "night.b1", "night.b2");
		noHint();
		note("flew_on", answer);
		jump(answer == 1 ? "dark" : "home");
	}

	private void home() {
		if (cold) {
			hour(22.8);
			storm(1);
			launch(HOME, 115, 68);
			settle(6);
			light(1);
		}
		lightning();
		noise(0.5);
		music("loss", 6);
		goal("home");
		mark("home", new Vec3(-4500, F + 20, -2200), "home");
		pause(6);
		noise(0.2);
		say("night.vera8");
		pause(9);
		noise(0);
		ahead(HANGAR.x, HANGAR.z);
		scene(() -> {
			tone("cold");
			PersonEntity vera = tower(1);
			mood(vera, Mood.CRY);
			film(listens(vera, 6));
			shown(vera);
			say("night.vera9");
			pause(0.5);
			shown(null);
			close(vera);
		});
		ask(12, 0, "night.c1");
		sound("click", 0.8, 1);
		pause(0.35);
		sound("click", 0.8, 1);
		pause(0.5);
		scene(() -> {
			tone("cold");
			PersonEntity vera = tower(1), me = pilot(Who.YOU, plane());
			mood(vera, Mood.CRY);
			mood(me, Mood.SAD);
			film(listens(vera, 4));
			breathe("fx.vera.breath");
			pause(0.7);
			vera.act(Gesture.WIPE);
			mood(vera, Mood.TENDER);
			exactly(Math.max(0, takes("fx.vera.breath") - 1));
			shown(vera);
			tell("night.vera10");
			pause(2.4);
			// his place on the right is empty
			film(near(plane(), me, 5).key(0.98, 4.24, -6.52, 0.02, 3.98, -5.4, 37).key(0.88, 4.22, -6.40, 0.02, 3.99, -5.4, 34));
			pause(0.5);
			game(() -> me.turnHead(48, 0));
			pause(1.5);
			film(Shot.of(4).steady().on(plane(), Shot.BODY).watch(plane(), Shot.BODY).key(0.45, 4.30, -5.30, 9, 3.5, -1.6, 54).key(0.45, 4.30, -5.30, 9, 3.6, -0.4, 51).hand(0.9).without(me));
			silence();
			pause(1.7);
			shown(null);
			close(vera);
			remove(me);
		});
		until(70, () -> far(-4500, -2200) < 2300 || !flying());
		pause(2);
		noMark("home");
		noGoal();
		dark(1.8);
	}

	// ---- into the dark ---------------------------------------------------------------------------------------------------------------------------------

	private void dark() {
		if (cold) {
			hour(22.7);
			storm(1);
			launch(DARK, -90, 68);
			settle(6);
			light(1);
		}
		lightning();
		noise(1);
		goal("dark");
		hint("blind");
		tell("dark.staff1", "dark.vera1");
		beside(() -> {
			pause(26);
			say("dark.vera2");
			show("static", "on");
			noHint();
		});
		// the island is on no map, and nobody helps to find it
		boolean found = until(300, () -> far(Nine.STAND_X + 80, Nine.Z) < 950 && height() < 700);
		if (!found) {
			noise(0.3);
			say("dark.vera3");
			note("flew_on", 2);
			jump("home");
			return;
		}
		hush();
		noise(0.45);
		pause(1);
		say("dark.captain1");
		goal("nine");
		mark("runway", new Vec3(Nine.STAND_X + 80, Nine.F + 2, Nine.Z), "runway");
		noise(0.15);
		until(() -> aboard() && !flying() && far(Nine.STAND_X + 80, Nine.Z) < 260 && speed() < 60);
		sigh("relief");
		noMark("runway");
		done();
		dark(1.6);
	}

	/** The war that never was. */
	private void nine() {
		hour(23.2);
		storm(0.3);
		noise(0);
		music("ida", 5);
		empty();
		liner = heavy(B2Registry.LINER, new Vec3(Nine.STAND_X, Nine.F, Nine.STAND_Z), new Vec3(0, 0, 0.01));
		game(() -> {
			liner.setFlagsOnGround();
			liner.place(Nine.STAND_X, Nine.F, Nine.STAND_Z, -60);
			liner.auto().stand();
		});
		double x = Nine.SHED_X + 7, z = Nine.SHED_Z + 12;
		PersonEntity ida = person(Who.IDA, x - 6, Nine.F, z + 9, -90), mate = person(Who.MAREK, x, Nine.F, z - 7, 0);
		aside(new Vec3(x + 4, Nine.F, z + 9));
		scene(() -> {
			tone("cold");
			PersonEntity me = self(new Vec3(x + 4, Nine.F, z + 9), 90);
			me.stay(Gesture.HELMET);
			mood(me, Mood.FEAR);
			open(Shot.of(8).steady().key(x + 26, Nine.F + 7, z + 32, x - 10, Nine.F + 3, z, 48).key(x + 16, Nine.F + 4, z + 24, x - 6, Nine.F + 2, z + 4, 46).hand(0.6));
			light(2);
			ahead(-100, -600);
			caption("nine");
			pause(5);
			// somebody runs out of the dark
			look(me, ida);
			mood(ida, Mood.CRY);
			look(ida, me);
			send(ida, RUN, new Vec3(x + 3.25, Nine.F, z + 9));
			film(Shot.of(3).steady().key(x + 1.6, Nine.F + 1.55, z + 10.4, x + 4, Nine.F + 1.5, z + 9, 30).key(x + 1.9, Nine.F + 1.55, z + 10.3, x + 4, Nine.F + 1.52, z + 9, 27).sharp(me));
			pause(0.7);
			mood(me, Mood.SURPRISE);
			until(6, () -> !ida.walking());
			me.stay(Gesture.NONE);
			game(() -> {
				ida.stay(Gesture.HUG);
				me.stay(Gesture.HUG);
			});
			mood(me, Mood.CRY);
			mood(ida, Mood.TENDER);
			film(Shot.of(9).steady().key(x + 5.7, Nine.F + 1.72, z + 10.0, x + 3.5, Nine.F + 1.48, z + 9, 34).key(x + 5.3, Nine.F + 1.70, z + 10.3, x + 3.5, Nine.F + 1.50, z + 9, 30).sharp(ida));
			pause(1.6);
			say("dark.ida1");
			Vec3 mine = new Vec3(x + 4, Nine.F, z + 9), hers = new Vec3(x + 3.7, Nine.F, z + 10.25), his = new Vec3(x + 2.5, Nine.F, z + 7.6);
			send(mate, RUN, new Vec3(x, Nine.F, z - 2), his);
			game(() -> {
				me.stay(Gesture.NONE);
				ida.stay(Gesture.NONE);
				me.look(mate);
				ida.look(mate);
			});
			mood(mate, Mood.LAUGH);
			mood(me, Mood.LAUGH);
			mood(ida, Mood.LAUGH);
			film(Shot.of(5).steady().key(x + 4.9, Nine.F + 1.7, z + 7.6, x + 0.6, Nine.F + 1.4, z + 0.6, 40).key(x + 4.9, Nine.F + 1.7, z + 7.9, x + 2.2, Nine.F + 1.5, z + 6.6, 38).sharp(mate));
			send(ida, STROLL, hers);
			until(6, () -> !mate.walking());
			talk(() -> byHand(() -> {
				look(mate, me);
				film(over(mate, his, mine, 1.75, 0.80, 36, 0.10, 6));
				mate.act(Gesture.LIFT);
				tell("dark.marek1");
				exactly(Math.max(2, lasts("dark.marek1") * 0.58));
				film(Shot.of(4).steady().key(x + 1.9, Nine.F + 1.60, z + 8.0, x + 3.9, Nine.F + 1.44, z + 9.6, 40).key(x + 2.05, Nine.F + 1.60, z + 8.1, x + 3.9, Nine.F + 1.45, z + 9.6, 38).sharp(ida));
				me.act(Gesture.LAUGH);
				silence();
				breathe("fx.ida.laugh", 0.6);
				mood(ida, Mood.SLY);
				look(ida, me);
				look(me, ida);
				film(over(ida, hers, mine, 1.60, 0.66, 34, 0.12, 6));
				say("dark.ida2");
			}), mate, me, ida);
			// three of them in the rain, and nobody has died
			film(Shot.of(6).steady().key(x + 8.6, Nine.F + 1.9, z + 9.7, x + 3.4, Nine.F + 1.25, z + 9.0, 40).key(x + 14.5, Nine.F + 4.4, z + 11.0, x + 2.6, Nine.F + 1.3, z + 8.6, 46).sharp(me).soft(0.5));
			mood(ida, Mood.LAUGH);
			breathe("fx.marek.laugh");
			pause(2.6);
			dark(1.6);
			empty();
			// the morning after: the sun over the strait
			vanish(-100, 110, -600);
			hour(5.95);
			weather(0, 0);
			tone("dawn");
			open(Shot.of(16).steady().key(-900, 86, -900, 1300, 92, 60, 46).key(300, 120, -500, 2200, 100, -80, 46));
			light(2.4);
			pause(1);
			say("dark.news1");
			pause(0.8);
			say("dark.marek2");
			title("noend", 6);
			pause(6.5);
			dark(2);
		});
		note("no_war", 1);
		show("credits", decisions() + " nowar");
		// whoever comes back decides once more
		game(() -> story.point("alone"));
		until(() -> false);
	}

	// ---- on the ground again ---------------------------------------------------------------------------------------------------------------------------------

	private void after() {
		hour(23.4);
		storm(0.8);
		noise(0);
		music("loss", 5);
		empty();
		park();
		aside(HANGAR.add(8, 0, 4));
		int[] answer = {1};
		scene(() -> {
			tone("cold");
			PersonEntity me = self(HANGAR.add(-7.6, 0, -3.2), 90), yuna = person(Who.YUNA, HANGAR.x + 17, F, HANGAR.z + 9.5, 60);
			me.stay(Gesture.HELMET);
			mood(me, Mood.TIRED);
			// he stands in the rain and does not come in
			open(Shot.of(8).steady().key(HANGAR.x + 12.5, F + 1.45, HANGAR.z + 7.4, HANGAR.x - 12, F + 2.5, HANGAR.z - 4.6, 42).key(HANGAR.x + 9.6, F + 1.45, HANGAR.z + 5.2, HANGAR.x - 12, F + 2.3, HANGAR.z - 4.4, 38).sharp(me).soft(0.7));
			light(2);
			caption("after");
			pause(3.4);
			film(Shot.of(6).steady().key(HANGAR.x - 9.9, F + 1.52, HANGAR.z - 4.5, me.getX(), F + 1.46, me.getZ(), 31).key(HANGAR.x - 9.6, F + 1.52, HANGAR.z - 4.35, me.getX(), F + 1.48, me.getZ(), 28).sharp(me));
			send(yuna, RUN, HANGAR.add(5, 0, 6), HANGAR.add(-3.5, 0, 0.6), HANGAR.add(-6.5, 0, -2.5));
			mood(yuna, Mood.SMILE);
			look(yuna, me);
			pause(1.8);
			bolt(HANGAR.add(-260, -F + 63, 180));
			until(6, () -> !yuna.walking());
			look(me, yuna);
			Vec3 his = HANGAR.add(-7.6, 0, -3.2), hers = HANGAR.add(-6.5, 0, -2.5), near = HANGAR.add(-7.05, 0, -2.85), back = HANGAR.add(-8.05, 0, -3.48);
			talk(() -> byHand(() -> {
				film(over(yuna, hers, his, 1.75, 0.85, 36, 0.14, 7));
				say("after.yuna1");
				film(over(me, his, hers, 1.75, -0.80, 34, 0.08, 3));
				mood(me, Mood.SAD);
				pause(1.5);
				// the place beside him is empty
				look(yuna, new Vec3(HANGAR.x - 7, F + 1.4, Skala.HANGAR_Z[1]));
				mood(yuna, Mood.WORRY);
				film(Shot.of(6).steady().key(HANGAR.x - 13, F + 2.2, HANGAR.z - 20, HANGAR.x + 14, F + 2.6, Skala.HANGAR_Z[1] + 2, 48).key(HANGAR.x - 11.6, F + 2.2, HANGAR.z - 22.5, HANGAR.x + 14, F + 2.6, Skala.HANGAR_Z[1], 46));
				tell("after.yuna2");
				exactly(Math.max(1.6, lasts("after.yuna2") * 0.45));
				film(Shot.of(5).steady().key(hers.add(-0.70, 1.56, -1.70), hers.add(0, 1.47, 0), 36).key(hers.add(-0.62, 1.55, -1.50), hers.add(0, 1.48, 0), 32).sharp(yuna));
				silence();
				pause(0.7);
				// she takes him by the collar
				look(yuna, me);
				mood(yuna, Mood.CRY);
				pause(0.35);
				double long_ = lasts("after.yuna3");
				// right into the eyes of whoever plays
				film(over(yuna, near, his, 1.22, 0.16, 47, 0.14, 5).hand(2.4).without(me));
				game(() -> yuna.walk(WALK, List.of(near)));
				pause(0.3);
				yuna.stay(Gesture.REACH);
				jolt(0.35);
				tell("after.yuna3");
				exactly(Math.max(1.3, long_ * 0.42));
				game(() -> {
					me.walk(STROLL, List.of(back));
					yuna.stay(Gesture.SCREAM);
				});
				jolt(0.5);
				film(over(me, back, near, 1.55, -0.62, 34, 0.10, 3).hand(1.8));
				mood(me, Mood.CRY);
				exactly(Math.max(0.9, long_ * 0.20));
				film(over(yuna, near, back, 1.12, -0.12, 46, 0.16, 5).hand(2.4).without(me));
				silence();
				pause(0.4);
				film(over(me, back, near, 1.45, -0.60, 32, 0.08, 3).hand(1.2));
				me.act(Gesture.SHAKE);
				pause(1.4);
				// and then there is nobody left to shout at
				yuna.stay(Gesture.GRIEF);
				breathe("fx.yuna.sob");
				Vec3 d = back.subtract(near).normalize(), mid = back.add(near).scale(0.5);
				film(Shot.of(8).steady().key(mid.add(d.z * 2.9, 1.60, -d.x * 2.9), mid.add(0, 1.38, 0), 40).key(mid.add(d.z * 2.6, 1.58, -d.x * 2.6), mid.add(0, 1.40, 0), 37).sharp(yuna));
				pause(1.1);
				Vec3 to = back.subtract(d.scale(0.72));
				game(() -> yuna.walk(STROLL, List.of(to)));
				pause(0.45);
				game(() -> {
					me.stay(Gesture.HUG);
					me.face(near);
					yuna.stay(Gesture.HUG);
					yuna.face(back);
				});
				exactly(Math.max(1, takes("fx.yuna.sob") - 1.4));
				film(over(yuna, to, back, 1.62, -1.14, 31, 0.03, 7));
				say("after.yuna4");
				pause(0.9);
			}), yuna, me);
			// steps in the rain
			PersonEntity holt = person(Who.HOLT, HANGAR.x - 26, F, HANGAR.z - 10, -70);
			mood(holt, Mood.FOCUS);
			send(holt, WALK, HANGAR.add(-15, 0, -6.6), HANGAR.add(-9.9, 0, -4.1));
			film(Shot.of(7).steady().key(HANGAR.x - 6.0, F + 1.60, HANGAR.z - 6.3, HANGAR.x - 17, F + 1.4, HANGAR.z - 6.9, 34).key(HANGAR.x - 6.6, F + 1.58, HANGAR.z - 6.2, HANGAR.x - 11, F + 1.46, HANGAR.z - 4.8, 30).sharp(holt));
			pause(1.6);
			game(() -> {
				me.stay(Gesture.NONE);
				yuna.stay(Gesture.NONE);
				me.look(holt);
				yuna.look(holt);
			});
			until(8, () -> !holt.walking());
			look(holt, me);
			pause(0.3);
			game(() -> yuna.look((Entity) null));
			send(yuna, STROLL, HANGAR.add(-2, 0, 1), HANGAR.add(7, 0, 5));
			pause(0.9);
			talk(() -> {
				mood(me, Mood.TIRED);
				say("after.holt1");
				pause(0.5);
				say("after.holt2");
				answer[0] = ask("after.a1", "after.a2");
				if (answer[0] == 0) me.act(Gesture.SHAKE);
				else me.act(Gesture.NOD);
				mood(holt, Mood.SAD);
				pause(0.8);
				say(answer[0] == 0 ? "after.holt3a" : "after.holt3b");
				pause(0.6);
				byHand(() -> {
					// whoever gives such an order does not want to be looked at
					game(() -> holt.look((Entity) null));
					send(holt, STROLL, HANGAR.add(-12.5, 0, -5.9), HANGAR.add(-24, 0, -12));
					film(Shot.of(5).steady().key(HANGAR.x - 13.2, F + 1.54, HANGAR.z - 6.9, HANGAR.x - 9.6, F + 1.46, HANGAR.z - 4.1, 30).key(HANGAR.x - 14.6, F + 1.52, HANGAR.z - 7.6, HANGAR.x - 10.6, F + 1.44, HANGAR.z - 4.6, 30).sharp(holt));
					pause(2.6);
				});
			}, holt, me);
			dark(1.2);
			alone(yuna, holt);
		});
		note("told_holt", answer[0] == 0 ? 1 : 2);
		remember(Who.HOLT, answer[0] == 0 ? "spoke" : "obeyed", answer[0] == 0 ? -1 : 1);
		empty();
	}

	/** In the hangar of the one who has not come back. */
	private void alone(PersonEntity yuna, PersonEntity holt) {
		remove(yuna);
		remove(holt);
		double x = HANGAR.x + 9.5, z = Skala.HANGAR_Z[1] - 14.55;
		aside(new Vec3(x, F, z + 9));
		PersonEntity me = self(new Vec3(x, F, z), 0);
		me.stay(Gesture.FLOOR);
		me.hold(new ItemStack(B2Registry.PAPER_PLANE));
		mood(me, Mood.SAD);
		// two countries tell the same night, each in its own way
		open(Shot.of(9).steady().key(x + 1.15, F + 0.95, z + 2.0, x + 0.05, F + 0.72, z + 0.2, 36).key(x + 0.95, F + 0.88, z + 1.6, x + 0.05, F + 0.74, z + 0.2, 32).sharp(me).soft(0.8));
		light(1.4);
		pause(3.0);
		mood(me, Mood.CRY);
		tell("after.news1");
		pause(4.6);
		film(Shot.of(22).steady().key(x + 2.4, F + 1.5, z + 5.0, x + 0.2, F + 0.9, z + 0.4, 42).key(x + 8, F + 4.4, z + 17, x + 2, F + 1.8, z + 2, 48).key(x + 4, F + 8.2, z + 24, x + 1, F + 1.8, z + 2, 52).sharp(me).soft(0.4).hand(0.4));
		silence();
		pause(0.5);
		say("after.south1");
		pause(0.3);
		// from outside there is only a light in a gate
		film(Shot.of(14).steady().key(HANGAR.x - 30, F + 3.2, z + 22, HANGAR.x + 2, F + 4.5, z + 15, 42).key(HANGAR.x - 44, F + 7.5, z + 26, HANGAR.x + 2, F + 5, z + 13, 44).hand(0.6));
		say("after.news2");
		pause(0.4);
		say("after.south2");
		pause(0.5);
		dark(1.2);
		pause(0.6);
		sound("hit_low", 1, 1);
		title("six", 5);
		music(null, 4);
		pause(5.4);
	}

	/** Names of the decisions so far, for the end. */
	private String decisions() {
		return Alarm.decisions(this::fact);
	}
}
