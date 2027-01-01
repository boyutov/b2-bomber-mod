package io.github.boyutov.b2.story;

import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * Films a talk by itself, the way it is done in films: first where everybody stands, then over the shoulder of whoever listens, close to a face when it
 * matters, and now and then the one who listens. The camera always stays on the same side of two people, and nothing stands between it and the face.
 */
final class Cutter {
	private enum Kind {
		BOTH, OVER, HALF, CLOSE
	}

	/** How high above somebody's feet his eyes are. */
	static final double EYES = 1.56;
	private final ServerLevel level;
	private final List<PersonEntity> people;
	private final Random random;
	/** 1 or -1: on which side of the line between two people the camera is. */
	private int side;
	private @Nullable PersonEntity last, other;
	private @Nullable Kind kind;
	private int takes, same;

	Cutter(ServerLevel level, List<PersonEntity> people, String name) {
		this.level = level;
		this.people = new ArrayList<>(people);
		random = new Random(name.hashCode());
		PersonEntity a = people.get(0), b = people.get(people.size() > 1 ? 1 : 0);
		// the side with more room, and with more to see behind the faces
		double left = room(a, b, 1), right = room(a, b, -1);
		side = left > right + 0.5 ? 1 : right > left + 0.5 ? -1 : random.nextBoolean() ? 1 : -1;
	}

	private double room(PersonEntity a, PersonEntity b, int side) {
		double sum = 0;
		for (PersonEntity p : a == b ? List.of(a) : List.of(a, b)) {
			PersonEntity q = p == a ? b : a;
			Vec3 eye = spot(p, q, side, 34, 1.9, 0);
			sum += open(eye, eyes(p)) ? 4 + Math.min(20, behind(eye, eyes(p))) * 0.4 : 0;
		}
		return sum;
	}

	static Vec3 eyes(PersonEntity p) {
		return p.position().add(0, EYES, 0);
	}

	/** Where his head is: whoever leans over a table has it in front of himself. */
	private static Vec3 head(PersonEntity p) {
		double lean = switch (p.rest()) {
			case LEAN_TABLE, CARDS, EAT, WRITE -> 0.24;
			case SIT_BACK -> -0.10;
			default -> 0;
		};
		return eyes(p).add(facing(p).scale(lean)).add(0, 0.06, 0);
	}

	/** Nobody's head is between the camera and a face. */
	private boolean clear(Vec3 from, PersonEntity who) {
		Vec3 to = eyes(who), way = to.subtract(from);
		double far = way.length();
		for (PersonEntity p : level.getEntitiesOfClass(PersonEntity.class, new AABB(from, to).inflate(1.5))) {
			if (p == who || p.isInvisible()) continue;
			Vec3 head = head(p), rel = head.subtract(from);
			double along = rel.dot(way) / far;
			if (along < 0.05 || along > far - 0.1) continue;
			// what is close to the camera hides more
			double beside = rel.subtract(way.scale(along / far)).length();
			if (beside < 0.34 + 0.10 * (1 - along / far)) return false;
			// a body below the head
			Vec3 chest = rel.add(0, -0.55, 0);
			if (chest.subtract(way.scale(chest.dot(way) / far / far)).length() < 0.36) return false;
		}
		return true;
	}

	/** The one to whom somebody speaks: whoever spoke before, or the next one. */
	PersonEntity to(PersonEntity who) {
		if (other != null && other != who) return other;
		for (PersonEntity p : people) if (p != who) return p;
		return who;
	}

	/** A take of somebody who speaks. @param seconds how long he will, @param mood what his face shows */
	Shot says(PersonEntity who, double seconds, @Nullable Mood mood) {
		if (who != last && last != null) other = last;
		PersonEntity to = to(who);
		boolean feels = mood != null && switch (mood) {
			case CRY, FEAR, SAD, PAIN, WORRY, TENDER, ANGRY -> true;
			default -> false;
		};
		Kind k;
		if (takes == 0) k = people.size() > 1 && seconds > 1.6 ? Kind.BOTH : Kind.HALF;
		else if (feels) k = kind == Kind.CLOSE && who == last ? Kind.HALF : Kind.CLOSE;
		else if (who == last) k = kind == Kind.OVER || kind == Kind.BOTH ? random.nextInt(3) == 0 ? Kind.HALF : Kind.CLOSE : kind == Kind.CLOSE ? Kind.OVER : Kind.OVER;
		else k = takes % 5 == 4 ? Kind.BOTH : random.nextInt(5) < 3 ? Kind.OVER : Kind.HALF;
		return take(k, who, to, seconds);
	}

	/**
	 * When the picture has to change because somebody speaks for a long time: between two sentences, if he makes a pause. Two people from afar are
	 * only there to be introduced, and a listener only to show what he thinks of it; the last words belong to whoever speaks.
	 * @param at ticks of the line that are over, @return ticks, or -1 when this take is the last one
	 */
	int change(Lines.Line line, int at) {
		if (people.size() < 2 || last == null) return -1;
		// nobody looks away from tears
		if (kind != Kind.BOTH && (line.mood() == Mood.CRY || line.mood() == Mood.FEAR || line.mood() == Mood.PAIN)) return -1;
		boolean short_ = kind == Kind.BOTH || last.who() != line.who();
		if (!short_ && line.ticks() - at < 100) return -1;
		int from = at + (short_ ? 26 : 56), to = at + (short_ ? 48 : 96), end = line.ticks() - 26;
		return from > end ? -1 : line.rest(from, Math.min(to, end));
	}

	/** The next take while somebody speaks for a long time. */
	Shot goesOn(PersonEntity speaker, double seconds, @Nullable Mood mood) {
		if (kind != Kind.BOTH && last == speaker) return hears(speaker, seconds);
		if (last != speaker) other = last;
		return take(mood == Mood.CRY || mood == Mood.FEAR || random.nextInt(3) > 0 ? Kind.CLOSE : Kind.HALF, speaker, to(speaker), seconds);
	}

	/** A take of somebody who listens. */
	Shot hears(PersonEntity speaker, double seconds) {
		PersonEntity who = to(speaker);
		return take(random.nextInt(3) == 0 ? Kind.HALF : Kind.CLOSE, who, speaker, seconds);
	}

	/** The face of somebody who has to decide. */
	Shot thinks(PersonEntity who) {
		return take(Kind.CLOSE, who, to(who), 16);
	}

	private Shot take(Kind k, PersonEntity who, PersonEntity to, double seconds) {
		same = who == last && k == kind ? same + 1 : 0;
		kind = k;
		last = who;
		takes++;
		Shot s = switch (k) {
			case BOTH -> both(who, to, seconds);
			case OVER -> over(who, to, seconds);
			case HALF -> face(who, to, seconds, 2.5, 33, 34);
			case CLOSE -> face(who, to, seconds, 1.62, 26, 31);
		};
		return s == null ? face(who, to, seconds, 1.9, 30, 34) : s;
	}

	/** In front of a face. @param far blocks, @param turn degrees from the line between the two */
	private Shot face(PersonEntity who, PersonEntity to, double seconds, double far, double turn, double fov) {
		Vec3 eyes = eyes(who), best = null;
		double score = -1e9;
		for (double t : new double[] {turn, turn + 14, turn - 12, turn + 30, -turn, -turn - 16, 4}) for (double d : new double[] {far, far * 0.84, far * 1.16, far * 0.66}) for (double up : new double[] {0.02, -0.16, 0.2}) {
			Vec3 at = spot(who, to, t < 0 ? -side : side, Math.abs(t) + same * 9, d, up);
			if (!free(at) || !open(at, eyes) || !clear(at, who)) continue;
			double k = Math.min(18, behind(at, eyes)) * 0.10 - Math.abs(t - turn) * 0.045 - Math.abs(d - far) * 1.6 - Math.abs(up) * 2.2 - (t < 0 ? 2.4 : 0);
			if (k > score) {
				score = k;
				best = at;
			}
		}
		if (best == null) best = spot(who, to, side, turn, far * 0.6, 0.05);
		// more room in front of the face than behind it
		Vec3 way = eyes.subtract(best), across = new Vec3(-way.z, 0, way.x).normalize(), ahead = eyes(to).subtract(eyes).multiply(1, 0, 1);
		double lead = ahead.lengthSqr() < 0.01 ? 0 : Math.signum(across.dot(ahead)) * 0.085 * way.length();
		Vec3 look = eyes.add(across.scale(lead)).add(0, -0.045 * way.length(), 0), near = best.add(way.scale(0.07)), from = best.subtract(way.scale(0.02));
		if (!free(from)) from = best;
		// a slow way in, or a slow way past
		if (random.nextInt(3) == 0) near = best.add(across.scale(0.10 * side));
		return Shot.of(Math.max(3, seconds + 1.5)).exact().steady().sharp(who).key(from, look, fov).key(near, look, fov - 1);
	}

	/** Past the shoulder of whoever listens. */
	private @Nullable Shot over(PersonEntity who, PersonEntity to, double seconds) {
		if (who == to) return null;
		Vec3 eyes = eyes(who), head = eyes(to), line = head.subtract(eyes).multiply(1, 0, 1);
		double far = line.length();
		if (far < 0.5 || far > 6) return null;
		Vec3 back = line.normalize(), across = new Vec3(-back.z, 0, back.x).scale(side);
		for (double a : new double[] {0.54, 0.68, 0.82, 0.96}) for (double b : new double[] {0.95, 0.72, 1.2}) {
			Vec3 at = head.add(back.scale(b)).add(across.scale(a)).add(0, 0.16, 0);
			if (!free(at) || !open(at, eyes) || !clear(at, who)) continue;
			Vec3 look = eyes.add(across.scale(0.05 * far)).add(0, -0.10, 0);
			double fov = Math.clamp(Math.toDegrees(2 * Math.atan(0.78 / (far + b))), 20, 44);
			return Shot.of(Math.max(3, seconds + 1.5)).exact().steady().sharp(who).key(at, look, fov).key(at.add(back.scale(-0.10)).add(across.scale(0.05)), look, fov);
		}
		return null;
	}

	/** Two people from the side. */
	private @Nullable Shot both(PersonEntity who, PersonEntity to, double seconds) {
		if (who == to) return null;
		Vec3 a = eyes(who), b = eyes(to), line = b.subtract(a).multiply(1, 0, 1), mid = a.add(b).scale(0.5);
		double far = line.length();
		if (far < 0.4 || far > 8) return null;
		Vec3 along = line.normalize(), across = new Vec3(-along.z, 0, along.x).scale(side);
		for (double d : new double[] {2.5 + far * 0.55, 2.0 + far * 0.45, 1.7 + far * 0.3}) for (double slide : new double[] {0.55, 0, -0.55}) for (double up : new double[] {0.05, 0.35, -0.3}) {
			Vec3 at = mid.add(across.scale(d)).add(along.scale(slide * d * 0.5)).add(0, up, 0);
			if (!free(at) || !open(at, a) || !open(at, b) || !clear(at, who) || !clear(at, to)) continue;
			// two heads behind a counter are not worth a picture
			if (!open(at, a.add(0, -0.6, 0)) && !open(at, b.add(0, -0.6, 0))) continue;
			Vec3 look = mid.add(0, -0.22, 0);
			double fov = Math.clamp(Math.toDegrees(2 * Math.atan((far * 0.34 + 0.72) / d)), 30, 52);
			return Shot.of(Math.max(3, seconds + 1.5)).exact().steady().soft(0.8).key(at.add(along.scale(0.14)), look, fov).key(at.add(along.scale(-0.14)).add(across.scale(-0.12)), look, fov);
		}
		return null;
	}

	void joins(PersonEntity who) {
		if (!people.contains(who)) people.add(who);
	}

	void leaves(PersonEntity who) {
		people.remove(who);
		if (last == who) last = null;
		if (other == who) other = null;
	}

	/** Everybody looks at the one who speaks, and he at the one to whom he speaks. */
	void turn(PersonEntity speaker) {
		for (PersonEntity p : people) p.look(p == speaker ? to(speaker) : speaker);
	}

	// ---- places -----------------------------------------------------------------------------------------------------------------------

	/** A place in front of somebody who looks at another one. @param turn degrees away from the line between them, @param up above his eyes */
	private static Vec3 spot(PersonEntity who, PersonEntity to, int side, double turn, double far, double up) {
		Vec3 eyes = eyes(who), line = who == to ? facing(who) : eyes(to).subtract(eyes).multiply(1, 0, 1);
		if (line.lengthSqr() < 0.01) line = facing(who);
		Vec3 ahead = line.normalize(), across = new Vec3(-ahead.z, 0, ahead.x).scale(side);
		double a = Math.toRadians(turn);
		return eyes.add(ahead.scale(Math.cos(a) * far)).add(across.scale(Math.sin(a) * far)).add(0, up, 0);
	}

	static Vec3 facing(PersonEntity who) {
		double yaw = Math.toRadians(who.getYRot());
		return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
	}

	/** Nothing solid is where the camera stands, and it does not stand in anybody. */
	private boolean free(Vec3 at) {
		for (double y : new double[] {-0.12, 0.12}) {
			BlockPos p = BlockPos.containing(at.x, at.y + y, at.z);
			if (!level.getBlockState(p).getVisualShape(level, p, CollisionContext.empty()).isEmpty()) return false;
		}
		for (PersonEntity p : people) if (eyes(p).add(0, -0.3, 0).multiply(1, 0.5, 1).distanceToSqr(at.multiply(1, 0.5, 1)) < 0.36) return false;
		return true;
	}

	private boolean open(Vec3 from, Vec3 to) {
		return hit(from, to).getType() == HitResult.Type.MISS;
	}

	/** How far it is from a face to the next wall behind it. */
	private double behind(Vec3 from, Vec3 face) {
		Vec3 way = face.subtract(from).normalize();
		BlockHitResult h = hit(face, face.add(way.scale(24)));
		return h.getType() == HitResult.Type.MISS ? 24 : h.getLocation().distanceTo(face);
	}

	private BlockHitResult hit(Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
	}
}
