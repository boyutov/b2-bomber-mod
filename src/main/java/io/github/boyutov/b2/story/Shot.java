package io.github.boyutov.b2.story;

import io.github.boyutov.b2.entity.PersonEntity;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * One take of the camera: places through which it goes, and what it looks at. Both may belong to somebody who moves.
 */
public final class Shot {
	/** What a place is measured from: the world, somebody's place, his place and the way he faces, an aircraft with all its turns. */
	public static final int WORLD = 0, PLACE = 1, FACING = 2, BODY = 3;
	private final int ticks;
	private final IntArrayList keys = new IntArrayList(), without = new IntArrayList();
	/** How it starts and ends: always at the same pace, softly at both ends, only at the beginning, only at the end. */
	private static final int STEADY = 0, SOFT = 1, IN = 2, OUT = 3;
	private int standsOn = -1, standsBy = WORLD, watches = -1, watchesBy = WORLD, smooth = SOFT, sharp = -1;
	private float shake, hand = 0.3F, soft = 1;
	private boolean exact;

	private Shot(double seconds) {
		ticks = (int) Math.round(seconds * 20);
	}

	public static Shot of(double seconds) {
		return new Shot(seconds);
	}

	/** How many places it goes through. */
	int stops() {
		return keys.size() / 8;
	}

	/** Only one of the places, without moving. */
	Shot still(int stop) {
		Shot s = new Shot(1);
		s.standsOn = standsOn;
		s.standsBy = standsBy;
		s.watches = watches;
		s.watchesBy = watchesBy;
		s.sharp = sharp;
		s.soft = soft;
		for (int i = 0; i < 8; i++) s.keys.add(keys.getInt(stop * 8 + i));
		return s;
	}

	int ticks() {
		return ticks;
	}

	/** The places of the camera belong to somebody. @param by {@link #PLACE}, {@link #FACING} or {@link #BODY} */
	public Shot on(Entity who, int by) {
		standsOn = who.getId();
		standsBy = by;
		return this;
	}

	/** The camera looks at places that belong to somebody. */
	public Shot watch(Entity who, int by) {
		watches = who.getId();
		watchesBy = by;
		return this;
	}

	/** It goes on at the same pace, instead of starting and stopping softly. */
	public Shot steady() {
		smooth = STEADY;
		return this;
	}

	/** It is moving already when it begins, and comes to rest. */
	public Shot rest() {
		smooth = OUT;
		return this;
	}

	/** It begins at rest and is still moving when it ends. */
	public Shot leave() {
		smooth = IN;
		return this;
	}

	/** It takes exactly as long as it says, however slowly somebody speaks meanwhile, see {@link Lines.Line#pace}. */
	Shot exact() {
		exact = true;
		return this;
	}

	/** Somebody is sharp, whatever lies in the middle of the picture. */
	public Shot sharp(Entity who) {
		sharp = who.getId();
		return this;
	}

	/** Somebody is not in this picture: the camera sees with his eyes, or he would stand in the way. */
	public Shot without(Entity... who) {
		for (Entity e : who) if (e != null) without.add(e.getId());
		return this;
	}

	/** How soft everything else gets: 1 is usual, 0 nothing at all. */
	public Shot soft(double k) {
		soft = (float) k;
		return this;
	}

	/** How much life there is in the hand that holds the camera: 0.3 is usual, 1 is somebody who walks. */
	public Shot hand(double k) {
		hand = (float) k;
		return this;
	}

	/** Held by a hand that is not quite calm. */
	public Shot shaky(double degrees) {
		shake = (float) degrees;
		return this;
	}

	/** @param fov height of the view, degrees, 0 for what the player himself has chosen, @param roll to the right, degrees */
	public Shot key(double x, double y, double z, double lookX, double lookY, double lookZ, double fov, double roll) {
		for (double v : new double[] {x, y, z, lookX, lookY, lookZ, fov, roll}) keys.add(Float.floatToRawIntBits((float) v));
		return this;
	}

	public Shot key(double x, double y, double z, double lookX, double lookY, double lookZ, double fov) {
		return key(x, y, z, lookX, lookY, lookZ, fov, 0);
	}

	public Shot key(Vec3 at, Vec3 look, double fov, double roll) {
		return key(at.x, at.y, at.z, look.x, look.y, look.z, fov, roll);
	}

	public Shot key(Vec3 at, Vec3 look, double fov) {
		return key(at.x, at.y, at.z, look.x, look.y, look.z, fov, 0);
	}

	/** The face of somebody who stands still, from where he looks. */
	public Shot key(PersonEntity who, double side) {
		Vec3 eyes = who.position().add(0, Cutter.EYES, 0);
		double yaw = Math.toRadians(who.getYRot()), x = -Math.sin(yaw), z = Math.cos(yaw);
		return sharp(who).key(eyes.add(x * 2.1 - z * side, 0.02, z * 2.1 + x * side), eyes.add(0, -0.12, 0), 32).key(eyes.add(x * 1.95 - z * side, 0.02, z * 1.95 + x * side), eyes.add(0, -0.12, 0), 30);
	}

	CompoundTag save() {
		CompoundTag t = new CompoundTag();
		t.putInt("t", ticks);
		t.putInt("on", standsOn);
		t.putInt("by", standsBy);
		t.putInt("at", watches);
		t.putInt("as", watchesBy);
		t.putInt("e", smooth);
		t.putFloat("s", shake);
		t.putFloat("h", hand);
		t.putFloat("b", soft);
		t.putInt("f", sharp);
		if (exact) t.putBoolean("x", true);
		t.putIntArray("k", keys.toIntArray());
		if (!without.isEmpty()) t.putIntArray("no", without.toIntArray());
		return t;
	}
}
