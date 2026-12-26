import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.Airframe;
import io.github.boyutov.b2.flight.FlightModel;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Flies a fighter without the game: take-off, speed, turns, tricks by hand, stall and landing. With the word su57 it is the Su-57.
 * <pre>
 * javac -d out src/main/java/io/github/boyutov/b2/flight/{FlightModel,Airframe,Vectors,Aerobatics}.java tools/flighttest/FighterTest.java
 * java -cp out FighterTest [su57]
 * </pre>
 */
public class FighterTest {
	static final double GROUND = 64;
	static Airframe frame = Airframe.FIGHTER;
	static final FlightModel.Terrain FLAT = new FlightModel.Terrain() {
		public double surface(double x, double yTop, double z, double depth) { return GROUND <= yTop && GROUND >= yTop - depth ? GROUND : NONE; }
		public boolean solid(double x, double y, double z) { return y < GROUND; }
	};

	static FlightModel parked() {
		FlightModel m = new FlightModel();
		m.frame = frame;
		m.setAttitude(0, 0, 0);
		m.y = GROUND + FlightModel.CG_HEIGHT;
		return m;
	}

	static FlightModel flying(double speed, double height) {
		FlightModel m = parked();
		m.y += height;
		m.vz = speed;
		m.gear = 0;
		m.power = 0.4;
		m.setAttitude(0, Math.toRadians(2), 0);
		return m;
	}

	static void aim(FlightModel.Controls c, double yaw, double pitch) {
		double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
		c.aimX = -Math.sin(y) * Math.cos(p);
		c.aimZ = Math.cos(y) * Math.cos(p);
		c.aimY = Math.sin(p);
	}

	static double height(FlightModel m) {
		return m.y - GROUND - FlightModel.CG_HEIGHT;
	}

	static void row(FlightModel m, double t) {
		System.out.printf(Locale.ROOT, "%5.1f s  z %6.0f x %6.0f h %5.1f  V %5.1f  vy %+5.1f  path %+4.0f  pitch %+5.1f roll %+6.1f heading %+6.1f  aoa %+5.1f  n %+4.1f  power %.2f%s%s%s%n", t, m.z, m.x, height(m), m.airspeed, m.vy, Math.toDegrees(Math.asin(m.path()[1])),
				Math.toDegrees(m.pitch()), Math.toDegrees(m.roll()), Math.toDegrees(m.heading()), Math.toDegrees(m.alpha), m.loadFactor, m.power, m.wheelsOnGround > 0 ? " wheels " + m.wheelsOnGround : "", m.stalled ? " STALL" : "", m.hullImpact > 0 ? String.format(Locale.ROOT, " HULL %.1f @%d", m.hullImpact, m.hullPoint) : "");
	}

	static void run(String name, FlightModel m, double seconds, double every, BiConsumer<FlightModel.Controls, Double> pilot, Predicate<FlightModel> stop) {
		System.out.println("== " + name);
		FlightModel.Controls c = new FlightModel.Controls();
		double wheel = 0;
		for (int i = 0; i <= seconds * 20; i++) {
			double t = i / 20.0;
			pilot.accept(c, t);
			m.tick(c, FLAT);
			wheel = Math.max(wheel, m.wheelImpact);
			boolean over = stop.test(m) || i == (int) (seconds * 20);
			if (over || i % (int) (every * 20) == 0) row(m, t);
			if (over) break;
		}
		if (wheel > 0.3) System.out.printf(Locale.ROOT, "   hardest touch of the wheels %.1f m/s%n", wheel);
	}

	/** Normal flight with the wheels up: the path follows the mouse. */
	static void mouse(String name, FlightModel m, double seconds, double every, BiConsumer<FlightModel.Controls, Double> pilot) {
		System.out.println("== " + name);
		FlightModel.Controls c = new FlightModel.Controls();
		c.gearDown = false;
		for (int i = 0; i <= seconds * 20; i++) {
			pilot.accept(c, i / 20.0);
			Aerobatics.turn(m, c, new double[] {c.aimX, c.aimY, c.aimZ});
			m.tick(c, FLAT);
			if (i % Math.max(1, (int) (every * 20)) == 0) row(m, i / 20.0);
		}
	}

	interface Hand {
		/** Mouse up and right in degrees per tick, roll key, pull key, thrust. */
		double[] at(int tick);
	}

	static void byHand(String name, FlightModel m, int ticks, int every, Hand hand) {
		System.out.println("== " + name);
		Aerobatics wish = new Aerobatics();
		FlightModel.Controls c = new FlightModel.Controls();
		c.gearDown = false;
		wish.byHand(m, m.path(), new double[] {0, 1, 0});
		for (int t = 0; t <= ticks; t++) {
			double[] h = hand.at(t);
			if (h[0] != 0 || h[1] != 0) wish.look(Math.toRadians(h[0]), Math.toRadians(h[1]));
			c.throttle = h[4];
			c.brake = false;
			wish.tick(m, c, h[2], h[3] > 0);
			m.tick(c, FLAT);
			if (t % every == 0) row(m, t / 20.0);
		}
	}

	public static void main(String[] arguments) {
		if (arguments.length > 0) frame = Airframe.SUKHOI;
		run("standing still", parked(), 4, 2, (c, t) -> { c.throttle = 0; aim(c, 0, 0); }, m -> false);
		FlightModel m = parked();
		run("take-off, nose up from 38 m/s, gear up at 8 m", m, 16, 1, (c, t) -> { c.throttle = 1; aim(c, 0, m.airspeed > 38 ? 14 : 0); c.gearDown = height(m) < 8; }, x -> false);
		run("level at full thrust", m, 40, 5, (c, t) -> { c.throttle = 1; c.gearDown = false; aim(c, 0, 0); }, x -> false);
		mouse("right turn by 90 degrees at speed", m, 5, 0.25, (c, t) -> { c.throttle = 1; aim(c, 90, 0); });
		mouse("back by 180 degrees with half thrust", m, 7, 0.5, (c, t) -> { c.throttle = 0.5; aim(c, -90, 0); });
		mouse("a small correction: 6 degrees left, 4 up", m, 2, 0.1, (c, t) -> { c.throttle = 0.6; aim(c, -96, 4); });
		mouse("right and down", m, 5, 0.5, (c, t) -> { c.throttle = 0.6; aim(c, -50, -20); });
		FlightModel flown = flying(85, 300);
		mouse("round and round at full thrust", flown, 24, 2, (c, t) -> { c.throttle = 1; aim(c, Math.toDegrees(flown.heading()) + 100, 0); });
		mouse("dive at 40 degrees and out again", flying(80, 300), 7, 0.5, (c, t) -> { c.throttle = 0.4; aim(c, 0, t < 3 ? -40 : 10); });
		run("hold", m, 6, 2, (c, t) -> { c.throttle = 0.45; c.gearDown = false; c.hold = true; }, x -> false);
		FlightModel s = flying(60, 260);
		run("stall: no thrust, nose held up", s, 24, 2, (c, t) -> { c.throttle = t > 14 ? 1 : 0; c.gearDown = false; aim(c, 0, t > 13 ? -10 : 18); }, x -> false);
		byHand("roll key held for a second and a half", flying(75, 200), 60, 4, t -> new double[] {0, 0, t < 30 ? 1 : 0, 0, 0.6});
		byHand("a loop: pull key held", flying(80, 150), 200, 8, t -> new double[] {0, 0, 0, t < 170 ? 1 : 0, 1});
		byHand("straight up", flying(90, 60), 220, 10, t -> new double[] {0, 0, 0, t < 22 ? 1 : 0, 1});
		FlightModel l = flying(50, 60);
		l.gear = 1;
		l.z = -620;
		run("landing on a runway that starts at z = 0", l, 60, 2, (c, t) -> {
			double h = height(l), d = Math.max(30, 40 - l.z), slope = -Math.toDegrees(Math.atan2(h, d));
			boolean down = l.wheelsOnGround > 1;
			c.gearDown = true;
			c.throttle = down || h < 4 ? 0 : Math.clamp(0.24 + (43 - l.airspeed) * 0.06, 0, 1);
			aim(c, 0, down ? 0 : h < 6 ? -1.2 : slope);
			c.brake = down;
		}, x -> x.airspeed < 0.05 && x.wheelsOnGround > 1);
		FlightModel taxi = parked();
		run("taxi turn", taxi, 14, 2, (c, t) -> { c.throttle = taxi.airspeed < 6 ? 0.2 : 0; aim(c, 90, 0); }, x -> false);
	}
}
