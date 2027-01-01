package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.BombEntity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.net.RadarPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The targeting system: a stabilised camera under the nose, radar contacts, the locked target and the fall of the bombs. */
public final class Sight {
	private static final float[] ZOOM = {0, 46, 15};
	/** Aircraft within this distance come first when the pilot looks for a target. */
	private static final double NEAR = 500;
	/** Cosine of the angle around the cross within which a rocket finds an enemy by itself. */
	private static final double CONE = Math.cos(Math.toRadians(14));
	private static int mode;
	private static float keptYaw, keptPitch;
	private static CameraType keptView = CameraType.FIRST_PERSON;

	public static List<RadarPayload.Contact> contacts = List.of();
	private static int contactAge = 1000;

	private static int lockedId = -1;
	private static Vec3 lockedPoint;
	private static int lostFor;

	/** Where an unguided bomb dropped now would hit, or null. */
	public static Vec3 impact;
	public static float fallTime;
	/** A bomb dropped now can reach the locked target. */
	public static boolean inRange;
	/** The locked target is an aircraft in front of the own one: a rocket may go. And it is so near that it can hardly escape. */
	public static boolean rocketReady, rocketSure;
	/** The locked target stands on the ground, and a rocket can hit it from here. */
	public static boolean rocketReaches;
	/** About how long the rocket would fly to it, seconds. */
	public static double rocketTime;

	private Sight() {
	}

	public static boolean active() {
		return mode > 0;
	}

	/** Vertical field of view of the sight camera, degrees. */
	public static float zoom() {
		return ZOOM[mode];
	}

	public static void receive(RadarPayload payload) {
		boolean before = threat(), known = contactAge < 40;
		contacts = payload.contacts();
		contactAge = 0;
		if (known && !before && threat()) {
			Audio.play("ping", Minecraft.getInstance().player.position(), 1, 1, 0);
			Voice.say("contact", 900, null);
		}
	}

	/** An aircraft of the enemy or of the training. */
	private static boolean hostile(RadarPayload.Contact c) {
		return c.kind() == RadarPayload.FIGHTER || c.flies() && Minecraft.getInstance().level.getEntity(c.id()) instanceof B2Entity b && b.has(B2Entity.OPPONENT);
	}

	/** Whether an aircraft matters more than the buildings on the ground: friends only when they are near, enemies as far as the rockets of a fighter go. */
	private static boolean close(B2Entity own, RadarPayload.Contact c) {
		return c.flies() && c.distance(own.position()) < (hostile(c) && !own.hasBay() && own.rockets() > 0 ? B2Entity.LOCK : NEAR);
	}

	/** Something to be careful of: a fighter of the enemy anywhere, others only when they are near. */
	private static boolean threat() {
		Vec3 own = Minecraft.getInstance().player.position();
		for (RadarPayload.Contact c : contacts) if (c.kind() == RadarPayload.HOSTILE || c.kind() == RadarPayload.FIGHTER || c.flies() && c.distance(own) < NEAR) return true;
		return false;
	}

	public static void reset() {
		leave();
		contacts = List.of();
		contactAge = 1000;
		lockedId = -1;
		lockedPoint = null;
		impact = null;
		inRange = false;
		rocketReady = rocketSure = rocketReaches = false;
	}

	private static void leave() {
		if (mode > 0) Minecraft.getInstance().options.setCameraType(keptView);
		mode = 0;
	}

	public static void toggle(LocalPlayer player, B2Entity aircraft) {
		if (mode == 0) {
			keptView = Minecraft.getInstance().options.getCameraType();
			keptYaw = player.getYRot();
			keptPitch = player.getXRot();
			Vec3 target = target(1);
			Vec3 to = target != null ? target.subtract(eye(aircraft, 1)) : impact != null ? impact.subtract(eye(aircraft, 1)) : null;
			if (to != null) look(player, to);
			else turn(player, aircraft.getYRot(), 40);
		}
		if (mode == ZOOM.length - 1) {
			leave();
			turn(player, aircraft.getYRot(), Mth.clamp(keptPitch, -10, 10));
		} else {
			mode++;
		}
		Audio.play("switch", player.position(), 1, 1, 0);
	}

	/** The wheel changes between the two pictures. */
	static void closer(boolean closer) {
		int wish = closer ? ZOOM.length - 1 : 1;
		if (mode == wish) return;
		mode = wish;
		Audio.play("switch", Minecraft.getInstance().player.position(), 1, 1, 0);
	}

	private static void look(LocalPlayer player, Vec3 to) {
		turn(player, (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG), (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	static void turn(LocalPlayer player, float yaw, float pitch) {
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.yRotO = yaw;
		player.xRotO = pitch;
	}

	public static Vec3 eye(B2Entity aircraft, float partial) {
		return aircraft.toWorld(0, 1.3, -4.4, partial);
	}

	public static boolean locked() {
		return lockedId >= 0 || lockedPoint != null;
	}

	/** Position of the locked target, or null. */
	public static Vec3 target(float partial) {
		if (lockedId < 0) return lockedPoint;
		ClientLevel level = Minecraft.getInstance().level;
		Entity e = level == null ? null : level.getEntity(lockedId);
		if (e != null) return e.getPosition(partial).add(0, e.getBbHeight() * 0.5, 0);
		for (RadarPayload.Contact c : contacts) if (c.id() == lockedId) return new Vec3(c.x(), c.y() + 1, c.z());
		return lockedPoint;
	}

	public static int lockedId() {
		return lockedId;
	}

	public static boolean lockedAircraft() {
		if (lockedId < 0) return false;
		for (RadarPayload.Contact c : contacts) if (c.id() == lockedId) return c.flies();
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && level.getEntity(lockedId) instanceof B2Entity;
	}

	private static void lock(int id, Vec3 point) {
		lockedId = id;
		lockedPoint = point;
		lostFor = 0;
		inRange = false;
		rocketReady = rocketSure = rocketReaches = false;
		if (lockedAircraft()) ClientPlayNetworking.send(new ActionPayload(ActionPayload.AIMED, id, 0, 0, 0));
		Stage.deed(lockedAircraft() ? "lock" : "lock_ground");
		Audio.play("locked", Minecraft.getInstance().player.position(), 1, 1, 0);
		Voice.say("lock", 30, null);
	}

	private static void unlock() {
		lockedId = -1;
		lockedPoint = null;
		inRange = false;
		rocketReady = rocketSure = rocketReaches = false;
	}

	/** Middle of a radar contact, also of one that this player's game does not know because its chunk has not arrived. */
	public static Vec3 middle(RadarPayload.Contact c, float partial) {
		ClientLevel level = Minecraft.getInstance().level;
		Entity e = level == null ? null : level.getEntity(c.id());
		return e == null ? new Vec3(c.x(), c.y() + 1, c.z()) : e.getPosition(partial).add(0, e.getBbHeight() * 0.5, 0);
	}

	/** The place of a destroyed building is no target any more. */
	static void forget(Vec3 point) {
		if (lockedPoint != null && lockedId < 0 && lockedPoint.distanceToSqr(point) < 9) unlock();
	}

	/** Buildings of the enemy base, one after the other, those ahead first. */
	private static boolean lockBuilding(B2Entity aircraft) {
		List<Vec3> list = new ArrayList<>();
		Vec3 at = aircraft.position(), way = aircraft.velocity().normalize();
		for (MissionPayload.Target t : Briefing.targets()) if (Briefing.middle(t).distanceTo(at) < B2Entity.LOCK) list.add(Briefing.middle(t));
		if (list.isEmpty()) return false;
		list.sort(Comparator.comparingDouble(p -> {
			Vec3 to = p.subtract(at);
			return to.length() * (to.normalize().dot(way) > 0.2 ? 1 : 4);
		}));
		int next = 0;
		if (lockedId < 0 && lockedPoint != null) for (int i = 0; i < list.size(); i++) if (list.get(i).distanceToSqr(lockedPoint) < 1) next = (i + 1) % list.size();
		lock(-1, list.get(next));
		return true;
	}

	/** The lock key: whatever is under the cross in the sight, otherwise the next radar contact. */
	public static void lockNext(LocalPlayer player, B2Entity aircraft) {
		if (mode > 0) {
			Vec3 from = eye(aircraft, 1), direction = player.getViewVector(1), at = null;
			int best = -1;
			double score = 1;
			for (RadarPayload.Contact c : contacts) {
				Vec3 middle = middle(c, 1), to = middle.subtract(from);
				double along = to.dot(direction), off = to.subtract(direction.scale(along)).length(), s = off / (2.2 + along * 0.02);
				if (along > 0 && s < score) {
					score = s;
					best = c.id();
					at = middle;
				}
			}
			for (MissionPayload.Target t : Briefing.targets()) {
				Vec3 middle = Briefing.middle(t), to = middle.subtract(from);
				double along = to.dot(direction), off = to.subtract(direction.scale(along)).length(), s = off / (7 + along * 0.02);
				if (along > 0 && s < score) {
					score = s;
					best = -1;
					at = middle;
				}
			}
			if (at != null) {
				lock(best, at);
				return;
			}
			HitResult hit = player.level().clip(new ClipContext(from, from.add(direction.scale(500)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
			if (hit.getType() != HitResult.Type.MISS) {
				lock(-1, hit.getLocation());
			} else {
				unlock();
				Audio.play("beep", player.position(), 1, 0.7F, 0);
			}
			return;
		}
		// with the doors open the pilot means the ground, otherwise the sky comes first
		Vec3 own = aircraft.position();
		if ((aircraft.has(B2Entity.BAY) || contacts.stream().noneMatch(c -> close(aircraft, c))) && lockBuilding(aircraft)) return;
		List<RadarPayload.Contact> list = new ArrayList<>(contacts);
		list.removeIf(c -> c.kind() == RadarPayload.NEUTRAL);
		if (list.isEmpty()) list = new ArrayList<>(contacts);
		// enemies in the air come first, distant friends last
		list.sort(Comparator.comparingDouble(c -> c.distance(own) + (!c.flies() ? 2e4 : !close(aircraft, c) ? 3e4 : hostile(c) ? 0 : 1e4)));
		if (list.isEmpty()) {
			unlock();
			return;
		}
		int next = 0;
		for (int i = 0; i < list.size(); i++) if (list.get(i).id() == lockedId) next = i + 1;
		if (next >= Math.min(list.size(), 12)) next = 0;
		RadarPayload.Contact c = list.get(next);
		lock(c.id(), new Vec3(c.x(), c.y() + 1, c.z()));
	}

	public static void tick(LocalPlayer player, B2Entity aircraft) {
		if (++contactAge > 60) contacts = List.of();
		// seen from the pod the pilot must not be drawn, and only the first person view leaves him out
		if (mode > 0) Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
		if (lockedId >= 0) {
			boolean known = player.level().getEntity(lockedId) instanceof Entity e && e.isAlive();
			for (RadarPayload.Contact c : contacts) known |= c.id() == lockedId;
			lostFor = known ? 0 : lostFor + 1;
			if (known) lockedPoint = target(1);
			if (lostFor > 30) {
				unlock();
				Voice.say("lost");
			}
		}
		Vec3 start = aircraft.toWorld(0, 1.2, -0.8), speed = aircraft.velocity().add(0, -3, 0);
		impact = null;
		if (!aircraft.has(B2Entity.GROUND)) {
			Vec3 p = start, v = speed;
			for (int i = 1; i < 260; i++) {
				v = BombEntity.fall(p, v, null);
				p = p.add(v.scale(0.05));
				int x = Mth.floor(p.x), z = Mth.floor(p.z);
				if (!LevelTerrain.loaded(player.level(), x, z)) break;
				int top = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				if (p.y <= top) {
					impact = new Vec3(p.x, top, p.z);
					fallTime = i / 20F;
					break;
				}
			}
		}
		Vec3 target = target(1);
		boolean follows = target != null && aircraft.rockets() > 0 && !aircraft.has(B2Entity.GROUND) && aircraft.mayFollow(target);
		rocketReady = follows && lockedAircraft();
		rocketReaches = follows && !rocketReady;
		rocketSure = rocketReady && aircraft.mayShoot(target);
		if (follows) {
			Vec3 to = target.subtract(aircraft.position());
			rocketTime = rocketReaches ? RocketEntity.time(to.length()) : RocketEntity.time(to.length(), player.level().getEntity(lockedId) instanceof B2Entity other ? -other.velocity().dot(to.normalize()) : 0);
		}
		boolean before = inRange;
		inRange = false;
		if (target != null && !aircraft.has(B2Entity.GROUND) && start.y > target.y + 8) {
			Vec3 p = start, v = speed;
			for (int i = 0; i < 260 && p.y > target.y; i++) {
				v = BombEntity.fall(p, v, target);
				p = p.add(v.scale(0.05));
			}
			inRange = p.subtract(target).horizontalDistance() < 3;
		}
		if (inRange && !before && aircraft.bay > 0.9F && aircraft.bombs() > 0) Voice.say("in_range", 100, null);
	}

	/** What a rocket would do now: follow the locked target if that is ahead, or an enemy close to the cross, or fly straight on. */
	public static ActionPayload rocket(B2Entity aircraft) {
		ActionPayload straight = new ActionPayload(ActionPayload.ROCKET, -1, 0, 0, 0);
		Vec3 target = target(1);
		if (target != null && aircraft.mayFollow(target)) return lockedId >= 0 ? new ActionPayload(ActionPayload.ROCKET, lockedId, 0, 0, 0) : new ActionPayload(ActionPayload.ROCKET_AT_POINT, -1, target.x, target.y, target.z);
		Vec3 from = aircraft.toWorld(0, 3, 0), nose = aircraft.aimOfGun(0, 1);
		double best = 0;
		for (RadarPayload.Contact c : contacts) {
			// a friend is only followed when the pilot has locked him
			if (!hostile(c)) continue;
			Vec3 middle = middle(c, 1);
			double near = middle.subtract(from).normalize().dot(nose);
			if (near < CONE || !aircraft.mayFollow(middle)) continue;
			// one that is close by counts more than any other
			if (aircraft.mayShoot(middle)) near++;
			if (near < best) continue;
			best = near;
			straight = new ActionPayload(ActionPayload.ROCKET, c.id(), 0, 0, 0);
		}
		return straight;
	}

	public static ActionPayload drop() {
		// a bomb cannot follow an aircraft in the air
		boolean flying = Minecraft.getInstance().level.getEntity(lockedId) instanceof B2Entity other && !other.has(B2Entity.GROUND);
		if (flying) return new ActionPayload(ActionPayload.DROP, 0, 0, 0, 0);
		if (lockedId >= 0) return new ActionPayload(ActionPayload.DROP_AT_ENTITY, lockedId, 0, 0, 0);
		if (lockedPoint != null) return new ActionPayload(ActionPayload.DROP_AT_POINT, 0, lockedPoint.x, lockedPoint.y, lockedPoint.z);
		return new ActionPayload(ActionPayload.DROP, 0, 0, 0, 0);
	}
}
