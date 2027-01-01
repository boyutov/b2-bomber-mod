package io.github.boyutov.b2.story.episode;

import static io.github.boyutov.b2.story.land.Skala.F;

import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.story.Lines;
import io.github.boyutov.b2.story.Play;
import io.github.boyutov.b2.story.Shot;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.story.land.Skala;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** What all flights have in common: faces in cockpits, and rooms far away in which somebody listens to them. */
abstract class Air extends Play {
	Air(Story story, String id) {
		super(story, id);
	}

	/** A place on the runway, seen from its northern end. */
	static Vec3 runway(double from, double side, double up) {
		return new Vec3(Skala.RUNWAY_X + 0.5 + side, F + up, Skala.RUNWAY_NORTH + from);
	}

	// ---- takes --------------------------------------------------------------------------------------------------------------------------------

	/** A take that moves along with an aircraft or a room. */
	static Shot near(Entity on, PersonEntity who, double seconds) {
		return Shot.of(seconds).steady().on(on, Shot.BODY).watch(on, Shot.BODY).sharp(who);
	}

	/** A pilot in front of the camera, through the glass. */
	static Shot face(Entity aircraft, PersonEntity who, double seconds) {
		return near(aircraft, who, seconds).key(0.66, 4.34, -7.05, 0, 3.96, -5.4, 41).key(0.54, 4.29, -6.78, 0, 3.97, -5.4, 38);
	}

	/** Only his eyes. */
	static Shot eyes(Entity aircraft, PersonEntity who, double seconds) {
		return near(aircraft, who, seconds).key(0.42, 4.16, -6.62, 0.02, 4.05, -5.4, 41).key(0.33, 4.14, -6.48, 0.02, 4.06, -5.4, 37).hand(1.1);
	}

	/** From his left, with the sky behind him. */
	static Shot side(Entity aircraft, PersonEntity who, double seconds) {
		return near(aircraft, who, seconds).key(-0.98, 4.27, -6.95, 0.02, 3.95, -5.4, 38).key(-0.86, 4.24, -6.78, 0.02, 3.96, -5.4, 35);
	}

	/** With his own eyes, on what he has in front of him. */
	static Shot panel(Entity aircraft, PersonEntity who, double seconds) {
		return Shot.of(seconds).steady().on(aircraft, Shot.BODY).watch(aircraft, Shot.BODY).key(0.05, 4.26, -5.80, 0.03, 3.84, -7.3, 62).key(0.05, 4.22, -5.90, 0.06, 3.84, -7.3, 56);
	}

	// ---- rooms --------------------------------------------------------------------------------------------------------------------------------

	private Entity with() {
		return plane() != null ? plane() : lead();
	}

	/** Vera in front of her screen. @param marks how many she sees on it; the third one is red, and with 16 there is nothing but snow */
	final PersonEntity tower(int marks) {
		SetEntity room = room(SetEntity.Kind.RADAR, with(), new Vec3(0, -76, 0), 0);
		PersonEntity vera = aboard(Who.VERA, room, 0, -0.18, 0.10, 0, Gesture.SIT);
		game(() -> {
			room.state(marks);
			vera.turnHead(0, 17);
		});
		return vera;
	}

	/** Ida at her window, and the one on the other side of the aisle. */
	final PersonEntity[] cabin() {
		SetEntity room = room(SetEntity.Kind.CABIN, with(), new Vec3(0, -60, 0), 0);
		PersonEntity ida = aboard(Who.IDA, room, -1.28, -0.12, 0.06, 0, Gesture.SIT), teo = aboard(Who.TEO, room, 1.62, -0.12, -1.05, 0, Gesture.SIT_BACK);
		game(() -> ida.turnHead(-80, 0));
		return new PersonEntity[] {ida, teo};
	}

	static SetEntity around(PersonEntity who) {
		return (SetEntity) who.carrier();
	}

	/** A room is no longer needed, nor anybody in it. */
	final void close(PersonEntity... people) {
		Entity room = game(() -> around(people[0]));
		for (PersonEntity p : people) remove(p);
		remove(room);
	}

	/** Vera close to the camera. */
	static Shot listens(PersonEntity vera, double seconds) {
		return near(around(vera), vera, seconds).key(-0.48, 1.44, -1.40, 0, 1.33, 0.05, 37).key(-0.40, 1.43, -1.26, 0, 1.34, 0.05, 34);
	}

	/** Vera and everything in front of her. */
	static Shot desk(PersonEntity vera, double seconds) {
		return near(around(vera), vera, seconds).key(-1.55, 1.46, -1.02, 0, 1.20, -0.16, 42).key(-1.46, 1.45, -1.06, 0, 1.22, -0.16, 40);
	}

	/** Ida behind her round window, seen from the night. */
	static Shot glass(PersonEntity ida, double seconds) {
		return near(around(ida), ida, seconds).key(-2.82, 1.20, 0.12, -1.25, 1.44, 0.03, 31).key(-2.66, 1.22, 0.10, -1.25, 1.45, 0.03, 28);
	}

	/** Ida from the seat in front of her. */
	static Shot seat(PersonEntity ida, double seconds) {
		return near(around(ida), ida, seconds).key(-0.48, 1.44, -1.52, -1.20, 1.29, 0.02, 45).key(-0.54, 1.43, -1.42, -1.20, 1.30, 0.02, 42);
	}

	/** The old man on the other side. */
	static Shot aisle(PersonEntity teo, double seconds) {
		return near(around(teo), teo, seconds).key(0.16, 1.48, -2.45, 1.60, 1.34, -1.06, 42).key(0.24, 1.47, -2.36, 1.60, 1.35, -1.06, 39);
	}

	/** What Vera sees. */
	static Shot screen(PersonEntity vera, double seconds) {
		return Shot.of(seconds).steady().on(around(vera), Shot.BODY).watch(around(vera), Shot.BODY).key(0.50, 1.62, 0.15, 0, 0.98, -0.78, 46).key(0.44, 1.56, 0.02, 0, 0.98, -0.78, 42);
	}

	// ---- on the ground ----------------------------------------------------------------------------------------------------------------------------

	/** Where his head is, also when he lies or kneels. */
	final Vec3 head(PersonEntity p) {
		return game(p::head);
	}

	/** The way his feet point. */
	static Vec3 ahead(PersonEntity p) {
		double yaw = Math.toRadians(p.getYRot());
		return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
	}

	/** To his left. */
	static Vec3 left(PersonEntity p) {
		Vec3 a = ahead(p);
		return new Vec3(a.z, 0, -a.x);
	}

	/** Whoever lies on his face has turned his head to one side: 1 is his left. */
	static int cheek(PersonEntity p) {
		double id = p.getId() * 0.618;
		return id - Math.floor(id) < 0.5 ? -1 : 1;
	}

	/** A take of a face from a place beside it. @param ahead blocks towards where his feet point, @param left and to his left, @param up above his head, @param closer how much of the way the camera goes */
	final Shot at(PersonEntity who, double ahead, double left, double up, double fov, double closer, double seconds) {
		return at(who, ahead, left, up, fov, closer, seconds, 0);
	}

	/** @param roll turns the picture, so that the face of somebody who lies can be read */
	final Shot at(PersonEntity who, double ahead, double left, double up, double fov, double closer, double seconds, double roll) {
		Vec3 head = head(who), from = head.add(ahead(who).scale(ahead)).add(left(who).scale(left)).add(0, up, 0);
		return Shot.of(seconds).steady().sharp(who).key(from, head, fov, roll).key(from.add(head.subtract(from).scale(closer)), head, fov - 3, roll * 0.92);
	}

	/** The face of somebody who talks to another one, past that one. @param far blocks from the face, @param left and to the left of the one who is seen, less than 0 to the other side: both takes of a talk stay on one side of the two */
	final Shot over(PersonEntity who, Vec3 at, Vec3 other, double far, double left, double fov, double closer, double seconds) {
		Vec3 d = other.subtract(at).multiply(1, 0, 1).normalize(), eyes = at.add(0, 1.49 * who.size(), 0), from = eyes.add(d.scale(far)).add(d.z * left, 0.10, -d.x * left);
		return Shot.of(seconds).steady().sharp(who).key(from, eyes, fov).key(from.add(eyes.subtract(from).scale(closer)), eyes, fov - 3);
	}

	/** How long some lines take, in seconds. */
	static double lasts(String... keys) {
		double sum = 0;
		for (String key : keys) sum += Lines.of(key).ticks() / 20.0;
		return sum;
	}
}
