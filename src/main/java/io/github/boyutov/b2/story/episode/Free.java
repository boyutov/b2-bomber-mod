package io.github.boyutov.b2.story.episode;

import static io.github.boyutov.b2.story.land.Skala.F;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.SukhoiEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import io.github.boyutov.b2.story.Choices;
import io.github.boyutov.b2.story.Play;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.story.land.Port;
import io.github.boyutov.b2.story.land.Range;
import io.github.boyutov.b2.story.land.Skala;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** No story at all: an aircraft, the whole strait, and the weather that the player has chosen in the menu. */
public final class Free extends Play {
	public static final String ID = "free", PART = "fly";
	private static final double[] HOURS = {6.9, 12, 18.45, 22.6};
	/** Where it begins: on the runway, in the air, and in the first hangar. */
	private static final Vec3 RUNWAY = new Vec3(Skala.RUNWAY_X + 0.5, F, Skala.RUNWAY_NORTH + 26), AIR = new Vec3(-4520, 330, -1500), HANGAR = new Vec3(Skala.HANGAR_X, F, Skala.HANGAR_Z[0] + 0.5);
	/** So many enemies are there at once, and so many seconds pass until others come. */
	private static final int[] FOES = {0, 1, 3};
	private static final int AGAIN = 25;

	private final Map<UUID, B2Entity> craft = new HashMap<>();
	private final List<FighterEntity> foes = new ArrayList<>();
	/** Seconds since everybody has been shot down, and since something has been loaded in the air. */
	private int calm = AGAIN - 8, loaded;

	public Free(Story story) {
		super(story, ID);
		part(PART, this::fly);
	}

	private int chosen(Choices choice) {
		return Math.clamp(fact(choice.key), 0, choice.count - 1);
	}

	@Override
	protected String next() {
		return ID;
	}

	@Override
	protected Vec3 opens(String part) {
		return switch (chosen(Choices.FROM)) {
			case 0 -> RUNWAY;
			case 1 -> AIR;
			default -> HANGAR;
		};
	}

	private void fly() {
		mayEject = true;
		craft.clear();
		foes.clear();
		hour(HOURS[chosen(Choices.HOUR)]);
		int sky = chosen(Choices.SKY);
		weather(sky == 0 ? 0 : sky == 1 ? 0.7 : 1, sky == 2 ? 1 : 0);
		music(null, 1);
		offer();
		game(() -> crew().forEach(this::give));
		base();
		settle(8);
		light(1.2);
		caption(ID);
		mark("home", new Vec3(-4500, F + 24, -2190), "home");
		mark("port", new Vec3(Port.TOWER_X, 190, Port.TOWER_Z), "port");
		mark("range", Range.BARGE.add(0, 26, 0), "range");
		hint(chosen(Choices.FROM) == 1 ? "free" : "free_ground");
		beside(() -> {
			pause(16);
			noHint();
		});
		if (sky == 2) beside(this::lightning);
		patrol();
		while (true) {
			exactly(1);
			game(this::serve);
		}
	}

	/** Lightning somewhere around the players. */
	private void lightning() {
		while (true) {
			pause(6 + 12 * Math.random());
			double a = Math.random() * Math.PI * 2, r = 400 + 1000 * Math.random();
			Vec3 at = game(() -> lead() == null ? Vec3.ZERO : lead().position());
			bolt(new Vec3(at.x + Math.cos(a) * r, 63, at.z + Math.sin(a) * r));
		}
	}

	// ---- aircraft ---------------------------------------------------------------------------------------------------------------------------

	private B2Entity make() {
		return switch (chosen(Choices.CRAFT)) {
			case 1 -> new SukhoiEntity(B2Registry.SUKHOI, level);
			case 2 -> new B2Entity(B2Registry.AIRCRAFT, level);
			default -> {
				JetEntity jet = new JetEntity(B2Registry.JET, level);
				jet.paint(JetEntity.NORTH);
				yield jet;
			}
		};
	}

	/** An aircraft for somebody, and his place in it or beside it. Everybody who comes later is put next to the others. */
	private void give(ServerPlayer p) {
		B2Entity old = craft.remove(p.getUUID());
		if (old != null) {
			old.ejectPassengers();
			old.discard();
		}
		B2Entity a = make();
		boolean big = a.hasBay();
		int n = craft.size(), from = chosen(Choices.FROM);
		if (from == 1) {
			Vec3 at = AIR.add((n % 2 == 1 ? 1 : -1) * (n + 1) / 2 * 46, 0, -n * 20);
			a.airborne(at, new Vec3(0, 0, big ? 88 : 80), 0.62);
			a.renew();
			join(p, a);
		} else if (from == 0 || big) {
			a.setFlagsOnGround();
			a.place(RUNWAY.x, RUNWAY.y, RUNWAY.z + n * (big ? 34 : 24), 0);
			a.renew();
			if (from == 0) join(p, a);
			else stand(p, new Vec3(RUNWAY.x + 17, F, RUNWAY.z + n * 34 + 4), 90);
		} else {
			a.setFlagsOnGround();
			a.place(HANGAR.x + 14, F, Skala.HANGAR_Z[Math.min(n, 2)] + 0.5, 90);
			a.renew();
			stand(p, new Vec3(HANGAR.x + 5, F, Skala.HANGAR_Z[Math.min(n, 2)] + 9.5), -112);
		}
		if (p.getVehicle() != a) {
			level.addFreshEntity(a);
		}
		craft.put(p.getUUID(), a);
	}

	private void join(ServerPlayer p, B2Entity a) {
		level.addFreshEntity(a);
		board(p, a);
	}

	@Override
	protected void joined(ServerPlayer p) {
		if (p == lead() && craft.isEmpty()) return;
		fresh(p);
		offer();
		give(p);
	}

	@Override
	protected void again(ServerPlayer p) {
		fresh(p);
		give(p);
	}

	@Override
	protected void left(ServerPlayer p) {
		super.left(p);
		B2Entity a = craft.remove(p.getUUID());
		if (a != null) a.discard();
	}

	/** Once a second: the ground crew at home, a little help in the air, and somebody to fight with. */
	private void serve() {
		loaded++;
		for (B2Entity a : craft.values()) {
			if (a.isRemoved() || a.has(B2Entity.DYING)) continue;
			keep(a);
			if (a.has(B2Entity.GROUND)) {
				if (a.velocity().length() < 1.5 && Math.hypot(a.getX() + 4500, a.getZ() + 2200) < 420 && !a.complete()) a.renew();
			} else if (loaded % 20 == 0) {
				// nobody has to fly home only because something has run out
				a.refill(loaded % 60 == 0);
			}
		}
		int many = FOES[chosen(Choices.FOES)];
		if (many == 0) return;
		foes.removeIf(f -> f.isRemoved() || f.has(B2Entity.DYING));
		B2Entity prey = lead() != null && lead().getVehicle() instanceof B2Entity a && !a.has(B2Entity.GROUND) && a.getY() > 130 ? a : null;
		if (!foes.isEmpty() || prey == null) {
			calm = foes.isEmpty() ? calm : 0;
			return;
		}
		if (++calm < AGAIN) return;
		calm = 0;
		RandomSource random = level.getRandom();
		Vec3 v = prey.velocity(), ahead = new Vec3(v.x, 0, v.z).normalize();
		for (int i = 0; i < many; i++) {
			FighterEntity f = new FighterEntity(B2Registry.FIGHTER, level);
			f.instruct(many > 1 ? 1 : 0, p -> true);
			Vec3 at = prey.position().add(ahead.yRot((float) ((random.nextDouble() - 0.5) * 1.4)).scale(600 + i * 30)).add(i * 40, 0, i * 30);
			f.practise(prey.position(), at.x, Math.max(190, prey.getY() + 30 + i * 18), at.z, (float) Math.toDegrees(Math.atan2(ahead.x, -ahead.z)));
			level.addFreshEntity(f);
			keep(f);
			foes.add(f);
		}
	}

	// ---- life on the base -----------------------------------------------------------------------------------------------------------------------

	private void base() {
		PersonEntity tech = person(Who.TECH, HANGAR.x - 9, F, HANGAR.z + 13, 120), guard = person(Who.GUARD, -4409, F, -2084, 150), cook = person(Who.COOK, -4447, F, -2049, 200);
		tech.stay(Gesture.HOLD);
		guard.stay(Gesture.BEHIND);
		cook.stay(Gesture.CROSSED);
		person(Who.YUNA, HANGAR.x + 21.6, F, Skala.HANGAR_Z[1] + 3.6, 150).stay(Gesture.WRENCH);
	}

	/** Two friends go round over the base, low enough to be heard. */
	private void patrol() {
		List<Vec3> round = new ArrayList<>();
		for (int lap = 0; lap < 40; lap++) round.addAll(List.of(new Vec3(-4490, 168, -2480), new Vec3(-4485, 138, -2230), new Vec3(-4480, 150, -1950), new Vec3(-4300, 240, -1400), new Vec3(-3650, 300, -1250), new Vec3(-3250, 300, -1900), new Vec3(-3600, 290, -2700), new Vec3(-4250, 230, -3050)));
		WingmanEntity first = wingman(Who.NORA, new Vec3(-3650, 300, -1250), 90), second = wingman(Who.OSKAR, new Vec3(-3610, 306, -1290), 90);
		game(() -> {
			for (WingmanEntity w : List.of(first, second)) {
				w.auto().wheels(false);
				w.auto().put(w.position(), new Vec3(76, 0, 0));
				w.auto().limits(50, 120, 45);
			}
			first.auto().fly(7, round.subList(5, round.size()), 84);
			second.auto().beside(first, new Vec3(-24, 3, 26));
		});
	}
}
