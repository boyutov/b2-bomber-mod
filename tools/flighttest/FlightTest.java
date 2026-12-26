import io.github.boyutov.b2.flight.FlightModel;
import java.util.function.*;

/**
 * Runs the flight physics without the game: take-off, climb, turns, stall, landing, engine loss, crash.
 * <pre>
 * javac -d out src/main/java/io/github/boyutov/b2/flight/{FlightModel,Airframe,Vectors,Aerobatics}.java tools/flighttest/FlightTest.java
 * java -cp out FlightTest
 * </pre>
 */
public class FlightTest {
	static final FlightModel.Terrain FLAT = new FlightModel.Terrain() {
		public double surface(double x, double yTop, double z, double depth) { return 64 <= yTop && 64 >= yTop - depth ? 64 : NONE; }
		public boolean solid(double x, double y, double z) { return y < 64; }
	};
	static FlightModel parked() { FlightModel m = new FlightModel(); m.setAttitude(0, 0, 0); m.y = 64 + FlightModel.CG_HEIGHT; return m; }
	static FlightModel flying(double v, double h) { FlightModel m = parked(); m.y += h; m.vz = v; m.gear = 0; m.power = .45; m.setAttitude(0, Math.toRadians(3), 0); return m; }
	static void aim(FlightModel.Controls c, double yawDeg, double pitchDeg) { double y = Math.toRadians(yawDeg), p = Math.toRadians(pitchDeg); c.aimX = -Math.sin(y) * Math.cos(p); c.aimZ = Math.cos(y) * Math.cos(p); c.aimY = Math.sin(p); }
	static boolean quiet = true;
	static void row(FlightModel m, double t) {
		if (quiet) return;
		System.out.printf("%6.1fs  z %7.1f x %7.1f h %6.1f  V %5.1f  vy %5.1f  pitch %5.1f roll %6.1f hdg %6.1f  aoa %5.1f  n %4.2f  pw %.2f wheels %d%s%n", t, m.z, m.x, m.y - 64 - FlightModel.CG_HEIGHT, m.airspeed, m.vy, Math.toDegrees(m.pitch()), Math.toDegrees(m.roll()), Math.toDegrees(m.heading()), Math.toDegrees(m.alpha), m.loadFactor, m.power, m.wheelsOnGround, (m.stalled ? " STALL" : "") + (m.wheelImpact > .3 ? String.format(" wheel %.1f", m.wheelImpact) : "") + (m.hullImpact > 0 ? String.format(" HULL %.1f @%d", m.hullImpact, m.hullPoint) : ""));
	}
	static void run(String name, FlightModel m, FlightModel.Terrain w, double seconds, double every, BiConsumer<FlightModel.Controls, Double> pilot, Predicate<FlightModel> stop) {
		System.out.println("== " + name); FlightModel.Controls c = new FlightModel.Controls(); double wi = 0, hi = 0, off = Double.NaN, on = Double.NaN, top = 0; boolean was = m.wheelsOnGround > 0;
		for (int i = 0; i <= seconds * 20; i++) { double t = i / 20.0; pilot.accept(c, t); m.tick(c, w); wi = Math.max(wi, m.wheelImpact); hi = Math.max(hi, m.hullImpact); boolean now = m.wheelsOnGround > 0; if (was && !now && Double.isNaN(off)) off = m.z; if (!was && now && Double.isNaN(on) && i > 3) on = m.z; was = now; top = Math.max(top, m.y - 64 - FlightModel.CG_HEIGHT); if (i % (int) (every * 20) == 0) row(m, t); if (stop.test(m)) { quiet = false; row(m, t); quiet = true; break; } if (i == (int) (seconds * 20)) { quiet = false; row(m, t); quiet = true; } }
		System.out.printf("   wheel %.1f hull %.1f  lift-off z %.0f  touch-down z %.0f  highest %.1f%n", wi, hi, off, on, top);
	}
	public static void main(String[] a) {
		run("standing still, engines idle", parked(), FLAT, 6, 2, (c, t) -> { c.throttle = 0; aim(c, 0, 0); }, m -> false);
		FlightModel m = parked();
		run("take-off, look 8 degrees up from 28 m/s, gear up at 15 m", m, FLAT, 30, 2.5, (c, t) -> { c.throttle = 1; aim(c, 0, m.airspeed > 26 ? 10 : 0); c.gearDown = m.y - 64 < 18 && t < 30; }, x -> false);
		run("level cruise, full throttle", m, FLAT, 60, 15, (c, t) -> { c.throttle = 1; c.gearDown = false; aim(c, 0, 0); }, x -> false);
		run("turn right 90 degrees", m, FLAT, 24, 2, (c, t) -> { c.throttle = .6; c.gearDown = false; aim(c, 90, 0); }, x -> false);
		run("turn back 180 degrees", m, FLAT, 36, 3, (c, t) -> { c.throttle = .6; c.gearDown = false; aim(c, -90, 0); }, x -> false);
		run("autopilot hold", m, FLAT, 20, 5, (c, t) -> { c.throttle = .55; c.gearDown = false; c.hold = true; }, x -> false);
		FlightModel s = flying(45, 150);
		run("stall: throttle closed, hold the nose up", s, FLAT, 40, 5, (c, t) -> { c.throttle = t > 26 ? 1 : 0; c.gearDown = false; aim(c, 0, t > 24 ? -8 : 16); }, x -> false);
		FlightModel l = flying(38, 62); l.gear = 1; l.z = -650;
		run("landing on a runway that starts at z = 0", l, FLAT, 60, 2.5, (c, t) -> { double h = l.y - 64 - FlightModel.CG_HEIGHT; boolean down = l.wheelsOnGround > 1; c.gearDown = true;
			double d = Math.max(30, 40 - l.z); double slope = -Math.toDegrees(Math.atan2(h, d)); c.throttle = down || h < 5 ? 0 : FlightClamp.c(.32 + (34 - l.airspeed) * .06, 0, 1);
			aim(c, 0, down ? 0 : h < 7 ? -1.6 : slope); c.brake = down; }, x -> x.airspeed < .05 && x.wheelsOnGround > 1);
		FlightModel h = flying(34, 30); h.gear = 1;
		run("hard landing: dive at the ground 12 degrees, no flare", h, FLAT, 12, 1, (c, t) -> { c.throttle = .3; aim(c, 0, -12); }, x -> false);
		FlightModel e = flying(45, 100);
		run("left engine lost", e, FLAT, 20, 4, (c, t) -> { e.engineLeft = 0; e.authority = .7; c.throttle = 1; c.gearDown = false; aim(c, 0, 2); }, x -> false);
		FlightModel d = flying(48, 160);
		for (int k = 0; k < 2; k++) {
			FlightModel w = flying(48, 95); double torn = k == 0 ? .45 : .75;
			run("half a circle with a torn wing, " + torn + " of it left", w, FLAT, 40, 4, (c, t) -> { w.wingRight = torn; w.wingLeft = .95; w.authority = .85; c.throttle = .85; c.gearDown = false; aim(c, t < 1 ? 0 : 170, 0); }, x -> x.hullImpact > 0);
		}
		run("control lost", d, FLAT, 25, 1.5, (c, t) -> { d.authority = 0; d.engineLeft = d.engineRight = 0; d.wingLeft = .7; c.gearDown = false; aim(c, 0, 5); }, x -> x.hullImpact > 0);
		FlightModel.Terrain bumps = new FlightModel.Terrain() {
			double top(double x, double z) { long k = Math.floorDiv((long) Math.floor(z), 7L); return 64 + ((k * 2654435761L >> 7 & 3) == 0 && z > 12 ? 1 : 0); }
			public double surface(double x, double yTop, double z, double depth) { double t = top(x, z); return t <= yTop && t >= yTop - depth ? t : NONE; }
			public boolean solid(double x, double y, double z) { return y < top(x, z); } };
		for (double speed : new double[] {4, 8, 12, 18, 26}) {
			FlightModel w = parked();
			run("over one-block steps at " + speed + " m/s", w, bumps, 24, 2, (c, t) -> { c.throttle = w.airspeed < speed ? .5 : 0; aim(c, 0, 0); }, x -> false);
		}
		FlightModel tx = parked();
		run("taxi turn", tx, FLAT, 30, 3, (c, t) -> { c.throttle = tx.airspeed < 5 ? .35 : 0; aim(c, 90, 0); }, x -> false);
		FlightModel cl = flying(45, 20);
		FlightModel.Terrain cliff = new FlightModel.Terrain() {
			public double surface(double x, double yTop, double z, double depth) { double t = z > 60 ? 130 : 64; return t <= yTop && t >= yTop - depth ? t : NONE; }
			public boolean solid(double x, double y, double z) { return y < (z > 60 ? 130 : 64); } };
		run("into a cliff", cl, cliff, 6, .5, (c, t) -> { c.throttle = .5; c.gearDown = false; aim(c, 0, 0); }, x -> x.hullImpact > 5);
		long t0 = System.nanoTime(); FlightModel b = flying(45, 100); FlightModel.Controls c = new FlightModel.Controls(); aim(c, 40, 3); c.throttle = .6; for (int i = 0; i < 20000; i++) b.tick(c, FLAT); System.out.printf("one tick costs %.1f microseconds%n", (System.nanoTime() - t0) / 20000 / 1e3);
	}
	static class FlightClamp { static double c(double v, double a, double b) { return Math.max(a, Math.min(b, v)); } }
}
