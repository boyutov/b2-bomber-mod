package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.client.fx.Effects;
import io.github.boyutov.b2.client.fx.Shots;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.Cannon;
import io.github.boyutov.b2.net.ControlPayload;
import io.github.boyutov.b2.net.RadarPayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The cannon as its pilot sees it: where it points, where to aim for something that moves, and what it has hit. */
public final class Gun {
	/** Rounds reach this far, blocks. */
	private static final double REACH = 380;
	/** The computer does the rest when the pilot aims almost right, radians. */
	private static final double HELP = Math.toRadians(2.6);
	/** What the pilot sees of others is a little old, seconds. */
	private static final double LATE = 0.12;

	/** Where to aim at so that the rounds meet the target, and where they go at that distance: from the aircraft, now and a tick ago, or null. */
	private static Vec3 lead, leadOld, cross, crossOld;
	/** The rounds will meet the target. */
	public static boolean onTarget;
	/** Ticks since a round has hit something, and whether that was its end. */
	private static int struck = 100;
	private static boolean last;
	private static int silent;

	private Gun() {
	}

	static void reset() {
		lead = leadOld = cross = crossOld = null;
		onTarget = false;
		struck = 100;
	}

	/** Where to aim at now so that the rounds meet the target, or null. */
	public static Vec3 lead(B2Entity a, float partial) {
		return lead == null ? null : a.getPosition(partial).add(leadOld == null ? lead : leadOld.lerp(lead, partial));
	}

	/** Where the rounds go, at the distance of the target, or null. */
	public static Vec3 cross(B2Entity a, float partial) {
		return cross == null ? null : a.getPosition(partial).add(crossOld == null ? cross : crossOld.lerp(cross, partial));
	}

	/** Whether the left button fires the cannon and not a bomb. */
	public static boolean chosen(B2Entity a) {
		return a.maxRounds() > 0 && !a.has(B2Entity.BAY);
	}

	/** The server has counted a hit. */
	public static void struck(boolean end) {
		struck = 0;
		last = end;
		Audio.play("strike", Minecraft.getInstance().player.position(), end ? 1 : 0.7F, end ? 0.75F : 0.95F + (float) Math.random() * 0.15F, 0);
	}

	/** 1 right after a hit, 0 soon after. */
	public static float struckFresh(float partial) {
		return Mth.clamp(1 - (struck + partial) / 7, 0, 1);
	}

	public static boolean lastHit() {
		return last;
	}

	/** The aircraft that the pilot has locked, or the enemy in front of him. */
	private static B2Entity target(B2Entity a) {
		Vec3 nose = a.toWorld(0, 0, -1).subtract(a.toWorld(0, 0, 0)), from = a.toWorld(0, 3, 0);
		if (Minecraft.getInstance().level.getEntity(Sight.lockedId()) instanceof B2Entity b && b != a && !b.has(B2Entity.GROUND) && b.distanceToSqr(a) < 420 * 420) return b;
		B2Entity best = null;
		double score = Double.MAX_VALUE;
		for (RadarPayload.Contact c : Sight.contacts) {
			if (!(Minecraft.getInstance().level.getEntity(c.id()) instanceof B2Entity b) || b == a || b.has(B2Entity.DYING) || b.has(B2Entity.GROUND)) continue;
			// a friend is only aimed at when the pilot really wants it
			if (c.kind() != RadarPayload.FIGHTER && !b.has(B2Entity.OPPONENT)) continue;
			Vec3 to = b.toWorld(0, 2.8, 0).subtract(from);
			double distance = to.length(), off = Math.acos(Mth.clamp(to.dot(nose) / distance, -1, 1));
			if (distance > 420 || off > 0.9 || distance * (0.3 + off) > score) continue;
			score = distance * (0.3 + off);
			best = b;
		}
		return best;
	}

	/**
	 * Every tick after the physics.
	 *
	 * @param aim     where the pilot looks, or null while he bends the path with the keys
	 * @param trigger the button is held
	 * @return the direction of the cannon as {@link ControlPayload#gun} wants it
	 */
	static int tick(B2Entity a, LocalPlayer player, Vec3 aim, boolean trigger) {
		if (struck < 100) struck++;
		if (silent > 0) silent--;
		leadOld = lead;
		crossOld = cross;
		lead = cross = null;
		onTarget = false;
		if (!chosen(a) || a.has(B2Entity.GROUND)) return 0;
		Vec3 muzzle = a.muzzle(1), speed = a.velocity(), nose = a.aimOfGun(0, 1);
		B2Entity target = target(a);
		double distance = 260;
		Vec3 best = null;
		if (target != null) {
			PlayerInfo info = player.connection.getPlayerInfo(player.getUUID());
			Vec3 motion = target.velocity(), at = target.toWorld(0, 2.8, 1).add(motion.scale(LATE + (info == null ? 0 : Math.min(400, info.getLatency()) / 1000.0)));
			best = Cannon.lead(muzzle, speed, at, motion);
			if (best != null) {
				distance = at.distanceTo(muzzle);
				lead = muzzle.add(best.scale(distance)).subtract(a.position());
			}
		}
		// the eyes of the pilot are not where the cannon is: both lines have to meet at the target
		Vec3 wish = nose;
		if (aim != null) {
			CameraType view = Minecraft.getInstance().options.getCameraType();
			CameraRig.Shot shot = CameraRig.shot(player, !view.isFirstPerson(), view.isMirrored(), player.getYRot(), player.getXRot(), 1, true);
			Vec3 eye = shot == null ? muzzle : shot.at(), point = eye.add(aim.scale(distance + eye.distanceTo(muzzle)));
			if (best == null) {
				HitResult hit = player.level().clip(new ClipContext(muzzle.add(nose.scale(4)), eye.add(aim.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
				if (hit.getType() != HitResult.Type.MISS) {
					point = hit.getLocation();
					distance = point.distanceTo(muzzle);
				}
			}
			wish = point.subtract(muzzle).normalize();
			Vec3 straight = best != null ? null : Cannon.lead(muzzle, speed, point, Vec3.ZERO);
			if (straight != null) wish = straight;
		}
		if (best != null && Math.acos(Mth.clamp(best.dot(wish), -1, 1)) < HELP) wish = best;
		Vec3 body = a.toBodyAxes(wish);
		int gun = body.z < -0.2 ? ControlPayload.gun(body.x / -body.z, body.y / -body.z) : 0;
		Vec3 barrel = a.aimOfGun(gun, 1);
		onTarget = best != null && best.dot(barrel) > Math.cos(Math.atan(3 / Math.max(30, distance)));
		cross = muzzle.add(barrel.scale(distance)).subtract(a.position());
		if (!trigger) return gun;
		if (a.rounds() == 0) {
			if (silent == 0) Voice.say("no_rounds", 60, null);
			return gun;
		}
		silent = 20;
		Shots.add(muzzle, Cannon.step(barrel, speed, player.getRandom()), true);
		Effects.addShake(0.035F);
		return gun;
	}
}
