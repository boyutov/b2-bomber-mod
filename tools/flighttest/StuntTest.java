import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.Airframe;
import io.github.boyutov.b2.flight.FlightModel;
import java.util.Locale;
import java.util.Random;

/**
 * Flies the tricks without the game: what thrust, nose and roll keys do, the ready-made figures of the training opponent,
 * and a pilot who moves mouse and keys at random close to the ground.
 * <pre>
 * javac -d out src/main/java/io/github/boyutov/b2/flight/{FlightModel,Airframe,Vectors,Aerobatics}.java tools/flighttest/StuntTest.java
 * java -cp out StuntTest
 * </pre>
 */
public class StuntTest {
	static final double[] SKY = {0, 1, 0};
	static final FlightModel.Terrain AIR = new FlightModel.Terrain() {
		public double surface(double x, double yTop, double z, double depth) { return NONE; }
		public boolean solid(double x, double y, double z) { return false; }
	};
	/** Nose, tail, wing tips and belly. */
	static final double[][] CORNERS = {{0, 0, -10}, {0, 0, 11}, {26, 0, 8}, {-26, 0, 8}, {0, -2, 0}}, SMALL = {{0, 0, -12}, {0, 0, 9}, {7, 0, 4}, {-7, 0, 4}, {0, -2, 0}};

	/** Mouse (degrees per tick up and right), roll key, pull key, thrust. */
	record Hand(double up, double right, double roll, boolean pull, double thrust) {
	}

	interface Pilot {
		Hand at(int tick);
	}

	static FlightModel flying(double speed, double y) {
		FlightModel m = new FlightModel();
		m.y = y;
		m.vz = speed;
		m.gear = 0;
		m.power = 0.5;
		m.setAttitude(0, Math.toRadians(4), 0);
		return m;
	}

	static void byHand(String name, int ticks, int every, Pilot pilot) {
		System.out.println("== " + name);
		FlightModel m = flying(47, 220);
		Aerobatics wish = new Aerobatics();
		FlightModel.Controls c = new FlightModel.Controls();
		c.gearDown = false;
		wish.byHand(m, m.path(), SKY);
		for (int t = 0; t <= ticks; t++) {
			Hand h = pilot.at(t);
			if (h.up != 0 || h.right != 0) wish.look(Math.toRadians(h.up), Math.toRadians(h.right));
			c.throttle = h.thrust;
			c.brake = false;
			wish.tick(m, c, h.roll, h.pull);
			m.tick(c, AIR);
			if (t % every != 0) continue;
			double[] path = m.path(), roof = m.axis(1), wing = m.axis(0);
			System.out.printf(Locale.ROOT, "%5.1f s  y %5.0f  V %4.1f  path %+4.0f deg  heading %+5.0f  roof %+5.2f  right wing %+5.2f  n %+4.1f%s%n", t / 20.0, m.y, m.airspeed, Math.toDegrees(Math.asin(path[1])),
					Math.toDegrees(Math.atan2(-path[0], path[2])), roof[1], wing[1], m.loadFactor, wish.ordinary(m) ? "  back to normal flight" : "");
		}
	}

	static void figure(Aerobatics.Figure figure, double speed) {
		FlightModel m = flying(speed, 200);
		Aerobatics wish = new Aerobatics();
		FlightModel.Controls c = new FlightModel.Controls();
		c.gearDown = false;
		wish.fly(m, figure);
		double low = 0, high = 0, load = 0;
		int t = 0;
		for (; wish.active() && t < 700; t++) {
			wish.tick(m, c, 0, false);
			m.tick(c, AIR);
			low = Math.min(low, m.y - 200);
			high = Math.max(high, m.y - 200);
			load = Math.max(load, m.loadFactor);
		}
		System.out.printf(Locale.ROOT, "%-10s from %2.0f m/s: %4.1f s, height %+4.0f to %+4.0f, ends at %+4.0f with %2.0f m/s, load up to %.1f%n", figure, speed, t / 20.0, low, high, m.y - 200, m.airspeed, load);
	}

	/** One roll key for some time and then the other one at once: the aircraft must turn back, whether the wings rock or the pilot rolls the other way. */
	static void otherWay(Airframe frame) {
		int wrong = 0, tried = 0;
		double widest = 0;
		for (int first = 1; first < 40; first++) {
			for (int second = 12; second < 24; second += 4) {
				FlightModel m = flying(frame == Airframe.BOMBER ? 50 : 80, 200);
				m.frame = frame;
				Aerobatics wish = new Aerobatics();
				FlightModel.Controls c = new FlightModel.Controls();
				c.gearDown = false;
				wish.byHand(m, m.path(), SKY);
				double least = Double.MAX_VALUE, turned = 0;
				for (int t = 0; t < first + second; t++) {
					c.throttle = 0.6;
					wish.tick(m, c, t < first ? -1 : 1, false);
					double before = bank(m);
					m.tick(c, AIR);
					turned += Math.IEEEremainder(bank(m) - before, 2 * Math.PI);
					least = Math.min(least, turned);
				}
				tried++;
				// a quick roll does not stop at once, but it must not go round because of the other key
				if (turned < least + 0.02) wrong++;
				if (first <= 4) widest = Math.max(widest, -least);
			}
		}
		System.out.printf(Locale.ROOT, "%s: %d times the other roll key at once, %d times the wrong way, a short touch banks up to %.0f degrees%n", name(frame), tried, wrong, Math.toDegrees(widest));
	}

	static String name(Airframe frame) {
		return frame == Airframe.BOMBER ? "bomber" : frame == Airframe.FIGHTER ? "fighter" : "Su-57";
	}

	/** The cobra from every speed: how high it climbs, how slow it gets, how long it takes until the nose is back. */
	static void cobras() {
		Aerobatics.Ground ground = (x, z) -> 0;
		for (double climb = -15; climb <= 25; climb += 20) {
			for (double speed = 40; speed < 108; speed += 16) {
				for (int held = 8; held <= 70; held += 31) {
					FlightModel m = flying(speed, 200);
					m.frame = Airframe.SUKHOI;
					m.vy = speed * Math.sin(Math.toRadians(climb));
					m.vz = speed * Math.cos(Math.toRadians(climb));
					m.setAttitude(0, Math.toRadians(climb + 2), 0);
					Aerobatics wish = new Aerobatics();
					FlightModel.Controls c = new FlightModel.Controls();
					c.gearDown = false;
					wish.byHand(m, m.path(), SKY);
					for (int t = 0; t < 6; t++) {
						c.throttle = 0.6;
						wish.tick(m, c, 0, false);
						m.tick(c, AIR);
					}
					if (!Aerobatics.mayRear(m, ground)) {
						System.out.printf(Locale.ROOT, "cobra from %2.0f m/s, %+3.0f deg: not possible%n", speed, climb);
						break;
					}
					wish.rear();
					double most = 0, slowest = speed, wing = 0, before = m.y, away = 0;
					double[] way = m.path();
					int t = 0;
					for (; t < 200 && (t < held || wish.rearing()); t++) {
						c.throttle = 1;
						c.brake = t < held;
						wish.tick(m, c, 0, false);
						m.tick(c, AIR);
						most = Math.max(most, m.alpha);
						slowest = Math.min(slowest, m.airspeed);
						wing = Math.max(wing, Math.abs(m.axis(0)[1]));
						away = Math.max(away, Math.acos(Math.min(1, m.path()[0] * way[0] + m.path()[1] * way[1] + m.path()[2] * way[2])));
					}
					System.out.printf(Locale.ROOT, "cobra from %2.0f m/s, %+3.0f deg, key for %3.1f s: nose up to %3.0f deg from the path, down to %2.0f m/s, over after %3.1f s, height %+4.0f, path turns by %2.0f deg, wings %2.0f deg%n", speed, climb, held / 20.0,
							Math.toDegrees(most), slowest, t / 20.0, m.y - before, Math.toDegrees(away), Math.toDegrees(Math.asin(wing)));
				}
			}
		}
	}

	static double bank(FlightModel m) {
		return Math.atan2(-m.axis(0)[1], m.axis(1)[1]);
	}

	/** Rolls broken off at every moment, as the wheels or the ground do it. The next figure must know nothing of them. */
	static void brokenOff() {
		double worst = 0;
		int tried = 0;
		for (int side = -1; side <= 1; side += 2) {
			for (int held = 1; held < 130; held += 3) {
				for (int later = 0; later < 40; later += 13) {
					FlightModel m = flying(47, 400);
					Aerobatics wish = new Aerobatics();
					FlightModel.Controls c = new FlightModel.Controls();
					c.gearDown = false;
					c.throttle = 0.7;
					wish.byHand(m, m.path(), SKY);
					for (int t = 0; t < held + later; t++) {
						wish.tick(m, c, t < held ? side : 0, false);
						m.tick(c, AIR);
					}
					wish.level(m, 0);
					for (int t = 0; t < 300 && wish.active(); t++) {
						wish.tick(m, c, 0, false);
						m.tick(c, AIR);
					}
					wish.byHand(m, m.path(), SKY);
					for (int t = 0; t < 40; t++) {
						c.throttle = 1;
						wish.tick(m, c, 0, true);
						m.tick(c, AIR);
						if (t > 10) worst = Math.max(worst, Math.abs(m.axis(0)[1]));
					}
					tried++;
				}
			}
		}
		System.out.printf(Locale.ROOT, "%d rolls broken off, then nose up: wings at most %.0f degrees from level%n", tried, Math.toDegrees(Math.asin(worst)));
	}

	/** Twenty seconds each; the aircraft has to keep itself out of the ground. */
	static void wild(Airframe frame, double hills, int flights) {
		Aerobatics.Ground ground = (x, z) -> 64 + hills * (Math.sin(x / 61) * Math.cos(z / 47) + 0.5 * Math.sin(x / 23 + z / 31));
		Random r = new Random(5);
		int crashes = 0, saves = 0, cobras = 0;
		boolean small = frame != Airframe.BOMBER;
		for (int i = 0; i < flights; i++) {
			FlightModel m = flying((35 + r.nextDouble() * 25) * (small ? 1.5 : 1), 94 + hills * 1.5 + r.nextDouble() * 160);
			m.frame = frame;
			m.x = r.nextDouble() * 1000;
			m.z = r.nextDouble() * 1000;
			Aerobatics wish = new Aerobatics();
			FlightModel.Controls c = new FlightModel.Controls();
			c.gearDown = false;
			wish.byHand(m, m.path(), SKY);
			Hand h = null;
			for (int t = 0; t < 400; t++) {
				if (t % 20 == 0) h = new Hand((r.nextDouble() - 0.5) * 9, (r.nextDouble() - 0.5) * 9, r.nextInt(3) - 1, r.nextInt(4) == 0, r.nextDouble());
				if (!wish.active()) wish.byHand(m, m.path(), SKY);
				wish.look(Math.toRadians(h.up), Math.toRadians(h.right));
				c.brake = small && h.thrust < 0.5;
				if (c.brake && h.pull && !wish.rearing() && Aerobatics.mayRear(m, ground)) {
					wish.rear();
					cobras++;
				}
				if (wish.guard(m, ground)) saves++;
				c.throttle = h.thrust;
				wish.tick(m, c, h.roll, h.pull);
				m.tick(c, AIR);
				double[] wing = m.axis(0), roof = m.axis(1), nose = m.axis(2);
				double room = 1e9;
				for (double[] p : small ? SMALL : CORNERS) {
					double x = m.x + wing[0] * p[0] + roof[0] * p[1] - nose[0] * p[2], y = m.y + wing[1] * p[0] + roof[1] * p[1] - nose[1] * p[2], z = m.z + wing[2] * p[0] + roof[2] * p[1] - nose[2] * p[2];
					room = Math.min(room, y - ground.height(x, z));
				}
				if (!(room >= 0)) {
					crashes++;
					break;
				}
			}
		}
		System.out.printf("hills of %2.0f m: %d wild flights, taken over %d times, touched the ground %d times%s%n", hills * 1.5, flights, saves, crashes, small ? ", " + name(frame) + (cobras > 0 ? ", cobras " + cobras : "") : "");
	}

	public static void main(String[] args) {
		byHand("thrust and nose up until vertical, then let go", 120, 10, t -> new Hand(0, 0, 0, t < 46, 1));
		byHand("thrust and nose up without end: loops", 240, 12, t -> new Hand(0, 0, 0, true, 1));
		byHand("the same with the mouse", 240, 12, t -> new Hand(2.4, 0, 0, false, 1));
		byHand("nose up, let go upside down: rolls upright by itself", 150, 10, t -> new Hand(0, 0, 0, t < 74, 1));
		byHand("roll key for one turn", 90, 6, t -> new Hand(0, 0, t < 56 ? 1 : 0, false, 0.6));
		byHand("a quarter of a roll, later the mouse", 130, 10, t -> new Hand(t > 80 && t < 86 ? 1.5 : 0, 0, t < 13 ? 1 : 0, false, 0.6));
		byHand("a quarter of a roll and nose up: hard turn", 120, 10, t -> new Hand(0, 0, t < 13 ? 1 : 0, t > 18, 1));
		byHand("nose up without thrust: falls and catches itself", 220, 12, t -> new Hand(0, 0, 0, t < 46, 0));
		System.out.println("== figures of the training opponent");
		for (Aerobatics.Figure f : Aerobatics.Figure.values()) for (double speed : new double[] {32, 45, 60}) figure(f, speed);
		brokenOff();
		otherWay(Airframe.BOMBER);
		otherWay(Airframe.FIGHTER);
		System.out.println("== close to the ground");
		for (double hills : new double[] {0, 14, 30}) wild(Airframe.BOMBER, hills, 500);
		for (Airframe frame : new Airframe[] {Airframe.FIGHTER, Airframe.SUKHOI}) for (double hills : new double[] {0, 14, 30}) wild(frame, hills, 500);
		System.out.println("== the nose across the path");
		otherWay(Airframe.SUKHOI);
		cobras();
	}
}
