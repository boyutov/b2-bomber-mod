package io.github.boyutov.b2.story.episode;

import static io.github.boyutov.b2.entity.PersonEntity.WALK;
import static io.github.boyutov.b2.story.land.Skala.F;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import io.github.boyutov.b2.story.Rings;
import io.github.boyutov.b2.story.Shot;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.story.land.Port;
import io.github.boyutov.b2.story.land.Range;
import io.github.boyutov.b2.story.land.Skala;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The last day of peace: a lesson in the air, an evening among friends, and a sister who has little time. */
public final class Peace extends Evening {
	/** Where the lesson flies: rings over the bay and out into the strait. */
	private static final List<Vec3> COURSE = List.of(new Vec3(-4590, 225, -1240), new Vec3(-4400, 268, -680), new Vec3(-3880, 305, -390), new Vec3(-3270, 338, -400), new Vec3(-2720, 368, -700), new Vec3(-2400, 395, -1130));
	/** The way down to the runway from the sea. */
	static final List<Vec3> GLIDE = List.of(new Vec3(-4600, 268, 180), new Vec3(-4600, 220, -370), new Vec3(-4600, 172, -910), new Vec3(-4600, 131, -1370), new Vec3(-4600, 101, -1710));
	/** Where the players are when they begin with a part in the air. */
	private static final Vec3 START = new Vec3(-4600, 170, -1780), FAR = new Vec3(-2300, 370, -600), BARGE = new Vec3(-2900, 300, -700), SEA = new Vec3(-4600, 300, 1050);
	private static final Vec3 HANGAR = new Vec3(Skala.HANGAR_X, F, Skala.HANGAR_Z[0] + 0.5);

	private WingmanEntity marek;

	public Peace(Story story) {
		super(story, "peace");
		part("dawn", this::dawn);
		part("hangar", this::hangar);
		part("start", this::start);
		part("steer", this::steer);
		part("tricks", () -> is("full"), this::tricks);
		part("signs", this::signs);
		part("range", this::range);
		part("barge", this::barge);
		part("decoys", this::decoys);
		part("landing", this::landing);
		part("evening", this::evening);
		part("ida", this::ida);
	}

	@Override
	protected String surroundings(String part) {
		return part.equals("evening") || part.equals("ida") ? "crowd" : "";
	}

	@Override
	protected Vec3 opens(String part) {
		return switch (part) {
			case "steer" -> START;
			case "tricks" -> COURSE.getLast();
			case "signs", "range", "decoys" -> FAR;
			case "barge" -> BARGE;
			case "landing" -> SEA;
			default -> super.opens(part);
		};
	}

	@Override
	protected String next() {
		return "eleven";
	}

	// ---- the morning ---------------------------------------------------------------------------------------------------------------------

	private void dawn() {
		scene(() -> {
			tomorrow();
			strait();
			base();
		});
	}

	/** What is going to happen in the next night, for a few seconds: nobody knows yet what he sees. */
	private void tomorrow() {
		hour(22.65);
		weather(1, 1);
		music(null, 0);
		vanish(-100, 890, -600);
		Vec3 from = new Vec3(-560, 900, -640), way = new Vec3(66, 0, 2);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		HeavyEntity liner = heavy(B2Registry.LINER, from, way), nemo = heavy(B2Registry.NEMO, from.add(6, -52, 30), way);
		WingmanEntity left = wingman(null, from.add(-20, -4, -70), yaw), right = wingman(Who.MAREK, from.add(-26, 3, 70), yaw);
		game(() -> {
			liner.auto().wheels(false);
			nemo.auto().wheels(false);
			nemo.auto().limits(20, 150, 90);
			liner.auto().fly(2, List.of(from.add(way.scale(60))), 66);
			nemo.auto().beside(liner, new Vec3(30, -52, 24));
			for (WingmanEntity w : List.of(left, right)) {
				w.auto().wheels(false);
				w.auto().put(w.position(), way);
				w.auto().beside(liner, new Vec3(w == left ? -70 : 70, 3, 26));
			}
		});
		PersonEntity friend = pilot(Who.MAREK, right);
		SetEntity tower = room(SetEntity.Kind.RADAR, liner, new Vec3(0, -130, 0), yaw);
		PersonEntity vera = aboard(Who.VERA, tower, 0, -0.18, 0.10, 0, Gesture.SIT);
		game(() -> {
			tower.state(2);
			vera.turnHead(0, 17);
		});
		mood(vera, Mood.FOCUS);
		mood(friend, Mood.FEAR);
		tone("cold");
		pause(1.4);
		sound("static", 0.5, 1);
		pause(0.9);
		say("night.vera3", 4);
		for (int i = 0; i < 3; i++) {
			sound("click", 0.8, 1);
			pause(0.34);
		}
		// three aircraft between the clouds
		film(Shot.of(5).steady().on(liner, Shot.FACING).watch(liner, Shot.FACING).key(34, -9, 96, -6, 2, -14, 46).key(20, -7, 78, -6, 2, -14, 43).hand(0.6));
		light(0.15);
		sound("hit_low", 0.8, 1);
		pause(0.5);
		bolt(new Vec3(-500, 63, -1400));
		pause(1.5);
		film(Shot.of(6).steady().on(tower, Shot.BODY).watch(tower, Shot.BODY).sharp(vera).key(-0.46, 1.44, -1.34, 0, 1.34, 0.05, 37).key(-0.38, 1.43, -1.22, 0, 1.35, 0.05, 34));
		shown(vera);
		tell("night.vera4");
		pause(2.0);
		game(() -> {
			tower.state(3);
			vera.mood(Mood.FEAR);
		});
		sound("ping", 1, 0.7);
		pause(1.5);
		shown(friend);
		tell("night.marek5");
		film(Shot.of(3).steady().on(right, Shot.BODY).watch(right, Shot.BODY).sharp(friend).key(0.56, 4.22, -6.62, 0.02, 3.98, -5.4, 50).key(0.48, 4.20, -6.50, 0.02, 3.98, -5.4, 47).hand(1.4));
		pause(0.9);
		bolt(new Vec3(300, 63, -1500));
		pause(0.75);
		film(Shot.of(2).on(nemo, Shot.FACING).watch(nemo, Shot.FACING).key(15, 7, 21, -2, 4, -4, 52).key(11, 5, 15, -2, 4, -4, 48).hand(1.2));
		bolt(new Vec3(-300, 63, 500));
		pause(1.0);
		hush();
		ink();
		sound("hit_low", 1, 0.8);
		black();
		shown(null);
		empty();
		pause(0.9);
		title("third", 5.5);
		sound("ping", 0.7, 0.7);
		pause(1.2);
		sound("heart", 0.6, 1);
		pause(4.4);
	}

	/** Low over the water, then up: the isles in the first light, and the town that wakes up. */
	private void strait() {
		hour(5.55);
		weather(0, 0);
		music("morning", 4);
		vanish(-100, 110, -600);
		tone("dawn");
		open(Shot.of(15).steady().key(-700, 70, -820, 1300, 92, 60, 48).key(-120, 74, -600, 1500, 96, 20, 48).key(420, 104, -420, 1700, 84, 0, 50));
		hour(5.55, 6.5, 40);
		light(3);
		ahead(Port.X + 20, Port.Z + 22);
		pause(2.6);
		say("dawn.1", 12);
		say("dawn.2");
		dark(0.7);
		// the camera stays near to what it shows: with a short render distance nothing else would be there
		vanish(Port.X + 20, 100, Port.Z + 22);
		open(Shot.of(11).key(Port.X + 96, 80, Port.Z + 110, Port.X - 40, 84, Port.Z - 13, 48).key(Port.X + 6, 100, Port.Z + 100, Port.X - 50, 84, Port.Z - 28, 46));
		light(0.8);
		sound("gulls", new Vec3(Port.X + 70, 84, Port.Z + 90), 3, 1);
		ahead(-4500, -2110);
		pause(0.8);
		say("dawn.3");
		say("dawn.4");
		pause(0.6);
		dark(0.7);
	}

	/** The people of the base on their way to another day, and the one of whom all this tells. */
	private void base() {
		hour(6.6);
		vanish(-4466, 88, -2116);
		tone("dawn");
		PersonEntity vera = person(Who.VERA, -4470.5, F + 27, -2089.2, -90), late = person(Who.MAREK, -4440, F, -2092, 120), holt = person(Who.HOLT, -4463.4, F, -2112, 130), guard = person(Who.GUARD, -4449.3, F, -2123.6, -40);
		stage();
		// Vera at the glass of the tower, with the first sun in her face
		vera.stay(Gesture.HOLD_UP);
		game(() -> {
			vera.hold(new ItemStack(Items.FLOWER_POT));
			vera.look(new Vec3(-4300, F + 24, -2060));
		});
		mood(vera, Mood.TIRED);
		open(Shot.of(4.5).rest().key(-4468.3, F + 28.62, -2087.9, -4470.5, F + 28.42, -2089.2, 36).key(-4468.45, F + 28.6, -2088.1, -4470.5, F + 28.44, -2089.2, 32).sharp(vera));
		light(0.8);
		tell("dawn.5");
		pause(1.6);
		mood(vera, Mood.TENDER);
		pause(1.6);
		// Marek is late, and has his breakfast with him
		game(() -> {
			late.hold(new ItemStack(Items.BREAD));
			late.stay(Gesture.EAT_RUNNING);
		});
		send(late, PersonEntity.RUN, new Vec3(-4452, F, -2099), new Vec3(-4459.6, F, -2108.4), new Vec3(-4470, F, -2128));
		holt.stay(Gesture.BEHIND);
		film(Shot.of(4).steady().on(late, Shot.PLACE).watch(late, Shot.PLACE).key(-3.3, 0.85, -1.6, 0, 1.3, 0, 44).key(-2.9, 0.95, -2.3, 0, 1.32, 0, 44).sharp(late).hand(1.2));
		pause(2.3);
		look(holt, late);
		film(Shot.of(2.8).steady().key(-4466.4, F + 1.5, -2113.9, -4463.4, F + 1.52, -2112, 30).key(-4466.1, F + 1.5, -2113.7, -4463.4, F + 1.54, -2112, 28).sharp(holt));
		pause(0.7);
		holt.act(Gesture.WATCH);
		pause(1.4);
		// and the one who has come back from his leave
		PersonEntity me = self(new Vec3(-4430.4, F, -2106.4), 135);
		me.stay(Gesture.HELMET);
		send(me, WALK, new Vec3(-4441.5, F, -2117.4), new Vec3(-4447.4, F, -2122));
		film(Shot.of(7).steady().on(me, Shot.FACING).watch(me, Shot.FACING).key(0.55, 0.62, 2.9, -0.15, 1.35, -2, 52).key(0.35, 1.35, 3.0, -0.1, 1.5, -2, 48).hand(1).soft(0.7));
		title("peace", 5.5);
		say("dawn.6");
		until(5, () -> me.distanceTo(guard) < 6.5);
		look(guard, me);
		guard.act(Gesture.SALUTE);
		mood(guard, Mood.GRIN);
		tell("dawn.guard1");
		film(Shot.of(5).steady().on(me, Shot.PLACE).watch(guard, Shot.PLACE).key(0.95, 1.80, -0.75, 0, 1.42, 0, 32).sharp(guard).hand(0.8));
		look(me, guard);
		pause(1.5);
		guard.act(Gesture.LIFT);
		guard.stay(Gesture.LIFT);
		pause(0.5);
		film(Shot.of(3).steady().key(-4449.9, F + 1.62, -2124.6, -4447.3, F + 1.5, -2121.6, 30).sharp(me).hand(0.6));
		mood(me, Mood.SMILE);
		me.act(Gesture.THUMB);
		until(2.4, this::quiet);
		game(() -> me.look((Entity) null));
		jump(me, new Vec3(-4445.5, F, -2130.6), new Vec3(-4436, F, -2128));
		send(me, WALK, new Vec3(-4440, F, -2129.6), new Vec3(HANGAR.x + 4.4, F, HANGAR.z + 11));
		film(Shot.of(6).steady().key(HANGAR.x + 11.6, F + 1.1, HANGAR.z + 9.6, HANGAR.x - 3, F + 1.5, HANGAR.z + 8.6, 38).key(HANGAR.x + 10.9, F + 1.25, HANGAR.z + 9.9, HANGAR.x + 2, F + 1.45, HANGAR.z + 9.8, 38).sharp(me));
		until(12, () -> !me.walking());
		game(() -> me.face(-112));
		pause(0.25);
		tone("warm");
		wake(me);
		remove(vera);
		remove(late);
		remove(holt);
	}

	/** Whoever works in the hangar in the morning, and the aircraft of the players. */
	private void stage() {
		park();
		PersonEntity yuna = person(Who.YUNA, HANGAR.x + 21.6, F, HANGAR.z + 3.1, 150), tech = person(Who.TECH, HANGAR.x + 28, F, HANGAR.z - 9, 90);
		yuna.stay(Gesture.WRENCH);
		tech.stay(Gesture.HOLD);
		air("dust");
	}

	private void hangar() {
		if (cold) {
			hour(6.6);
			weather(0, 0);
			music("morning", 3);
			place(new Vec3(HANGAR.x + 5, F, HANGAR.z + 11), -112, 2);
			stage();
			settle(8);
			light(1.2);
		}
		PersonEntity yuna = game(() -> find(Who.YUNA)), marek = person(Who.MAREK, HANGAR.x - 26, F, HANGAR.z + 7, -90);
		caption("hangar");
		pause(1.2);
		goal("yuna");
		hint("walk");
		beside(() -> {
			until(() -> far(yuna) < 8);
			look(yuna, lead());
		});
		meet(yuna);
		noHint();
		done();
		PersonEntity me = before(yuna, 1.75);
		talk(() -> morning(yuna, marek, me), yuna, me);
		yuna.look(lead());
		yuna.act(Gesture.POINT);
		tell("hangar.yuna5");
		goal("board");
		hint("board");
		JetEntity mine = plane();
		mark("jet", mine, "jet");
		until(this::aboard);
		noMark("jet");
		noHint();
		done();
		remove(marek);
		// whoever is quick still hears her out
		until(3.5, this::quiet);
		roll(yuna);
		air("");
		dark(0.9);
		empty();
	}

	/** The three of them in front of the aircraft. */
	private void morning(PersonEntity yuna, PersonEntity marek, PersonEntity me) {
		tone("warm");
		game(() -> {
			yuna.stay(Gesture.NONE);
			yuna.face(me.position());
			me.stay(Gesture.HELMET);
		});
		mood(me, Mood.SMILE);
		say("hangar.yuna1");
		yuna.act(Gesture.THUMB);
		say("hangar.yuna2");
		yuna.stay(Gesture.HIPS);
		say("hangar.yuna3");
		int promise = ask("hangar.a1", "hangar.a2", "hangar.a3");
		note("promise", promise + 1);
		if (promise == 0) {
			me.act(Gesture.NOD);
			pause(0.7);
			yuna.stay(Gesture.NONE);
			yuna.act(Gesture.NOD);
			say("hangar.yuna4a");
			remember(Who.YUNA, "promise", 1);
		} else if (promise == 1) {
			me.act(Gesture.SHRUG);
			pause(0.6);
			yuna.stay(Gesture.GASP);
			say("hangar.yuna4b");
			yuna.stay(Gesture.NONE);
		} else {
			pause(0.5);
			say("hangar.yuna4c");
		}
		// somebody comes in from the sun
		byHand(() -> {
			yuna.stay(Gesture.NONE);
			send(marek, WALK, HANGAR.add(-1, 0, 8), HANGAR.add(14, 0, 9));
			jump(marek, HANGAR.add(-7, 0, 8), HANGAR.add(14, 0, 9));
			send(marek, WALK, HANGAR.add(14, 0, 9));
			film(Shot.of(5).steady().key(HANGAR.x + 9.5, F + 0.55, HANGAR.z + 6.2, HANGAR.x - 7, F + 1.7, HANGAR.z + 8.2, 34).key(HANGAR.x + 8.8, F + 0.6, HANGAR.z + 6.6, HANGAR.x - 5, F + 1.6, HANGAR.z + 8.2, 34).sharp(marek));
			pause(0.9);
			marek.act(Gesture.WAVE);
			mood(marek, Mood.GRIN);
			say("hangar.marek1");
		});
		Vec3 his = third(yuna, me, 58, 2.3);
		jump(marek, his, yuna.position());
		joins(marek);
		look(marek, me);
		look(yuna, marek);
		look(me, marek);
		yuna.act(Gesture.LAUGH);
		mood(yuna, Mood.SMILE);
		marek.stay(Gesture.CROSSED);
		say("hangar.marek2");
		marek.stay(Gesture.NONE);
		say("hangar.marek3");
		boolean all = ask("hangar.b1", "hangar.b2") == 0;
		note("full", all ? 1 : 0);
		me.act(all ? Gesture.NOD : Gesture.SHRUG);
		marek.act(all ? Gesture.CLAP : Gesture.SHRUG);
		say(all ? "hangar.marek4a" : "hangar.marek4b");
		byHand(() -> {
			game(() -> marek.act(Gesture.PAT));
			game(() -> marek.aim(me, 1.36, 0.30));
			film(Shot.of(3).steady().on(me, Shot.FACING).watch(me, Shot.FACING).sharp(me).key(-0.9, 1.62, -1.9, 0.15, 1.42, 0, 42).key(-0.8, 1.62, -1.8, 0.15, 1.42, 0, 41));
			pause(1.1);
			marek.noAim();
			tell("hangar.marek5");
			game(() -> marek.look((Entity) null));
			send(marek, PersonEntity.RUN, HANGAR.add(12, 0, 10), HANGAR.add(-4, 0, 9), HANGAR.add(-26, 0, 20));
			pause(0.5);
			film(Shot.of(5).steady().key(HANGAR.x + 24.5, F + 1.15, HANGAR.z + 6.4, HANGAR.x + 2, F + 1.3, HANGAR.z + 8.6, 42).key(HANGAR.x + 24.1, F + 1.25, HANGAR.z + 6.6, HANGAR.x - 4, F + 1.3, HANGAR.z + 9, 40).sharp(marek).soft(0.6));
			silence();
			pause(0.5);
		});
		look(yuna, me);
		look(me, yuna);
		wake(me);
	}

	/** The engines start, and the aircraft rolls out into the sun. */
	private void roll(PersonEntity yuna) {
		scene(() -> {
			JetEntity mine = plane();
			if (mine == null) return;
			Vec3 at = game(() -> mine.position());
			tone("warm");
			aside(at);
			game(() -> mine.discard());
			WingmanEntity jet = wingman(Who.YOU, at, 90);
			PersonEntity me = pilot(Who.YOU, jet);
			mood(me, Mood.FOCUS);
			jump(yuna, HANGAR.add(4.5, 0, 6.5), at);
			game(() -> yuna.look((Entity) jet));
			yuna.stay(Gesture.NONE);
			film(Shot.of(3).on(jet, Shot.BODY).watch(jet, Shot.BODY).sharp(me).key(0.9, 4.5, -7.7, 0, 3.95, -5.4, 36).key(0.72, 4.4, -7.3, 0, 3.98, -5.4, 32));
			sound("switch", 0.8, 1);
			pause(0.5);
			sound("switch", 0.8, 1.1);
			pause(1.3);
			yuna.act(Gesture.LIFT);
			yuna.stay(Gesture.LIFT);
			film(Shot.of(3).steady().key(HANGAR.x - 2.6, F + 0.8, HANGAR.z + 8.9, HANGAR.x + 10, F + 2.2, HANGAR.z + 1.5, 44).key(HANGAR.x - 2.9, F + 0.9, HANGAR.z + 8.7, HANGAR.x + 10, F + 2.2, HANGAR.z + 1.4, 42).sharp(yuna).soft(0.6));
			game(() -> jet.auto().fly(1.4, List.of(HANGAR.add(-8, 0, 0), HANGAR.add(-40, 0, 2), HANGAR.add(-70, 0, 20)), 3.5, 8.5, 11));
			pause(2.2);
			yuna.stay(Gesture.BECKON);
			yuna.act(Gesture.BECKON);
			pause(1.4);
			// out into the morning
			film(Shot.of(6).steady().key(HANGAR.x - 33, F + 1.0, HANGAR.z - 9.5, HANGAR.x - 4, F + 3, HANGAR.z + 0.5, 34).key(HANGAR.x - 32, F + 1.4, HANGAR.z - 9, HANGAR.x - 12, F + 3, HANGAR.z + 0.5, 38).sharp(jet).hand(0.5));
			yuna.act(Gesture.SALUTE);
			pause(4.2);
			dark(0.9);
		});
	}

	// ---- into the air ------------------------------------------------------------------------------------------------------------------------

	/** Marek flies beside the player, on his left. */
	private void escort(double right, double up, double back) {
		game(() -> {
			B2Entity a = plane();
			if (a != null) marek.auto().beside(a, new Vec3(right, up, back));
			marek.auto().wheels(false);
		});
	}

	/** Whether the first player has him in front of his eyes. */
	private boolean seen(Entity e) {
		B2Entity a = plane();
		if (a == null) return true;
		Vec3 to = e.position().subtract(a.position()), nose = a.toWorld(0, 0, -1).subtract(a.toWorld(0, 0, 0));
		return to.length() < 130 && to.normalize().dot(nose) > 0.78;
	}

	/** Puts Marek into the air near the player when the lesson begins in the middle. */
	private void airborne(Vec3 at, float yaw, double speed) {
		hour(8.4);
		weather(0, 0);
		music("flight", 4);
		launch(at, yaw, speed);
		double r = Math.toRadians(yaw);
		Vec3 way = new Vec3(-Math.sin(r), 0, Math.cos(r)), left = new Vec3(way.z, 0, -way.x);
		marek = wingman(Who.MAREK, at.add(left.scale(44)), yaw);
		game(() -> {
			marek.auto().wheels(false);
			marek.auto().put(at.add(left.scale(44)).subtract(way.scale(12)), way.scale(speed));
			marek.auto().beside(plane(), new Vec3(-44, 2, 12));
		});
		settle(6);
		light(1);
	}

	private void start() {
		hour(7.6);
		weather(0, 0);
		music("flight", 6);
		seat(runway(66, 0, 0), 0, 0.01);
		marek = wingman(Who.MAREK, runway(118, -6.5, 0), 0);
		scene(() -> {
			tone("dawn");
			PersonEntity friend = pilot(Who.MAREK, marek), me = pilot(Who.YOU, plane());
			mood(friend, Mood.GRIN);
			mood(me, Mood.FOCUS);
			open(Shot.of(5).steady().key(runway(212, -1.5, 1.1), runway(70, -3, 3.2), 17).key(runway(209, -0.5, 1.3), runway(70, -3, 3.2), 16).sharp(marek).soft(0.5).hand(0.5));
			light(1);
			caption("runway");
			pause(1.6);
			tell("start.vera1");
			pause(2.2);
			game(() -> friend.turnHead(52, 2));
			film(Shot.of(3).steady().on(marek, Shot.BODY).watch(marek, Shot.BODY).sharp(friend).key(1.15, 4.35, -6.9, 0, 3.95, -5.4, 36).key(1.02, 4.32, -6.7, 0, 3.97, -5.4, 34));
			pause(0.5);
			friend.act(Gesture.THUMB);
			pause(1.5);
			game(() -> me.look(friend));
			film(Shot.of(3).steady().on(plane(), Shot.BODY).watch(plane(), Shot.BODY).sharp(me).key(-0.72, 4.25, -6.9, 0.03, 3.96, -5.4, 38).key(-0.64, 4.22, -6.75, 0.03, 3.98, -5.4, 35));
			pause(0.7);
			me.act(Gesture.NOD);
			pause(1.1);
			remove(friend);
			remove(me);
		});
		friendly();
		until(2, this::quiet);
		sound("click", 0.7, 1);
		pause(0.35);
		sound("click", 0.7, 1);
		pause(0.6);
		say("start.vera2");
		tell("start.marek1");
		pause(1.6);
		game(() -> marek.auto().fly(12.5, List.of(runway(260, -6.5, 0), runway(330, -7, 3), runway(430, -10, 24), runway(620, -24, 82), runway(900, -40, 150), runway(1400, -60, 210)), 60, 60, 62, 66, 70, 72));
		beside(() -> {
			until(() -> marek.getY() > F + 14);
			game(() -> marek.auto().wheels(false));
		});
		pause(2.4);
		tell("start.marek2");
		goal("takeoff");
		hint("throttle");
		if (!until(16, () -> speed() > 60)) {
			tell("start.marek6");
			until(() -> speed() > 60);
		}
		hint("straight");
		until(() -> speed() > 138 || flying());
		if (!flying()) {
			tell("start.marek3");
			hint("rotate");
		}
		until(() -> flying() && height() > 34);
		done();
		tell("start.marek4");
		hint("gear_up");
		until(() -> !plane().has(B2Entity.GEAR));
		noHint();
		silence();
		say("start.marek5");
		tell("start.vera3");
		escort(-46, 4, 10);
	}

	/** What happens when somebody shoots at his friend. */
	private void friendly() {
		beside(() -> {
			int n = 0;
			while (true) {
				until(() -> done("friend") > 0);
				forget("friend");
				if (!quiet()) hush();
				say(n++ % 2 == 0 ? "range.friend1" : "range.friend2");
				pause(5);
				forget("friend");
			}
		});
	}

	/** Nobody is lost on the first day: who flies too far away is called back, and then brought back. */
	private void fence(double x, double z, double radius) {
		beside(() -> {
			while (true) {
				until(() -> far(x, z) > radius);
				tell("steer.marek6");
				if (!until(25, () -> far(x, z) < radius)) {
					game(() -> fail("lost"));
					until(() -> false);
				}
			}
		});
	}

	private void steer() {
		if (cold) airborne(START, 0, 62);
		friendly();
		fence(-3600, -800, 3600);
		tell("steer.marek1");
		goal("rings");
		hint("steer");
		Rings rings = rings(30, COURSE);
		pause(5);
		tell("steer.marek2");
		until(() -> rings.passed() >= 2);
		noHint();
		until(() -> rings.passed() >= 3);
		tell("steer.marek3");
		hint("speed");
		until(() -> rings.passed() >= 5);
		noHint();
		until(rings::done);
		done();
		noRings();
		say("steer.marek4");
	}

	// ---- figures ------------------------------------------------------------------------------------------------------------------------------------

	private void tricks() {
		if (cold) airborne(COURSE.getLast(), 60, 74);
		friendly();
		fence(-2600, -300, 4200);
		// where the player can see him without turning his head
		escort(-36, 5, -60);
		say("tricks.marek1");
		// everybody needs some air below
		high(150);
		until(7, () -> seen(marek));
		game(() -> marek.auto().roll(1, 1.5));
		pause(1.7);
		forget("roll", "loop");
		tell("tricks.marek2");
		goal("roll");
		hint("roll");
		until(() -> done("roll") > 0);
		done();
		noHint();
		say("tricks.marek3");
		tell("tricks.marek4");
		high(170);
		forget("loop");
		goal("loop");
		hint("loop");
		until(() -> done("loop") > 0);
		done();
		noHint();
		say("tricks.marek5", 14);
		say("tricks.holt1", 10);
		say("tricks.marek6");
	}

	/** Waits until the player is so many blocks above the sea. */
	private void high(double least) {
		if (height() >= least) return;
		tell("tricks.marek7");
		hint("climb");
		until(() -> height() >= least);
		noHint();
	}

	private void signs() {
		if (cold) airborne(FAR, 60, 74);
		friendly();
		fence(-2600, -300, 4600);
		escort(-34, 4, -50);
		say("signs.marek1");
		forget("wings");
		goal("wings");
		hint("wings");
		until(() -> done("wings") > 0);
		done();
		noHint();
		until(5, () -> seen(marek));
		game(() -> marek.auto().rock());
		say("signs.marek2");
		if (is("full")) {
			// he flies straight on now, and the player has to come to him
			game(() -> {
				Vec3 v = marek.velocity().multiply(1, 0, 1).normalize(), at = marek.position();
				Vec3 on = at.add(v.scale(260)), centre = new Vec3(-2700, 380, -250), out = on.subtract(centre).multiply(1, 0, 1).normalize();
				double a = Math.atan2(out.z, out.x), side = v.x * -out.z + v.z * out.x > 0 ? 1 : -1;
				java.util.ArrayList<Vec3> round = new java.util.ArrayList<>();
				for (int i = 0; i <= 40; i++) round.add(new Vec3(centre.x + Math.cos(a + side * i * 0.2) * 1100, 380, centre.z + Math.sin(a + side * i * 0.2) * 820));
				marek.auto().fly(5, round, 66);
			});
			tell("signs.marek3");
			goal("beside");
			hint("beside");
			mark("marek", marek, "marek");
			int[] held = {0, 0};
			until(() -> {
				// he waits for somebody who finds it hard
				double near = 62 + Math.clamp((++held[1] - 700) / 20, 0, 70);
				held[0] = far(marek) < near ? held[0] + 1 : Math.max(0, held[0] - 2);
				return held[0] > 70;
			});
			tell("signs.marek4", "signs.marek5", "signs.holt1", "signs.marek6");
			int[] more = {0};
			until(() -> {
				more[0] = far(marek) < 90 ? more[0] + 1 : more[0];
				return more[0] > 120 && quiet();
			});
			noMark("marek");
			done();
			noHint();
		}
		// two marks, and only two
		WingmanEntity nora = wingman(Who.NORA, plane().position().add(0, 60, 0), 0);
		game(() -> {
			Vec3 v = plane().velocity().multiply(1, 0, 1).normalize(), right = new Vec3(-v.z, 0, v.x), at = plane().position().add(v.scale(150)).add(right.scale(620)).add(0, 70, 0);
			nora.auto().wheels(false);
			nora.auto().put(at, v.scale(76));
			nora.auto().fly(4, List.of(at.add(v.scale(900)).subtract(right.scale(160)), at.add(v.scale(2600)).add(right.scale(500))), 76);
		});
		escort(-60, 5, 18);
		pause(2);
		say("radar.vera1");
		hint("radar");
		int tries = 0;
		while (true) {
			int n = ask("radar.a1", "radar.a2", "radar.a3");
			if (n == 1) break;
			if (++tries > 3) break;
			say("radar.vera3");
		}
		noHint();
		say("radar.vera2");
		say("radar.nora1");
		say("radar.marek1");
		game(() -> nora.auto().fly(5, List.of(nora.position().add(nora.velocity().scale(9)), new Vec3(-4600, 420, -2600), new Vec3(-7000, 460, -3600)), 88));
	}

	// ---- the range ----------------------------------------------------------------------------------------------------------------------------------

	private WingmanEntity drone(double ahead, double side, double up, double pace) {
		WingmanEntity d = wingman(null, plane().position(), 0);
		game(() -> {
			Vec3 v = plane().velocity().multiply(1, 0, 1).normalize(), right = new Vec3(-v.z, 0, v.x), at = plane().position().add(v.scale(ahead)).add(right.scale(side)).add(0, up, 0);
			at = new Vec3(at.x, Math.max(at.y, 220), at.z);
			d.target(true);
			d.auto().wheels(false);
			d.auto().put(at, v.scale(pace));
			// a wide circle over the water
			Vec3 on = at.add(v.scale(420)), centre = new Vec3(-3400, 0, -250), out = on.subtract(centre).multiply(1, 0, 1);
			double a = Math.atan2(out.z, out.x), turn = v.x * -out.z + v.z * out.x > 0 ? 1 : -1;
			java.util.ArrayList<Vec3> round = new java.util.ArrayList<>();
			round.add(on);
			for (int i = 1; i <= 60; i++) round.add(new Vec3(centre.x + Math.cos(a + turn * i * 0.16) * 1500, at.y, centre.z + Math.sin(a + turn * i * 0.16) * 900));
			d.auto().fly(4, round, pace);
		});
		return d;
	}

	/** The stores are filled up when nothing is left: this is a lesson. */
	private void plenty() {
		beside(() -> {
			while (true) {
				until(() -> aboard() && (plane().rounds() == 0 || plane().rockets() == 0 || plane().bombs() == 0));
				pause(6);
				if (!aboard()) continue;
				tell("range.marek11");
				game(() -> plane().fill());
				pause(4);
			}
		});
	}

	/** What the lessons with weapons have in common. */
	private void armed() {
		friendly();
		fence(-3500, -500, 5200);
		plenty();
		game(() -> plane().fill());
		escort(-90, 24, 60);
	}

	private void range() {
		if (cold) airborne(FAR, 80, 74);
		armed();
		tell("range.marek1", "range.marek2");
		WingmanEntity first = drone(520, 60, 10, 54);
		mark("drone", first, "drone");
		goal("cannon");
		hint("cannon");
		// a few hits, and later on a single one is enough
		if (!until(75, () -> first.hull() < 78 || first.wrecked() || first.isRemoved())) until(() -> first.hull() < 99 || first.wrecked() || first.isRemoved());
		tell("range.marek3");
		until(9, () -> first.wrecked() || first.isRemoved());
		if (!first.wrecked()) game(first::doom);
		noMark("drone");
		done();
		noHint();
		pause(2);
		tell("range.marek4");
		WingmanEntity second = drone(950, -120, 40, 62);
		mark("drone", second, "drone");
		goal("rocket");
		hint("lock");
		until(() -> done("lock") > 0 || second.wrecked() || second.isRemoved());
		hint("rocket");
		until(() -> second.wrecked() || second.isRemoved() || second.hull() < 60);
		if (!second.wrecked()) game(second::doom);
		noMark("drone");
		done();
		noHint();
		say("range.marek5", 2);
		say("range.yuna1");
	}

	private void barge() {
		if (cold) airborne(BARGE, 78, 70);
		armed();
		tell("range.marek6");
		mark("barge", Range.BARGE.add(0, 4, 0), "barge");
		goal("bombs");
		hint("bombs");
		forget("bomb");
		int[] seen = {game(() -> blasts().size())};
		boolean[] hit = {false};
		// it is a lesson: whoever misses again and again does not have to hit as well as somebody at his first try
		for (double near = 24; !hit[0]; near = Math.min(90, near + 9)) {
			double enough = near;
			until(() -> blasts().size() > seen[0]);
			// all bombs of one run count as one try
			pause(1.2);
			game(() -> {
				for (Vec3 at : blasts().subList(seen[0], blasts().size())) if (at.distanceTo(Range.BARGE) < enough) hit[0] = true;
				seen[0] = blasts().size();
			});
			if (!hit[0]) tell("range.marek8");
		}
		noMark("barge");
		done();
		noHint();
		say("range.marek7");
	}

	private void decoys() {
		if (cold) airborne(FAR, 80, 74);
		armed();
		say("range.vera1");
		goal("decoys");
		hint("decoys");
		for (int i = 0; i < 4; i++) {
			tell("range.vera2");
			pause(0.6);
			forget("decoys");
			RocketEntity r = lesson();
			until(16, r::isRemoved);
			if (!r.found()) break;
			say("range.marek10");
			game(() -> plane().fill());
			pause(1.5);
		}
		done();
		noHint();
		say("range.marek9");
	}

	// ---- down again -----------------------------------------------------------------------------------------------------------------------------------

	private void landing() {
		if (cold) airborne(SEA, 180, 66);
		friendly();
		tell("land.vera1");
		goal("land");
		hint("home");
		escort(-120, 40, 90);
		mark("runway", new Vec3(-4599.5, F + 2, -1984), "runway");
		Rings rings = rings(24, GLIDE);
		until(() -> far(-4600, 180) < 900 || rings.passed() > 0);
		tell("land.marek1", "land.marek2");
		hint("approach");
		beside(() -> {
			until(() -> rings.passed() >= 3);
			if (plane() != null && !plane().has(B2Entity.GEAR)) tell("land.marek5");
			else if (speed() > 235) tell("land.marek4");
		});
		until(() -> rings.passed() >= 4 || aboard() && !flying());
		tell("land.marek3");
		hint("flare");
		// down, and slow enough; somebody who flies past goes round
		while (true) {
			until(() -> aboard() && !flying() && speed() < 230 || aboard() && flying() && plane().getZ() < -2380 && height() > 40);
			if (!flying()) break;
			tell("land.vera3");
			rings(24, GLIDE);
			hint("home");
			until(() -> far(-4600, -1370) > 1500 || !flying());
			hint("approach");
		}
		boolean soft = plane().hull() > 97;
		hint("brake");
		noRings();
		tell(soft ? "land.vera2" : "land.yuna1");
		if (soft) tell("land.marek6");
		until(() -> speed() < 9);
		sigh("relief");
		noMark("runway");
		noHint();
		done();
		note("soft", soft ? 1 : 0);
		silence();
		pause(0.5);
		down();
		empty();
	}

	/** Back on the ground: somebody is glad, and somebody looks for scratches. */
	private void down() {
		scene(() -> {
			boolean soft = is("soft");
			dark(0.8);
			hour(11.5);
			tone("warm");
			Vec3 at = new Vec3(-4478, F, -2136);
			aside(at);
			game(() -> {
				JetEntity a = plane();
				if (a != null) a.discard();
			});
			remove(marek);
			WingmanEntity jet = wingman(Who.YOU, at, 90), other = wingman(Who.MAREK, at.add(-4, 0, 22), 90);
			game(() -> {
				jet.open(true);
				other.open(true);
			});
			PersonEntity me = self(at.add(-7.2, 0, -3.2), 60), friend = person(Who.MAREK, at.x - 16, F, at.z + 8, -130), yuna = person(Who.YUNA, at.x - 3.0, F, at.z + 1.9, 10);
			me.stay(Gesture.HELMET);
			yuna.stay(Gesture.KNEEL);
			game(() -> yuna.look(at.add(-2.6, 0.4, 4)));
			mood(me, Mood.TIRED);
			open(Shot.of(5).steady().key(at.x - 12.6, F + 0.7, at.z - 6.4, at.x - 5, F + 2.1, at.z + 0.6, 46).key(at.x - 12.0, F + 1.2, at.z - 6.0, at.x - 6, F + 1.9, at.z + 0.2, 44).sharp(me).soft(0.5));
			light(0.8);
			pause(0.6);
			mood(friend, Mood.LAUGH);
			send(friend, PersonEntity.RUN, me.position().add(-1.25, 0, 0.9));
			pause(1.1);
			look(me, friend);
			mood(me, Mood.SMILE);
			until(4, () -> !friend.walking());
			game(() -> {
				friend.look(me);
				friend.face(me.position());
				friend.stay(Gesture.HUG);
				me.face(friend.position());
			});
			film(Shot.of(4).steady().key(at.x - 9.6, F + 1.66, at.z - 5.0, at.x - 7.8, F + 1.48, at.z - 2.7, 36).key(at.x - 9.3, F + 1.66, at.z - 5.1, at.x - 7.8, F + 1.48, at.z - 2.7, 33).sharp(friend));
			pause(1.5);
			friend.stay(Gesture.NONE);
			friend.act(Gesture.LAUGH);
			pause(0.9);
			// and the one who has to repair everything
			yuna.stay(Gesture.NONE);
			look(yuna, me);
			mood(yuna, soft ? Mood.SMILE : Mood.ANGRY);
			yuna.stay(soft ? Gesture.THUMB : Gesture.HIPS);
			if (soft) yuna.act(Gesture.THUMB);
			film(Shot.of(3).steady().key(at.x - 5.4, F + 1.5, at.z + 1.2, at.x - 3.0, F + 1.45, at.z + 1.9, 34).key(at.x - 5.2, F + 1.5, at.z + 1.25, at.x - 3.0, F + 1.47, at.z + 1.9, 31).sharp(yuna));
			pause(1.9);
			dark(0.9);
		});
	}

	// ---- the evening -------------------------------------------------------------------------------------------------------------------------------------

	private void evening() {
		canteen();
	}

	private void ida() {
		sister();
	}
}
