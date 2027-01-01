package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.client.fx.Effects;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.flight.Aerobatics;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.story.land.Skala;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Turns keys and the mouse into controls, runs the physics of the own aircraft and lets the cockpit voice comment on it. */
public final class PilotController {
	private static final FlightModel.Controls CONTROLS = new FlightModel.Controls();
	private static int current = -1, moves;
	public static float throttle;
	private static boolean gearDown, bayOpen, looking;
	private static float lookYaw, lookPitch;
	private static Vec3 aim = new Vec3(0, 0, 1);
	private static int dropPause, rocketPause, decoyPause, ticks, tilted, both;
	/** The roll keys as normal flight gets them, -1 left to 1 right: they come and go gently. And ticks since they were let go. */
	private static float eased;
	private static int still = 100;
	/** They have turned the aircraft in normal flight, and it has not come to rest yet. */
	private static boolean turning;
	/** Room for hills and trees that nobody has told about, blocks. */
	private static final double CLEARANCE = 32;
	/** The game still showed its loading screen in the last tick. */
	private static boolean loading;
	/** The course on which the aircraft flies by itself while the pilot watches a scene, degrees, or NaN. */
	private static float course = Float.NaN;
	/** Ground speed is held back because the world ahead is not loaded yet and may be in the way. */
	public static boolean waiting;
	/** -1 unknown, 0 rough, 1 flat: the ground where the aircraft would touch down. */
	public static int landing = -1;
	public static int unevenness;
	/** Ticks for which the leave key has been held in the air. */
	public static int leaving;

	private static float hull = 100, engineLeft = 1, engineRight = 1, gear, bay;
	private static boolean dying, broken;

	private PilotController() {
	}

	/** Direction the pilot wants to fly to. */
	public static Vec3 aim() {
		return Stunts.active() ? Stunts.aim() : aim;
	}

	public static void reset() {
		current = -1;
		throttle = 0;
		landing = -1;
		leaving = 0;
		waiting = loading = false;
		Stunts.reset();
		Gun.reset();
		Cruise.stop();
		Signals.reset();
	}

	/** Called for every tick of the aircraft that the local player flies. */
	public static void fly(B2Entity a) {
		Minecraft game = Minecraft.getInstance();
		LocalPlayer player = game.player;
		if (player == null) return;
		FlightModel f = a.flight;
		if (current != a.getId() || moves != a.moves() || !a.ready()) begin(a, player);
		if (game.screen instanceof LevelLoadingScreen || Stage.held()) {
			// nobody can see where he flies yet, and the world would never be ready around somebody who is already somewhere else
			loading = true;
			ClientPlayNetworking.send(a.report(0));
			return;
		}
		if (loading) {
			loading = false;
			Sight.turn(player, a.getYRot(), 0);
			aim = player.getViewVector(1);
		}
		ticks++;
		Options o = game.options;
		boolean ground = f.onGround, alone = Stage.scene();
		if (alone) lookAfter(a, player, ground);
		else course = Float.NaN;

		// wheels up and in the air nothing is forbidden
		boolean clean = !ground && !gearDown && a.gear == 1 && !Sight.active() && !a.has(B2Entity.DYING);
		// a short touch of both keys is only a hand that comes from the one to the other
		both = !alone && o.keyUp.isDown() && o.keyDown.isDown() && !ground ? both + 1 : 0;
		boolean pull = both >= 5 && clean;
		CONTROLS.brake = thrust(a, o, ground, alone);
		int roll = alone ? 0 : (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0);
		still = roll == 0 ? still + 1 : 0;
		eased = Mth.approach(eased, roll, roll * eased < 0 ? 0.2F : roll == 0 ? 0.12F : ground ? 0.16F : 0.055F);
		CONTROLS.roll = eased * Math.abs(eased) * (3 - 2 * Math.abs(eased));
		CONTROLS.calm = still > 30 ? 0 : f.frame.keyRoll * (roll != 0 ? 1 : 0.6 + 0.05 * still);
		while (Keys.GEAR.consumeClick()) {
			if (ground || a.has(B2Entity.GEAR_BROKEN)) {
				Audio.play("beep", player.position(), 1, 0.7F, 0);
				continue;
			}
			gearDown = !gearDown;
			if (gearDown) {
				Stunts.finish(a);
				Signals.wheels(a);
			}
		}
		while (Keys.BAY.consumeClick()) {
			// nothing may hang out of the aircraft while it stands on its head
			if (Stunts.active() && a.hasBay()) Audio.play("beep", player.position(), 1, 0.7F, 0);
			else bayOpen = !bayOpen;
		}
		while (Keys.SIGHT.consumeClick()) {
			Stunts.finish(a);
			Sight.toggle(player, a);
		}
		Head.lock(player, a);
		while (Keys.ROCKET.consumeClick()) shoot(a, player);
		while (Keys.DECOYS.consumeClick()) decoys(a);

		// a pilot who wants more than the wheels allow
		tilted = !ground && gearDown && (roll != 0 || player.getXRot() < -45) && height(a) > 25 ? tilted + 1 : 0;
		if (tilted % 100 == 14) player.displayClientMessage(Component.translatable("b2.message.wheels_first", Keys.GEAR.getTranslatedKeyMessage()), true);
		boolean nimble = f.frame.nimble();
		if (nimble && clean) Stunts.save(a, player);
		boolean stunts = Stunts.begin(a, player, clean, roll, pull, !alone && Keys.LOOK.isDown(), !alone && o.keyJump.isDown()), look = !alone && Keys.LOOK.isDown() && !stunts;
		if (look) lookAround(player);
		else if (looking && !Sight.active()) Sight.turn(player, lookYaw, lookPitch);
		looking = look;
		if (!look && !stunts && !Sight.active()) aim = player.getViewVector(1);
		// the mouse belongs to the targeting pod: the keys turn the aircraft without losing height
		if (Sight.active()) aim = Vec3.directionFromRotation(0, a.getYRot());
		CONTROLS.free = false;
		CONTROLS.hold = Sight.active() && eased == 0 && !ground;
		CONTROLS.aimX = aim.x;
		CONTROLS.aimY = aim.y;
		CONTROLS.aimZ = aim.z;
		CONTROLS.throttle = throttle;
		if (stunts) {
			if (a.hasBay()) bayOpen = false;
			Stunts.controls(a, CONTROLS, roll, pull);
			eased = 0;
		} else if (nimble && !ground && !gearDown && eased == 0 && !CONTROLS.hold && !a.has(B2Entity.DYING)) {
			// this one needs no limits: the shortest turn to where the pilot looks
			Aerobatics.turn(f, CONTROLS, new double[] {aim.x, aim.y, aim.z});
		}
		CONTROLS.gearDown = gearDown;
		CONTROLS.bayOpen = bayOpen && a.hasBay();

		// do not run into land that has not arrived yet: slow down for it unless it is far below, but never on the way up or down in a figure, where every bit of speed counts
		double speed = f.airspeed;
		boolean steep = stunts && (pull || Stunts.levelling() || Math.abs(f.path()[1]) > 0.3);
		waiting = !ground && speed > 31 && !steep && !clear(a, f, nimble ? 1.35 : stunts ? 1.5 : 2.3);
		if (waiting) {
			double k = clear(a, f, nimble ? 0.9 : 1.1) ? 0.992 : 0.97;
			if (speed * k > f.frame.stall * 1.16) {
				f.vx *= k;
				f.vz *= k;
			}
			CONTROLS.throttle = Math.min(CONTROLS.throttle, 0.45);
		}

		a.damageToFlight();
		double course = f.heading();
		// low above land that is not there: nothing moves until it has come, or the aircraft would end up inside a hill
		if (ground || clear(a, f, 0)) f.tick(CONTROLS, a.terrain);
		else waiting = true;
		takeAlong(a, f, course, !stunts && !Sight.active());
		boolean trigger = !alone && o.keyAttack.isDown() && a.maxRounds() > 0 && !bayOpen && !f.onGround && !a.has(B2Entity.DYING);
		int flags = (gearDown ? B2Entity.GEAR : 0) | (bayOpen ? B2Entity.BAY : 0) | (CONTROLS.brake ? B2Entity.BRAKE : 0) | (f.power > 0.02 || throttle > 0 ? B2Entity.ENGINES : 0) | (f.onGround ? B2Entity.GROUND : 0) | (f.stalled ? B2Entity.STALL : 0) | (stunts ? B2Entity.STUNT : 0) | (trigger && a.rounds() > 0 ? B2Entity.FIRE : 0) | (f.chute > 0 ? B2Entity.CHUTE : 0) | (Cruise.beside() ? B2Entity.BESIDE : 0);
		a.flown(flags);
		Stunts.follow(a, player, roll != 0 || pull);
		if (stunts && !Stunts.active() && !Sight.active()) aim = player.getViewVector(1);
		Signals.watch(a);
		ClientPlayNetworking.send(a.report(Gun.tick(a, player, Sight.active() || Stunts.active() && !Stunts.steering() ? null : aim(), trigger)));

		if (f.wheelImpact > 3) Effects.addShake((float) f.wheelImpact * 0.09F);
		if (f.hullImpact > 1) Effects.addShake((float) f.hullImpact * 0.06F);
		if (f.stalled) Effects.addShake(0.05F);
		leaving = !alone && (player.isShiftKeyDown() || o.keyShift.isDown()) ? leaving + 1 : 0;

		if (dropPause > 0) dropPause--;
		if (rocketPause > 0) rocketPause--;
		if (decoyPause > 0) decoyPause--;
		if (!alone && o.keyAttack.isDown() && dropPause == 0 && (bayOpen || a.maxRounds() == 0)) drop(a, player);
		Sight.tick(player, a);
		if (ticks % 10 == 0) surveyLanding(a, f);
		warn(a, f);
	}

	/**
	 * The roll keys turn the view of the pilot together with the aircraft. When they are let go, it levels its wings and flies on where it
	 * points, instead of turning back at once to where the pilot looked before.
	 */
	private static void takeAlong(B2Entity a, FlightModel f, double before, boolean normal) {
		double now = f.heading(), turned = Math.IEEEremainder(now - before, 2 * Math.PI), off = Math.IEEEremainder(Math.atan2(-aim.x, aim.z) - now, 2 * Math.PI);
		turning = normal && (eased != 0 || turning && still < 60 && (Math.abs(f.roll()) > 0.015 || Math.abs(turned) > 0.0006));
		// the mouse may still lead: only a nose that moves away from the aim takes it along
		if (!turning || turned * off >= 0) return;
		float along = (float) Math.toDegrees(Math.copySign(Math.min(Math.abs(turned), Math.abs(off)), turned));
		a.takenAlong = along;
		lookYaw += along;
		if (looking) aim = aim.yRot(-along * Mth.DEG_TO_RAD);
	}

	/**
	 * While its pilot watches a scene the aircraft flies on by itself: wings level, on its course, and up when it is low. What is pressed meanwhile counts for
	 * nothing. Whoever is after the bombers finds himself behind the next one afterwards.
	 */
	private static void lookAfter(B2Entity a, LocalPlayer player, boolean ground) {
		for (KeyMapping key : new KeyMapping[] {Keys.GEAR, Keys.BAY, Keys.SIGHT, Keys.ROCKET, Keys.DECOYS}) while (key.consumeClick()) { }
		if (ground) return;
		if (Stunts.active()) {
			if (!Stunts.levelling()) Stunts.finish(a);
			course = Float.NaN;
			return;
		}
		if (Float.isNaN(course)) {
			course = a.getYRot();
			looking = false;
		}
		float up = height(a) < 150 ? -12 : height(a) < 220 ? -4 : 0;
		Vec3 to = behind(a);
		if (to != null) {
			// no harder than a turn that he would fly himself
			course = a.getYRot() + Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - a.getYRot()), -50, 50);
			up = Math.min(up, Mth.clamp((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -15, 8));
		}
		Sight.turn(player, course, up);
	}

	/** The way to a place behind the next one of the bombers, or null when he is not after them. */
	private static @Nullable Vec3 behind(B2Entity a) {
		if (Stage.goal() == null || !Stage.goal().key().equals("bombers") || Minecraft.getInstance().level == null) return null;
		HeavyEntity next = null;
		for (Entity e : Minecraft.getInstance().level.entitiesForRendering())
			if (e instanceof HeavyEntity h && h.hostile() && !h.has(B2Entity.DYING) && h.getZ() > Skala.RUNWAY_NORTH + Skala.RUNWAY_LENGTH + 200 && (next == null || h.distanceToSqr(a) < next.distanceToSqr(a))) next = h;
		if (next == null) return null;
		Vec3 way = next.getDeltaMovement().multiply(1, 0, 1);
		if (way.lengthSqr() < 0.01) return null;
		way = way.normalize();
		Vec3 from = a.position().subtract(next.position()), right = new Vec3(-way.z, 0, way.x);
		// in front of it: past it, above it and at a distance; then to its tail, but not too close
		if (from.dot(way) > -250) return next.position().add(right.scale(from.dot(right) < 0 ? -240 : 240)).add(way.scale(-420)).add(0, 70, 0).subtract(a.position());
		return from.horizontalDistance() < 380 ? way.scale(400).add(0, 20 - from.y, 0) : next.position().subtract(way.scale(200)).add(0, 20, 0).subtract(a.position());
	}

	/** From now on the mouse only turns the head: the aircraft remembers where it was going. */
	static void lookAround(LocalPlayer player) {
		if (looking) return;
		looking = true;
		lookYaw = player.getYRot();
		lookPitch = player.getXRot();
	}

	private static void begin(B2Entity a, LocalPlayer player) {
		boolean again = current == a.getId() && moves == a.moves();
		current = a.getId();
		moves = a.moves();
		Stunts.reset();
		Cruise.stop();
		Signals.reset();
		eased = 0;
		turning = false;
		a.readyToFly();
		// the server knows the speed when the flight was begun by someone else or before the world was left
		Vec3 motion = a.getDeltaMovement().scale(20);
		a.flight.vx = motion.x;
		a.flight.vy = motion.y;
		a.flight.vz = motion.z;
		if (!again) throttle = a.has(B2Entity.GROUND) ? 0 : 0.5F;
		gearDown = a.has(B2Entity.GEAR);
		bayOpen = false;
		looking = false;
		ticks = 0;
		landing = -1;
		hull = a.hull();
		engineLeft = a.engine(true);
		engineRight = a.engine(false);
		dying = a.has(B2Entity.DYING);
		broken = a.has(B2Entity.GEAR_BROKEN);
		gear = a.gear;
		bay = a.bay;
		Sight.reset();
		Sight.turn(player, a.getYRot(), 0);
		aim = player.getViewVector(1);
		a.flight.onGround = a.has(B2Entity.GROUND);
	}

	/**
	 * One key speeds up, another one slows down. In the air the engines hold the speed when both are let go, on the ground the aircraft rolls out.
	 *
	 * @return whether the brakes are on
	 */
	private static boolean thrust(B2Entity a, Options o, boolean ground, boolean alone) {
		boolean faster = !alone && o.keyUp.isDown(), slower = !alone && (o.keyJump.isDown() || o.keyDown.isDown() && !faster);
		if (ground || a.has(B2Entity.DYING)) {
			Cruise.stop();
			throttle = Mth.approach(throttle, faster ? 1 : 0, faster ? 0.03F : 0.05F);
			return slower;
		}
		if (faster) {
			Cruise.stop();
			if (!slower) throttle = Math.min(1, throttle + 0.04F);
			return slower;
		}
		// the nose is up as a brake, and the engines only carry the weight
		if (Stunts.rearing()) return o.keyJump.isDown();
		if (slower) {
			// slower than this it would not fly any more
			if (a.flight.airspeed < Cruise.least(a) + 1) {
				throttle = Cruise.hold(a, Cruise.least(a));
				return false;
			}
			Cruise.stop();
			throttle = Math.max(0, throttle - 0.06F);
			return true;
		}
		throttle = Cruise.coast(a);
		return Cruise.brake();
	}

	/** Whether the aircraft can go where it will be then: the land is there, or known to be well below, or the aircraft is higher than land can be. */
	private static boolean clear(B2Entity a, FlightModel f, double seconds) {
		double x = a.getX() + f.vx * seconds, z = a.getZ() + f.vz * seconds;
		if (LevelTerrain.loaded(a.level(), Mth.floor(x), Mth.floor(z))) return true;
		double height = a.terrain.height(x, z), y = a.getY() + Math.min(0, f.vy) * seconds;
		return y > a.level().getMaxY() || height != FlightModel.Terrain.NONE && y > height + CLEARANCE;
	}

	private static void drop(B2Entity a, LocalPlayer player) {
		dropPause = 9;
		if (a.bombs() == 0) {
			Voice.say("no_bombs", 60, null);
			return;
		}
		if (a.bay < 0.9F && a.hasBay()) {
			player.displayClientMessage(Component.translatable("b2.message.open_bay", Keys.BAY.getTranslatedKeyMessage()), true);
			Audio.play("beep", player.position(), 1, 0.8F, 0);
			dropPause = 14;
			return;
		}
		if (a.has(B2Entity.GROUND) && !a.hasBay()) {
			Audio.play("beep", player.position(), 1, 0.8F, 0);
			return;
		}
		ClientPlayNetworking.send(Sight.drop());
		Voice.say("bomb_away", 70, null);
		Effects.addShake(0.12F);
	}

	private static void shoot(B2Entity a, LocalPlayer player) {
		if (rocketPause > 0 || a.has(B2Entity.DYING)) return;
		if (a.rockets() == 0) {
			Voice.say("no_rockets", 60, null);
			return;
		}
		rocketPause = 13;
		ActionPayload order = Sight.rocket(a);
		Vec3 target = Sight.target(1);
		if (target != null && order.action() == ActionPayload.ROCKET && order.target() < 0) player.displayClientMessage(Component.translatable(a.outOfReach(target) ? "b2.message.rocket_far" : "b2.message.rocket_straight"), true);
		ClientPlayNetworking.send(order);
		Voice.say("rocket_away", 20, null);
		Effects.addShake(0.3F);
	}

	private static void decoys(B2Entity a) {
		if (decoyPause > 0 || a.has(B2Entity.GROUND) || a.has(B2Entity.DYING)) return;
		if (a.decoys() == 0) {
			Voice.say("no_decoys", 60, null);
			return;
		}
		decoyPause = 19;
		ClientPlayNetworking.send(new ActionPayload(ActionPayload.DECOYS, 0, 0, 0, 0));
	}

	/** Looks at the strip ahead of the wheels when the gear is out. */
	private static void surveyLanding(B2Entity a, FlightModel f) {
		if (a.has(B2Entity.GROUND) || !a.has(B2Entity.GEAR)) {
			landing = -1;
			return;
		}
		double height = height(a);
		if (height > 90 || f.airspeed < 5 || f.vy > 0.5) {
			landing = -1;
			return;
		}
		double h = Math.max(1, Math.sqrt(f.vx * f.vx + f.vz * f.vz)), dx = f.vx / h, dz = f.vz / h, start = Math.min(170, height * h / Math.max(2.5, -f.vy));
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
		boolean water = false;
		for (int i = 0; i <= 100; i += 5) {
			for (int j = -7; j <= 7; j += 7) {
				int x = Mth.floor(a.getX() + dx * (start + i) - dz * j), z = Mth.floor(a.getZ() + dz * (start + i) + dx * j);
				if (!LevelTerrain.loaded(a.level(), x, z)) return;
				int y = a.level().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				low = Math.min(low, y);
				high = Math.max(high, y);
				water |= !a.level().getFluidState(new net.minecraft.core.BlockPos(x, y - 1, z)).isEmpty();
			}
		}
		unevenness = high - low;
		int result = water || unevenness > 2 ? 0 : 1;
		if (result != landing && height < 60) Voice.say(result == 1 ? "ground_ok" : "ground_bad", 260, null);
		landing = result;
	}

	public static double height(B2Entity a) {
		double ground = a.terrain.height(a.getX(), a.getZ());
		return a.getY() - (ground == FlightModel.Terrain.NONE ? a.level().getMinY() : ground);
	}

	private static void warn(B2Entity a, FlightModel f) {
		boolean ground = f.onGround;
		if (a.has(B2Entity.DYING)) {
			if (!dying) Voice.say("control_lost", 200, null);
			else if (ticks % 5 == 0) Voice.say("eject", 62, null);
			dying = true;
			return;
		}
		dying = false;
		float h = a.hull();
		if (a.engine(true) < 0.3F && engineLeft >= 0.3F) Voice.say("fire_left", 60, null);
		else if (a.engine(true) < 0.62F && engineLeft >= 0.62F) Voice.say("engine_left", 60, null);
		if (a.engine(false) < 0.3F && engineRight >= 0.3F) Voice.say("fire_right", 60, null);
		else if (a.engine(false) < 0.62F && engineRight >= 0.62F) Voice.say("engine_right", 60, null);
		if (h < 30 && hull >= 30) Voice.say("critical", 60, null);
		else if (h < hull - 4) Voice.say("damage", 160, null);
		if (h < hull - 0.5F) Effects.addShake(Math.min(1, (hull - h) * 0.06F));
		if (a.has(B2Entity.GEAR_BROKEN) && !broken) Voice.say("gear_broken", 60, null);
		broken = a.has(B2Entity.GEAR_BROKEN);
		engineLeft = a.engine(true);
		engineRight = a.engine(false);
		hull = h;
		if (a.gear == 0 && gear > 0) Voice.say("gear_down", 20, null);
		if (a.gear == 1 && gear < 1) Voice.say("gear_up", 20, null);
		if (a.bay == 1 && bay < 1) Voice.say(a.hasBay() ? "bay_open" : "bombs", 20, null);
		if (a.bay == 0 && bay > 0) Voice.say(a.hasBay() ? "bay_closed" : "cannon", 20, null);
		gear = a.gear;
		bay = a.bay;
		if (ground) {
			if (f.power > 0.1 && f.power < 0.13 && throttle > 0.1F) Voice.say("engines", 1200, null);
			return;
		}
		double height = height(a);
		if (f.stalled && !Stunts.rearing()) Voice.say("stall", 50, null);
		// in aerobatics everything else is meant to be so, and the ground is watched by the aircraft itself
		if (Stunts.active()) return;
		if (!f.stalled && f.airspeed < f.frame.stall * 1.14 && height > 7) Voice.say("low_speed", 90, null);
		if (Math.abs(f.roll()) > 1.1 && !f.frame.nimble()) Voice.say("bank", 90, null);
		boolean approach = a.has(B2Entity.GEAR) && f.vy > -6.5 && f.airspeed < f.frame.approach + 12;
		if (!approach && ticks % 3 == 0 && willHit(a, f)) Voice.say("pull_up", 42, null);
		if (!a.has(B2Entity.GEAR) && height < 45 && f.vy < -1 && f.airspeed < f.frame.approach + 9 && throttle < 0.45F) Voice.say("gear", 100, null);
	}

	/** Rising ground ahead, or a dive that ends in the ground within the next seconds. */
	private static boolean willHit(B2Entity a, FlightModel f) {
		if (f.airspeed < 15) return false;
		for (double t = 0.6; t < 4.4; t += 0.4) {
			double ground = a.terrain.height(a.getX() + f.vx * t, a.getZ() + f.vz * t);
			if (ground == FlightModel.Terrain.NONE) return false;
			if (a.getY() + f.vy * t < ground + 1) return ground > a.getY() - 1.5 || f.vy < -4;
		}
		return false;
	}
}
