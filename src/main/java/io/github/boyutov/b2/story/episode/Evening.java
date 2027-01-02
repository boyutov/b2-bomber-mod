package io.github.boyutov.b2.story.episode;

import static io.github.boyutov.b2.entity.PersonEntity.STROLL;
import static io.github.boyutov.b2.entity.PersonEntity.WALK;
import static io.github.boyutov.b2.story.land.Skala.F;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import io.github.boyutov.b2.story.Shot;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The canteen in the evening, with everybody in it. */
abstract class Evening extends Air {
	/** The north-western corner of the canteen. */
	private static final double X = -4456, Z = -2068;
	/** The flat roof on which two children once stood. */
	private static final double RX = -4372, RY = F + 9, RZ = -2079;
	private static final ItemStack CUP = new ItemStack(Items.FLOWER_POT);

	Evening(Story story, String id) {
		super(story, id);
	}

	/** A place in the canteen. */
	private static Vec3 in(double x, double z) {
		return new Vec3(X + x, F, Z + z);
	}

	private static Vec3 in(double x, double y, double z) {
		return new Vec3(X + x, F + y, Z + z);
	}

	/** Somebody sits on a chair. @param z of the block, @param north he looks to the north */
	private PersonEntity seat(Who who, int x, int z, boolean north, Gesture how) {
		return seat(person(who, X + x + 0.5, F, Z + z + 0.5, 0), x, z, north, how);
	}

	private PersonEntity seat(PersonEntity p, int x, int z, boolean north, Gesture how) {
		game(() -> p.sit(new Vec3(X + x + 0.5, F + 0.5, Z + z + (north ? 0.36 : 0.64)), north ? 180 : 0, how));
		return p;
	}

	private PersonEntity on(Who who) {
		return game(() -> find(who));
	}

	private void everybody() {
		PersonEntity marek = seat(Who.MAREK, 16, 6, true, Gesture.SIT_BACK), vera = seat(Who.VERA, 7, 17, false, Gesture.LEAN_TABLE), yuna = seat(Who.YUNA, 13, 10, false, Gesture.CARDS), oskar = seat(Who.OSKAR, 15, 13, true, Gesture.CARDS);
		PersonEntity nora = seat(Who.NORA, 21, 13, false, Gesture.SIT_BACK), tech = seat(Who.TECH, 23, 16, true, Gesture.EAT);
		PersonEntity holt = person(Who.HOLT, X + 2.2, F, Z + 9.4, 90), cook = person(Who.COOK, X + 23.45, F, Z + 6.4, 90), guard = person(Who.GUARD, X + 20.9, F, Z + 7.5, -90);
		game(() -> {
			marek.look(in(15.5, 2.4, 1));
			yuna.look(oskar);
			oskar.look(yuna);
			nora.look(tech);
			tech.look(nora);
			guard.look(cook);
			cook.look(guard);
			guard.stay(Gesture.HOLD_UP);
			cook.stay(Gesture.HIPS);
			holt.stay(Gesture.BEHIND);
			vera.look(in(-40, 2, 20));
			yuna.mood(Mood.SLY);
			oskar.mood(Mood.FOCUS);
			cook.mood(Mood.SMILE);
			guard.mood(Mood.TENDER);
			vera.mood(Mood.TENDER);
			nora.mood(Mood.SMILE);
		});
	}

	/** The day goes by over the runway, and then there is light behind the glass. */
	void canteen() {
		weather(0, 0);
		music("evening", 4);
		screen("harbour");
		vanish(X - 12, F - 8, Z + 12);
		hour(16.9);
		everybody();
		scene(() -> {
			tone("warm");
			open(Shot.of(6).steady().key(X - 34, F + 2.2, Z + 42, X + 2, F + 5, Z + 12, 50).key(X - 30, F + 2.6, Z + 37, X + 2, F + 4.4, Z + 12, 47));
			hour(16.9, 18.85, 4.6);
			light(1.2);
			pause(4.7);
			// past the tables to the door through which he comes in
			hour(18.12);
			tone("lamp");
			PersonEntity me = self(in(9.9, -1.6), 0);
			send(me, WALK, in(9.9, 1.4), in(9.9, 2.6));
			film(Shot.of(8.5).steady().key(X + 26.6, F + 1.9, Z + 17.8, X + 19, F + 1.2, Z + 13.5, 46).key(X + 19.6, F + 1.75, Z + 15.9, X + 13.6, F + 1.25, Z + 10.4, 46).key(X + 12.2, F + 1.75, Z + 8.9, X + 9.6, F + 1.5, Z + 2.2, 44).sharp(me).soft(0.5));
			caption("canteen");
			tell("canteen.news1");
			pause(6.4);
			look(on(Who.COOK), me);
			say("canteen.cook1");
			wake(me);
		});
		goal("talk", 0, 5);
		talks();
		done();
		pause(0.6);
		toast();
	}

	// ---- with each of them --------------------------------------------------------------------------------------------------------------

	private void talks() {
		String[] ids = {"marek", "vera", "yuna", "holt", "guard"};
		Who[] all = {Who.MAREK, Who.VERA, Who.YUNA, Who.HOLT, Who.GUARD};
		boolean[] been = new boolean[5];
		for (int i = 0; i < ids.length; i++) spot(ids[i], on(all[i]), "talk");
		beside(() -> {
			pause(14);
			while (!quiet()) pause(1);
			tell("canteen.news2");
		});
		for (int met = 0; met < 5; ) {
			until(() -> used("marek") || used("vera") || used("yuna") || used("holt") || used("guard"));
			int who = used("marek") ? 0 : used("vera") ? 1 : used("yuna") ? 2 : used("holt") ? 3 : 4;
			for (String s : ids) noSpot(s);
			hush();
			been[who] = true;
			aside(in(10, 8));
			switch (who) {
				case 0 -> withMarek();
				case 1 -> withVera();
				case 2 -> atCards();
				case 3 -> withHolt();
				default -> atCounter();
			}
			met++;
			forget("spot:" + ids[who]);
			for (int i = 0; i < ids.length; i++) if (!been[i]) spot(ids[i], on(all[i]), "talk");
			goal("talk", met, 5);
		}
		for (String s : ids) noSpot(s);
	}

	/** Two friends on a sofa. */
	private void withMarek() {
		PersonEntity marek = on(Who.MAREK), me = seat(self(in(14.5, 6.5), 180), 14, 6, true, Gesture.SIT);
		talk(() -> {
			tone("lamp");
			mood(me, Mood.SMILE);
			film(Shot.of(5).steady().key(X + 15.6, F + 1.15, Z + 2.7, X + 15.5, F + 1.28, Z + 6.5, 40).key(X + 15.5, F + 1.2, Z + 3.1, X + 15.5, F + 1.30, Z + 6.5, 38).soft(0.8));
			look(marek, me);
			byHand(() -> say("canteen.marek1"));
			marek.act(Gesture.LAUGH);
			breathe("fx.marek.laugh", 0.8);
			say("canteen.marek2");
			look(me, marek);
			pause(0.5);
			look(marek, in(15.5, 2.4, 1));
			look(me, in(15.5, 2.4, 1));
			film(Shot.of(3).steady().key(X + 16.9, F + 1.72, Z + 8.9, X + 15.3, F + 1.45, Z + 2, 42).key(X + 16.5, F + 1.75, Z + 9.2, X + 15.3, F + 1.45, Z + 2, 42));
			pause(1.6);
			leave(in(14.5, 4.6), -30);
		}, marek, me);
	}

	private void withVera() {
		PersonEntity vera = on(Who.VERA), me = seat(self(in(7.5, 20.5), 180), 7, 20, true, Gesture.LEAN_TABLE);
		talk(() -> {
			tone("lamp");
			game(() -> vera.hold(CUP));
			mood(me, Mood.SMILE);
			say("canteen.vera1");
			say("canteen.vera2");
			say("canteen.vera3");
			if (ask("canteen.a1", "canteen.a2") == 0) say("canteen.vera4a");
			else {
				me.act(Gesture.NOD);
				say("canteen.vera4b");
			}
			pause(0.5);
			leave(in(9.2, 19.4), 60);
		}, vera, me);
		note("vera_tape", 1);
		look(vera, in(-40, 2, 20));
	}

	private void atCards() {
		PersonEntity yuna = on(Who.YUNA), oskar = on(Who.OSKAR), me = seat(self(in(13.5, 13.5), 180), 13, 13, true, Gesture.LEAN_TABLE);
		talk(() -> {
			tone("lamp");
			look(me, oskar);
			say("canteen.oskar1");
			mood(me, Mood.SMILE);
			say("canteen.yuna1");
			say("canteen.oskar2");
			look(me, yuna);
			say("canteen.yuna2");
			oskar.act(Gesture.NOD);
			pause(0.6);
			leave(in(12.2, 14.6), -150);
		}, oskar, yuna, me);
		look(oskar, yuna);
		look(yuna, oskar);
	}

	/** At the window: they both look at the runway, and only now and then at each other. */
	private void withHolt() {
		PersonEntity holt = on(Who.HOLT), me = self(in(2.1, 11.2), 90);
		talk(() -> {
			tone("lamp");
			me.stay(Gesture.BEHIND);
			look(me, in(-60, 1, 30));
			look(holt, in(-60, 1, 30));
			byHand(() -> {
				film(Shot.of(6).steady().key(X + 5.6, F + 1.75, Z + 10.5, X - 6, F + 1.4, Z + 10.2, 44).key(X + 5.0, F + 1.72, Z + 10.5, X - 6, F + 1.4, Z + 10.2, 43).sharp(holt));
				pause(1.2);
				tell("canteen.holt1");
				pause(3.1);
				film(Shot.of(6).steady().key(X - 1.9, F + 1.66, Z + 8.3, X + 2.2, F + 1.5, Z + 10.1, 36).key(X - 1.8, F + 1.66, Z + 8.7, X + 2.2, F + 1.5, Z + 10.1, 35).sharp(holt));
				silence();
			});
			say("canteen.holt2");
			me.act(Gesture.NOD);
			say("canteen.holt3");
			holt.act(Gesture.PAT);
			game(() -> holt.aim(me, 1.36, 0.28));
			pause(1.2);
			holt.noAim();
			leave(in(4.2, 11.0), 60);
		}, holt, me);
		game(() -> {
			holt.look((Entity) null);
			holt.face(90);
			holt.stay(Gesture.BEHIND);
		});
	}

	/** A ring, and a cake that is going to be baked. */
	private void atCounter() {
		PersonEntity guard = on(Who.GUARD), cook = on(Who.COOK), me = self(in(21.45, 5.5), -60);
		talk(() -> {
			tone("lamp");
			look(guard, me);
			look(me, guard);
			game(() -> {
				guard.hold(new ItemStack(Items.GOLD_NUGGET));
				guard.stay(Gesture.HOLD_UP);
			});
			mood(guard, Mood.WORRY);
			say("canteen.guard1");
			guard.stay(Gesture.NONE);
			say("canteen.cook2");
			mood(me, Mood.SMILE);
			look(me, guard);
			int[] said = {0};
			byHand(() -> {
				game(() -> me.face(guard.position()));
				film(Shot.of(12).steady().key(X + 20.55, F + 1.62, Z + 6.95, me.getX(), F + 1.52, me.getZ(), 38).key(X + 20.62, F + 1.61, Z + 6.80, me.getX(), F + 1.53, me.getZ(), 34).sharp(me));
				said[0] = ask("canteen.g1", "canteen.g2");
			});
			int n = said[0];
			me.act(n == 0 ? Gesture.THUMB : Gesture.NOD);
			mood(guard, Mood.GRIN);
			if (n == 0) guard.act(Gesture.LIFT);
			say(n == 0 ? "canteen.guard2a" : "canteen.guard2b");
			look(cook, me);
			say("canteen.cook3");
			byHand(() -> {
				film(Shot.of(4).steady().key(X + 22.5, F + 1.62, Z + 3.5, X + 22.5, F + 1.22, Z + 5.9, 44).key(X + 22.5, F + 1.58, Z + 3.75, X + 22.5, F + 1.24, Z + 5.9, 42).sharp(cook).soft(0.5));
				give(cook, me, new ItemStack(Items.PUMPKIN_PIE));
				pause(0.5);
			});
			mood(me, Mood.TENDER);
			pause(0.5);
			leave(in(18.8, 5.8), -70);
		}, guard, cook, me);
		note("pie", 1);
		game(() -> {
			guard.stay(Gesture.HOLD_UP);
			cook.stay(Gesture.HIPS);
			cook.look(guard);
			guard.look(cook);
			guard.mood(Mood.TENDER);
		});
	}

	// ---- all of them ----------------------------------------------------------------------------------------------------------------------

	/** Everybody raises a cup, and then there is a picture of all of them. */
	private void toast() {
		aside(in(10, 8));
		scene(() -> {
			tone("lamp");
			hour(18.2);
			PersonEntity me = self(in(8.9, 7.7), -60), holt = person(Who.HOLT, X + 11.6, F, Z + 8.6, 120), marek = person(Who.MAREK, X + 10.4, F, Z + 6.6, 210), vera = person(Who.VERA, X + 9.1, F, Z + 9.6, -70), yuna = person(Who.YUNA, X + 10.9, F, Z + 9.4 + 1.2, 160), oskar = person(Who.OSKAR, X + 13.0, F, Z + 9.0, 90), nora = person(Who.NORA, X + 12.6, F, Z + 7.2, 60), guard = person(Who.GUARD, X + 9.0, F, Z + 6.1, -40), cook = person(Who.COOK, X + 8.2, F, Z + 8.7, -80), tech = person(Who.TECH, X + 12.2, F, Z + 6.0, 40);
			PersonEntity[] all = {me, marek, vera, yuna, oskar, nora, guard, cook, tech};
			for (PersonEntity p : all) game(() -> {
				p.stay(Gesture.DRINK);
				p.hold(CUP);
				p.look(holt);
				p.face(holt.position());
				p.mood(Mood.SMILE);
			});
			game(() -> {
				holt.hold(CUP);
				holt.stay(Gesture.DRINK);
				holt.look(me);
				holt.face(me.position());
			});
			film(Shot.of(5).steady().key(X + 4.6, F + 2.6, Z + 7.5, X + 11.4, F + 1.35, Z + 8.3, 46).key(X + 5.7, F + 2.4, Z + 7.9, X + 11.4, F + 1.4, Z + 8.3, 44).sharp(holt).soft(0.7));
			light(0.4);
			pause(0.6);
			say("toast.holt1");
			film(Shot.of(3).steady().key(X + 9.3, F + 1.66, Z + 8.5, X + 10.4, F + 1.46, Z + 6.6, 34).sharp(marek));
			mood(marek, Mood.GRIN);
			marek.act(Gesture.LAUGH);
			say("toast.marek1", 4);
			film(Shot.of(9).steady().key(X + 9.5, F + 1.60, Z + 7.9, X + 11.6, F + 1.55, Z + 8.6, 34).key(X + 9.8, F + 1.60, Z + 8.0, X + 11.6, F + 1.56, Z + 8.6, 29).sharp(holt));
			mood(holt, Mood.TENDER);
			say("toast.holt2");
			holt.stay(Gesture.TOAST);
			say("toast.holt3", 4);
			for (PersonEntity p : all) p.stay(Gesture.TOAST);
			film(Shot.of(4).steady().key(X + 6.5, F + 1.75, Z + 8.2, X + 11.2, F + 1.75, Z + 8.1, 54).key(X + 7.3, F + 1.7, Z + 8.2, X + 11.2, F + 1.8, Z + 8.1, 52).sharp(holt).soft(0.5));
			tell("toast.all");
			pause(2.2);
			for (PersonEntity p : all) p.stay(Gesture.DRINK);
			holt.stay(Gesture.DRINK);
			picture(me, holt, marek, vera, yuna, oskar, nora, guard, cook, tech);
		});
		game(() -> {
			for (Who w : new Who[] {Who.GUARD, Who.COOK, Who.TECH, Who.NORA, Who.OSKAR, Who.YUNA, Who.VERA, Who.HOLT, Who.MAREK}) {
				PersonEntity p = find(w);
				if (p != null) p.hold(ItemStack.EMPTY);
			}
		});
	}

	/** In front of the windows, with the sun behind them; the second row stands on the bench. */
	private void picture(PersonEntity me, PersonEntity holt, PersonEntity marek, PersonEntity vera, PersonEntity yuna, PersonEntity oskar, PersonEntity nora, PersonEntity guard, PersonEntity cook, PersonEntity tech) {
		PersonEntity[] back = {tech, oskar, holt, nora}, front = {cook, vera, me, marek};
		double[] zb = {10.12, 10.98, 11.86, 12.7}, zf = {9.72, 10.58, 11.46, 12.3};
		game(() -> {
			for (int i = 0; i < back.length; i++) pose(back[i], in(1.52, zb[i]).add(0, 0.5, 0));
			yuna.hold(ItemStack.EMPTY);
			yuna.put(in(6.5, 13.6), 100);
			yuna.stay(Gesture.LEAN);
			yuna.look(in(7.0, 1.2, 11.4));
			holt.stay(Gesture.BEHIND);
			nora.stay(Gesture.CROSSED);
			yuna.mood(Mood.LAUGH);
		});
		// Yuna at the camera, which stands on the table; the sun is in her face
		film(Shot.of(4).steady().key(X + 4.75, F + 1.52, Z + 12.5, X + 6.5, F + 1.42, Z + 13.45, 36).key(X + 4.95, F + 1.52, Z + 12.6, X + 6.5, F + 1.44, Z + 13.45, 33).sharp(yuna));
		pause(0.4);
		look(yuna, holt);
		say("toast.yuna1", 2);
		look(yuna, in(7.0, 1.2, 11.4));
		// the two of them on the bench, before the others stand in front of them
		film(Shot.of(6).steady().key(X + 4.3, F + 2.02, Z + 12.1, X + 1.5, F + 2.02, Z + 12.42, 33).key(X + 4.0, F + 2.02, Z + 12.15, X + 1.5, F + 2.03, Z + 12.46, 31).sharp(nora));
		look(nora, oskar);
		say("toast.nora1", 2);
		film(Shot.of(4).steady().key(X + 4.3, F + 2.02, Z + 11.5, X + 1.5, F + 2.02, Z + 11.12, 33).key(X + 4.0, F + 2.02, Z + 11.45, X + 1.5, F + 2.03, Z + 11.08, 31).sharp(oskar));
		look(oskar, nora);
		say("toast.oskar1", 2);
		game(() -> {
			nora.look(in(8, 1.5, 11.4));
			oskar.look(in(8, 1.5, 11.4));
			for (int i = 0; i < front.length; i++) pose(front[i], in(2.72, zf[i]));
			// low enough for the two behind him; the table hides that he is in the floor
			pose(guard, in(3.5, 11.02).add(0, -0.13, 0));
			guard.stay(Gesture.KNEEL);
			guard.hold(new ItemStack(Items.GOLD_NUGGET));
			guard.mood(Mood.GRIN);
			cook.mood(Mood.LAUGH);
			me.mood(Mood.CALM);
		});
		// what the camera sees
		film(Shot.of(8).steady().key(X + 7.3, F + 1.56, Z + 11.45, X + 2.4, F + 1.44, Z + 11.42, 45).hand(0.15).soft(0.15));
		game(() -> yuna.stay(Gesture.NONE));
		yuna.look((Entity) null);
		send(yuna, PersonEntity.RUN, in(4.6, 13.9), in(2.8, 13.15));
		tell("toast.yuna2");
		exactly(0.8);
		until(3, () -> yuna.position().distanceToSqr(in(2.72, 13.15)) < 0.4);
		game(() -> {
			pose(yuna, in(2.72, 13.15));
			yuna.stay(Gesture.LIFT);
			yuna.mood(Mood.LAUGH);
			marek.look(yuna);
			guard.look(yuna);
			marek.act(Gesture.LAUGH);
		});
		until(5, this::quiet);
		breathe("fx.yuna.laugh");
		exactly(0.9);
		look(marek, me);
		say("toast.marek2", 0);
		game(() -> {
			for (PersonEntity p : new PersonEntity[] {me, marek, guard, yuna}) p.look(in(8, 1.45, 11.4));
			me.mood(Mood.SMILE);
			marek.mood(Mood.GRIN);
			marek.act(Gesture.PAT);
			marek.aim(me, 1.4, -0.28);
			yuna.stay(Gesture.THUMB);
			yuna.act(Gesture.THUMB);
		});
		pause(0.8);
		photo("take");
		pause(0.15);
		photo("flash");
		show("flash", "short");
		pause(0.12);
		photo("new");
		pause(4.2);
		photo("");
		game(() -> marek.noAim());
	}

	private static void pose(PersonEntity p, Vec3 at) {
		p.put(at, -90);
		p.hold(ItemStack.EMPTY);
		p.stay(Gesture.NONE);
		p.mood(Mood.SMILE);
		p.look(in(8, 1.45, 11.4));
	}

	// ---- Ida ------------------------------------------------------------------------------------------------------------------------------

	void sister() {
		if (cold) {
			hour(18.35);
			weather(0, 0);
			music("evening", 3);
			screen("harbour");
			everybody();
		}
		aside(in(10, 8));
		scene(() -> {
			tone("lamp");
			hour(18.35);
			PersonEntity ida = person(Who.IDA, X + 9.9, F, Z - 1.2, 0), marek = person(Who.MAREK, X + 12.2, F, Z + 7.4, 150), me = self(in(10.2, 8.3), 170);
			PersonEntity yuna = seat(Who.YUNA, 13, 10, false, Gesture.CARDS), oskar = seat(Who.OSKAR, 15, 13, true, Gesture.CARDS), vera = seat(Who.VERA, 7, 17, false, Gesture.LEAN_TABLE), nora = seat(Who.NORA, 21, 13, false, Gesture.SIT_BACK), tech = seat(Who.TECH, 23, 16, true, Gesture.EAT);
			person(Who.HOLT, X + 2.2, F, Z + 9.4, 90);
			person(Who.COOK, X + 23.45, F, Z + 6.4, 90);
			person(Who.GUARD, X + 20.9, F, Z + 7.5, -90);
			game(() -> {
				me.hold(new ItemStack(Items.PUMPKIN_PIE));
				me.stay(Gesture.HOLD_UP);
				marek.look(me);
				me.look(marek);
				ida.mood(Mood.SLY);
				oskar.look(yuna);
				yuna.look(oskar);
				nora.look(tech);
				tech.look(nora);
				vera.look(in(-40, 2, 20));
			});
			mood(me, Mood.SMILE);
			mood(marek, Mood.GRIN);
			settle(4);
			// a voice from the door
			film(Shot.of(4).steady().key(X + 10.9, F + 1.62, Z + 5.6, X + 10.4, F + 1.5, Z + 8.2, 40).key(X + 10.8, F + 1.62, Z + 5.9, X + 10.4, F + 1.5, Z + 8.2, 38).sharp(me));
			light(0.6);
			pause(0.9);
			tell("ida.1");
			pause(0.55);
			look(me, ida);
			look(marek, ida);
			mood(me, Mood.SURPRISE);
			pause(0.9);
			send(ida, WALK, in(9.9, 1.6));
			film(Shot.of(4).steady().key(X + 10.5, F + 1.60, Z + 5.2, X + 9.9, F + 1.52, Z + 0.6, 30).key(X + 10.45, F + 1.60, Z + 4.9, X + 9.9, F + 1.54, Z + 0.8, 27).sharp(ida));
			silence();
			film(Shot.of(4).steady().key(X + 10.9, F + 1.55, Z + 5.4, X + 11.9, F + 1.42, Z + 7.6, 42).key(X + 10.8, F + 1.55, Z + 5.2, X + 11.9, F + 1.42, Z + 7.6, 42).sharp(marek));
			marek.act(Gesture.LIFT);
			mood(me, Mood.SMILE);
			say("ida.2");
			send(ida, WALK, in(10.0, 5.4), in(10.2, 6.5));
			look(ida, me);
			film(Shot.of(5).steady().key(X + 11.35, F + 1.72, Z + 9.3, X + 10.1, F + 1.52, Z + 6.4, 34).key(X + 11.25, F + 1.72, Z + 9.1, X + 10.1, F + 1.54, Z + 6.4, 31).sharp(ida));
			until(4, () -> !ida.walking());
			ida.act(Gesture.POINT);
			game(() -> ida.aim(in(-4, 1.3, 13)));
			say("ida.3");
			ida.noAim();
			dark(0.7);
			terrace(ida);
		});
		note("paper_plane", 1);
		screen(null);
		empty();
	}

	/** The two of them, the sea, and the sun that goes down behind the runway. */
	private void terrace(PersonEntity ida) {
		hour(18.62);
		music("ida", 3);
		aside(in(-4, 10));
		Vec3 her = in(-4.85, 11.15), him = in(-4.85, 9.45);
		PersonEntity me = self(him, 90);
		game(() -> {
			ida.walk(0, java.util.List.of());
			ida.put(her, 90);
			ida.stay(Gesture.NONE);
			ida.mood(Mood.TENDER);
			ida.look(in(-400, 6, 40));
			me.look(in(-400, 6, 30));
		});
		Vec3 sun = in(-400, 20, 30);
		int[] answer = {2};
		talk(() -> {
			tone("warm");
			byHand(() -> {
				open(Shot.of(7).steady().key(X + 0.6, F + 2.1, Z + 10.5, X - 20, F + 2.2, Z + 10.1, 46).key(X - 0.6, F + 1.95, Z + 10.4, X - 20, F + 2.2, Z + 10.1, 44).soft(0.4));
				light(1.4);
				pause(3.4);
				look(ida, me);
				pause(0.5);
			});
			say("ida.4");
			look(me, ida);
			pause(0.3);
			say("ida.5");
			look(ida, sun);
			byHand(() -> {
				film(Shot.of(8).steady().key(X - 6.6, F + 1.62, Z + 13.1, her.x, F + 1.58, her.z, 28).key(X - 6.5, F + 1.62, Z + 12.9, her.x, F + 1.58, her.z, 25).sharp(ida));
				say("ida.6");
				pause(0.7);
			});
			look(ida, me);
			answer[0] = ask("ida.a1", "ida.a2", "ida.a3");
			if (answer[0] == 2) {
				byHand(() -> {
					// he says nothing, and takes her into his arms
					game(() -> me.walk(STROLL, java.util.List.of(in(-4.85, 10.42))));
					pause(0.7);
					game(() -> {
						me.face(her);
						ida.face(me.position());
						me.stay(Gesture.HUG);
						ida.mood(Mood.SURPRISE);
					});
					film(Shot.of(7).steady().key(X - 7.0, F + 1.72, Z + 10.1, X - 4.85, F + 1.45, Z + 10.8, 36).key(X - 6.7, F + 1.70, Z + 10.5, X - 4.85, F + 1.48, Z + 10.85, 32).sharp(ida));
					pause(0.5);
					ida.stay(Gesture.HUG);
					mood(ida, Mood.TENDER);
					mood(me, Mood.TENDER);
					say("ida.7c");
					pause(0.8);
					game(() -> {
						me.stay(Gesture.NONE);
						ida.stay(Gesture.NONE);
					});
				});
			} else {
				if (answer[0] == 0) ida.act(Gesture.SHAKE);
				mood(me, Mood.WORRY);
				say(answer[0] == 0 ? "ida.7a" : "ida.7b");
				me.act(Gesture.PAT);
				game(() -> me.aim(ida, 1.34, 0.26));
				pause(1.1);
				me.noAim();
			}
			pause(0.3);
			byHand(() -> {
				// a paper plane out of the pocket of her coat
				film(Shot.of(4).steady().key(X - 7.1, F + 1.66, Z + 10.25, X - 4.85, F + 1.34, Z + 10.3, 42).key(X - 6.9, F + 1.60, Z + 10.3, X - 4.85, F + 1.34, Z + 10.3, 39));
				tell("ida.8");
				give(ida, me, new ItemStack(B2Registry.PAPER_PLANE));
				silence();
				film(Shot.of(3).steady().key(X - 6.15, F + 1.44, Z + 10.7, him.x, F + 1.36, him.z, 34).key(X - 6.0, F + 1.44, Z + 10.6, him.x, F + 1.38, him.z, 30).sharp(me));
				mood(me, Mood.TENDER);
				pause(0.9);
				roof();
			});
			mood(ida, Mood.TENDER);
			byHand(() -> {
				film(Shot.of(7).steady().key(him.x - 0.86, F + 1.68, him.z - 0.70, her.x, F + 1.50, her.z, 31).key(him.x - 0.84, F + 1.66, him.z - 0.42, her.x, F + 1.52, her.z, 27).sharp(ida));
				say("ida.10");
				pause(0.6);
				// down the steps and away over the grass
				game(() -> ida.look((Entity) null));
				send(ida, WALK, in(-5, 13.6), in(-9, 14), in(-17, 20), in(-24, 30));
				film(Shot.of(6).steady().key(him.x + 0.5, F + 1.9, him.z - 1.9, X - 11, F + 1.1, Z + 17.5, 44).key(him.x + 0.45, F + 1.95, him.z - 2.1, X - 19, F + 1.1, Z + 25, 40).sharp(ida));
				game(() -> me.look(ida));
				pause(3.9);
				game(() -> {
					ida.walk(0, java.util.List.of());
					ida.look(me);
					ida.face(me.position());
					ida.mood(Mood.LAUGH);
				});
				Vec3 there = game(ida::position), back = me.position().subtract(there).multiply(1, 0, 1).normalize();
				film(Shot.of(4).steady().key(there.x + back.x * 2.3 + back.z * 0.3, F + 1.58, there.z + back.z * 2.3 - back.x * 0.3, there.x, F + 1.44, there.z, 34).key(there.x + back.x * 2.1 + back.z * 0.3, F + 1.58, there.z + back.z * 2.1 - back.x * 0.3, there.x, F + 1.46, there.z, 32).sharp(ida));
				pause(0.35);
				ida.act(Gesture.WAVE);
				say("ida.11");
				pause(0.5);
				// he stays behind with the plane in his hand
				me.stay(Gesture.HOLD_UP);
				game(() -> me.look((Entity) null));
				game(() -> me.face(90));
				film(Shot.of(7).steady().key(X - 8.6, F + 1.1, Z + 8.9, him.x, F + 1.5, him.z, 30).key(X - 9.9, F + 1.0, Z + 8.7, him.x, F + 1.9, him.z, 34).sharp(me));
				pause(3.6);
				dark(2);
			});
		}, ida, me);
		note("ida_answer", answer[0] + 1);
	}

	/** Long ago, on a roof in the sun: a boy, a girl, and the first of all these planes. */
	private void roof() {
		double before = hour();
		hour(9.6);
		tone("memory");
		music("memory", 1);
		PersonEntity boy = aside(new Vec3(RX, RY, RZ), 62), girl = game(() -> {
			PersonEntity p = new PersonEntity(B2Registry.PERSON, level);
			p.who(Who.IDA);
			p.size(0.56F);
			p.put(new Vec3(RX - 2.4, RY, RZ + 2.2), 100);
			p.mood(Mood.LAUGH);
			return add(p);
		});
		show("flash", "short");
		slow(0.62);
		Entity plane = prop(new ItemStack(B2Registry.PAPER_PLANE), new Vec3(RX - 0.5, RY + 0.95, RZ + 0.2), new Quaternionf(), 0.5F);
		tell("ida.9");
		game(() -> {
			boy.stay(Gesture.REACH);
			girl.stay(Gesture.LIFT);
			girl.walk(0.15, java.util.List.of(new Vec3(RX - 6, RY, RZ + 2.6), new Vec3(RX - 11, RY, RZ + 0.5)));
		});
		film(Shot.of(3.2).steady().key(RX + 1.5, RY + 0.55, RZ + 1.6, RX - 3, RY + 1.0, RZ + 0.9, 48).key(RX + 1.1, RY + 0.6, RZ + 1.8, RX - 5, RY + 1.3, RZ + 0.9, 46).soft(0.7));
		glide(plane, 3.4, new Vec3(RX - 0.5, RY + 0.95, RZ + 0.2), new Vec3(RX - 3, RY + 1.9, RZ + 0.9), new Vec3(RX - 6.5, RY + 2.2, RZ + 1.4), new Vec3(RX - 10, RY + 1.5, RZ + 1.2), new Vec3(RX - 12, RY + 0.9, RZ + 0.6));
		exactly(1.7);
		film(Shot.of(3).steady().on(girl, Shot.PLACE).watch(girl, Shot.PLACE).key(-3.4, 0.42, 0.9, 0, 0.82, 0, 44).key(-3.0, 0.42, 0.6, 0, 0.84, 0, 42).sharp(girl));
		// the same laugh, when she was a child
		if (takes("fx.ida.laugh") > 0) sound("story.fx.ida.laugh", 0.6, 1.3);
		exactly(Math.max(1.5, lasts("ida.9") - 1.6));
		slow(1);
		show("flash", "short");
		remove(plane);
		remove(girl);
		remove(boy);
		tone("warm");
		hour(before);
		music("ida", 2);
	}

	/** A child who stands for the player. */
	private PersonEntity aside(Vec3 at, float yaw) {
		return game(() -> {
			PersonEntity p = new PersonEntity(B2Registry.PERSON, level);
			p.who(Who.YOU);
			if (lead() != null) p.stands(lead());
			p.size(0.64F);
			p.put(at, yaw);
			p.mood(Mood.SMILE);
			return add(p);
		});
	}
}
