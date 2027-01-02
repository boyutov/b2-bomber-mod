package io.github.boyutov.b2.entity;

import com.mojang.datafixers.util.Pair;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.story.Who;
import io.github.boyutov.b2.world.Land;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** Somebody from the story. He goes where the script sends him, looks at whom it names, and cannot be harmed. */
public final class PersonEntity extends LivingEntity implements Distant {
	/** What arms, head and body do. Those with a length end by themselves. */
	public enum Gesture {
		NONE(0), WAVE(44), SALUTE(46), POINT(50), SHRUG(30), NOD(26), SHAKE(34), LAUGH(48), FACEPALM(54), CLAP(24), THUMB(36), WATCH(44),
		CROSSED(0), HIPS(0), BEHIND(0), SIT(0), SIT_BACK(0), LEAN(0), TYPE(0), WRENCH(0), DRINK(0), HOLD(0), RADIO(0), GIVE(0), SLUMP(0), KNEEL(0),
		TAKE(0), HOLD_UP(0), HUG(0), PAT(44), THINK(0), SHY(54), GASP(0), GRIEF(0), WIPE(50), DUCK(0), LOOK_OUT(0), HELMET(0), BECKON(46), HURRY(64), FIST(44), CARRY(0), BOW(0), CLIMB(0),
		LEAN_TABLE(0), CARDS(0), EAT(0), WRITE(0),
		/** A pilot with his hands on the stick and the throttle, and one at a big wheel. */
		FLY(0), YOKE(0),
		/** In a bed; on his back where he has fallen; on his face; hurt, and still there; on a stretcher; under a tarpaulin. */
		SLEEP(0), FALLEN(0), PRONE(0), WOUNDED(0), STRETCHER(0), COVERED(0),
		/** On the floor with the back to a wall; both hands on somebody's wound; somebody's head in his lap; a hand on his own wound. */
		FLOOR(0), PRESS(0), CRADLE(0), HURT(0),
		SCREAM(0), REACH(0), TOAST(0), CALL(0), LIFT(0), EAT_RUNNING(0),
		/** Whoever lay there wounded has died: his head sinks back. */
		GONE(0);

		/** Ticks, or 0 when it lasts until the next one; and ticks until it is there. */
		public final int ticks, lead;

		Gesture(int ticks) {
			this.ticks = ticks;
			lead = switch (name()) {
				case "DUCK", "GASP" -> 5;
				case "FALLEN", "PRONE" -> 8;
				case "SCREAM" -> 6;
				case "GONE" -> 34;
				case "HUG", "GRIEF", "SLUMP", "BOW", "KNEEL", "PRESS", "CRADLE", "FLOOR" -> 16;
				default -> 10;
			};
		}

		public boolean sits() {
			return switch (this) {
				case SIT, SIT_BACK, SLUMP, LEAN_TABLE, CARDS, EAT, WRITE -> true;
				default -> false;
			};
		}

		/** He lies or cowers on the ground, and his body does not turn to anybody. */
		public boolean low() {
			return switch (this) {
				case SLEEP, FALLEN, PRONE, WOUNDED, GONE, STRETCHER, COVERED, FLOOR, PRESS, CRADLE, FLY, YOKE -> true;
				default -> false;
			};
		}

		/** He lies on his back. */
		public boolean back() {
			return switch (this) {
				case SLEEP, FALLEN, WOUNDED, GONE, STRETCHER, COVERED -> true;
				default -> false;
			};
		}

		/** How far his face is turned down already by the way he lies or kneels, in degrees. */
		float bowed() {
			return switch (this) {
				case WOUNDED -> 31;
				case STRETCHER -> 16;
				case PRESS -> 49;
				case CRADLE -> 60;
				case FLOOR -> 32;
				default -> 0;
			};
		}
	}

	/** What can be seen in a face. */
	public enum Mood {
		CALM, SMILE, GRIN, LAUGH, TENDER, SLY, SAD, CRY, WORRY, FEAR, SURPRISE, ANGRY, STERN, TIRED, FOCUS, PAIN, ASLEEP
	}

	/** A calm walk, a brisk one, and running; blocks per tick. */
	public static final double STROLL = 0.075, WALK = 0.115, RUN = 0.22;
	private static final EntityDataAccessor<Integer> WHO = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);
	/** The gesture, and above it a number that changes when the same one starts again. */
	private static final EntityDataAccessor<Integer> GESTURE = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);

	private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);
	/** The player whom he stands for in a scene. */
	private static final EntityDataAccessor<Integer> STANDS = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);
	/** What his hand goes to: somebody and how high on him, or a place. */
	private static final EntityDataAccessor<Integer> AIM_ON = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3fc> AIM = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.VECTOR3);

	/** Children are smaller. */
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.FLOAT);

	/** Dust, soot and blood. */
	private static final EntityDataAccessor<Boolean> HURT = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.BOOLEAN);
	/** What carries him, his place there, and how much he is turned away from its nose, degrees to the right. */
	private static final EntityDataAccessor<Integer> PIN_ON = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3fc> PIN = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Float> PIN_YAW = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.FLOAT);
	/** Counts how often he has been put somewhere. */
	private static final EntityDataAccessor<Integer> PUT = SynchedEntityData.defineId(PersonEntity.class, EntityDataSerializers.INT);

	private final LevelTerrain terrain;
	private final ArrayDeque<Vec3> way = new ArrayDeque<>();
	private double pace = WALK, speed;
	private Entity gazeAt;
	private Vec3 gazeTo;
	private float facing, glance, nod;
	/** Where the chair points on which he sits. */
	private float chair;
	private int starts, speaking, over;
	private Gesture rest = Gesture.NONE;

	/** The client's side of the acting: what is shown now, and for how long. */
	public Gesture shown = Gesture.NONE;
	public int shownFor, seen = -1;
	/** What the client remembers about his last picture. */
	public Object memory;

	public PersonEntity(EntityType<? extends PersonEntity> type, Level level) {
		super(type, level);
		terrain = new LevelTerrain(level);
		noPhysics = true;
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(WHO, 0);
		builder.define(GESTURE, 0);
		builder.define(MOOD, 0);
		builder.define(STANDS, -1);
		builder.define(AIM_ON, -2);
		builder.define(AIM, new Vector3f());
		builder.define(SIZE, 1F);
		builder.define(HURT, false);
		builder.define(PIN_ON, -1);
		builder.define(PIN, new Vector3f());
		builder.define(PIN_YAW, 0F);
		builder.define(PUT, 0);
	}

	public Who who() {
		return Who.values()[Mth.clamp(entityData.get(WHO), 0, Who.values().length - 1)];
	}

	public void who(Who who) {
		entityData.set(WHO, who.ordinal());
	}

	public Mood mood() {
		return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
	}

	public void mood(Mood mood) {
		entityData.set(MOOD, mood.ordinal());
	}

	public float size() {
		return entityData.get(SIZE);
	}

	public void size(float size) {
		entityData.set(SIZE, size);
	}

	public boolean hurt() {
		return entityData.get(HURT);
	}

	public void hurt(boolean hurt) {
		entityData.set(HURT, hurt);
	}

	/** From now on he belongs to something that moves. @param at where he would stand, in its axes, @param yaw away from its nose, degrees to the right */
	public void pin(Entity on, Vec3 at, float yaw) {
		way.clear();
		entityData.set(PIN, at.toVector3f());
		entityData.set(PIN_YAW, yaw);
		entityData.set(PIN_ON, on.getId());
		carry();
		yHeadRot = yHeadRotO = yBodyRot = yBodyRotO = getYRot();
	}

	public void unpin() {
		entityData.set(PIN_ON, -1);
	}

	/** He goes on where no land is loaded, and nobody loses sight of him there. */
	@Override
	public boolean isAlwaysTicking() {
		return true;
	}

	@Override
	public double farthest() {
		return entityData.get(PIN_ON) >= 0 ? 600 : 0;
	}

	/** What carries him, or null. */
	public Stand carrier() {
		int on = entityData.get(PIN_ON);
		return on >= 0 && level().getEntity(on) instanceof Stand s ? s : null;
	}

	/** Where he would stand on what carries him. */
	public Vec3 pinned(Stand on, float partial) {
		Vector3fc v = entityData.get(PIN);
		return on.toWorld(v.x(), v.y(), v.z(), partial);
	}

	/** All his turns there; then he looks along +z. */
	public Quaternionf turned(Stand on, float partial) {
		return on.attitude(partial).rotateY(Mth.PI - entityData.get(PIN_YAW) * Mth.DEG_TO_RAD);
	}

	private boolean carry() {
		Stand on = carrier();
		if (on == null) return false;
		Vec3 at = pinned(on, 1);
		setPos(at);
		Vector3f ahead = turned(on, 1).transform(new Vector3f(0, 0, 1));
		facing = (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
		setYRot(facing);
		return true;
	}

	/** The number of the player whom he stands for. */
	public int stands() {
		return entityData.get(STANDS);
	}

	public void stands(Entity player) {
		entityData.set(STANDS, player.getId());
	}

	/** His hand goes to somebody. @param up blocks above the feet of the other one, @param right to the right of his middle, as the other one sees it */
	public void aim(Entity at, double up, double right) {
		entityData.set(AIM_ON, at.getId());
		entityData.set(AIM, new Vector3f((float) right, (float) up, 0));
	}

	public void aim(Vec3 at) {
		entityData.set(AIM_ON, -1);
		entityData.set(AIM, at.toVector3f());
	}

	public void noAim() {
		entityData.set(AIM_ON, -2);
	}

	/** Where his hand goes, or null. */
	public Vec3 aim(float partial) {
		int on = entityData.get(AIM_ON);
		if (on == -2) return null;
		Vector3fc v = entityData.get(AIM);
		if (on == -1) return new Vec3(v.x(), v.y(), v.z());
		Entity e = level().getEntity(on);
		if (e == null) return null;
		float yaw = (e instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getYRot()) * Mth.DEG_TO_RAD;
		return e.getPosition(partial).add(-v.x() * Mth.cos(yaw), v.y(), -v.x() * Mth.sin(yaw));
	}

	// ---- what the script asks for ------------------------------------------------------------------------------------------

	/** Stands somewhere at once. */
	public void put(Vec3 at, float yaw) {
		way.clear();
		speed = 0;
		facing = yaw;
		snapTo(at.x, at.y, at.z, yaw, 0);
		yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = yaw;
		fresh = true;
		entityData.set(PUT, entityData.get(PUT) + 1);
	}

	/** Has been put here in this tick, and looks at once where he would look a moment later. */
	private boolean fresh;
	/** Tells the players what has changed; the game itself does it with its next tick. */
	public @Nullable Runnable news;

	/** The picture is about to change: what the script has asked for until now belongs to the new one from its first moment on. */
	public void tell() {
		if (fresh && carrier() == null) {
			gaze();
			setYRot(facing);
			yBodyRot = facing;
			gaze();
		}
		if (news != null && !isRemoved()) news.run();
	}

	/** On the player's side: how often he had been put somewhere when it was last looked at, and for how many ticks a cut still takes him to his place at once. */
	private int puts, moved;

	@Override
	public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> values) {
		super.onSyncedDataUpdated(values);
		int now = entityData.get(PUT);
		if (now != puts) moved = 2;
		puts = now;
	}

	/** The picture has changed: whoever has just been put somewhere is there already, and in the attitude that he has there. */
	public void cut() {
		if (moved == 0) return;
		InterpolationHandler way = getInterpolation();
		if (way.hasActiveInterpolation()) {
			Vec3 to = way.position();
			float yaw = way.yRot(), pitch = way.xRot();
			way.cancel();
			snapTo(to.x, to.y, to.z, yaw, pitch);
		}
		if (lerpHeadSteps > 0) {
			yHeadRot = (float) lerpYHeadRot;
			lerpHeadSteps = 0;
		}
		yHeadRotO = yHeadRot;
		yBodyRot = yBodyRotO = getYRot();
		begin();
		memory = null;
	}

	/** Looks whether he does something else now. */
	private boolean begin() {
		int now = entityData.get(GESTURE);
		if (now == seen) return false;
		seen = now;
		shown = Gesture.values()[Math.min(now & 255, Gesture.values().length - 1)];
		rest = Gesture.values()[Math.min(now >> 8 & 255, Gesture.values().length - 1)];
		shownFor = 0;
		return true;
	}

	/** Sits down on something at once. @param seat middle of the surface */
	public void sit(Vec3 seat, float yaw, Gesture how) {
		put(seat.add(0, -0.58, 0), yaw);
		chair = yaw;
		stay(how);
	}

	public void walk(double pace, List<Vec3> points) {
		if (rest.sits()) stay(Gesture.NONE);
		this.pace = pace;
		way.clear();
		way.addAll(points);
	}

	/** What he does all the time. */
	public Gesture rest() {
		return rest;
	}

	/** One of many: when the story asks for somebody by his name, it does not mean him. */
	public boolean nameless;

	public boolean walking() {
		return !way.isEmpty();
	}

	/** Is there already: the scene has been skipped. */
	public void arrive() {
		if (way.isEmpty()) return;
		Vec3 last = way.peekLast(), from = way.size() > 1 ? way.stream().skip(way.size() - 2).findFirst().orElse(position()) : position();
		float yaw = yaw(last.subtract(from), facing);
		put(floor(last), yaw);
	}

	public void face(float yaw) {
		facing = yaw;
	}

	/** Turns to a place with the whole body. */
	public void face(Vec3 at) {
		facing = yaw(at.subtract(position()), facing);
	}

	/** Keeps looking at somebody. */
	public void look(Entity at) {
		gazeAt = at;
		gazeTo = null;
		headYaw = Float.NaN;
	}

	public void look(Vec3 at) {
		gazeTo = at;
		gazeAt = null;
		headYaw = Float.NaN;
	}

	/** Turns his head by so much, whatever the body does. @param yaw to the right, @param pitch down, degrees */
	public void turnHead(float yaw, float pitch) {
		gazeAt = null;
		gazeTo = null;
		headYaw = yaw;
		headPitch = pitch;
	}

	private float headYaw = Float.NaN, headPitch;
	private Vec3 flungFrom, flungTo;
	private int flung, flungFor;
	private double flungHigh;

	/** Something throws him to another place. */
	public void fling(Vec3 to, int ticks, double high) {
		way.clear();
		flungFrom = position();
		flungTo = to;
		flungFor = ticks;
		flungHigh = high;
		flung = 0;
	}

	/** A short gesture; afterwards comes what lasts. */
	public void act(Gesture gesture) {
		if (gesture.ticks == 0) {
			stay(gesture);
			return;
		}
		over = tickCount + gesture.ticks;
		show(gesture);
	}

	/** What the person does all the time. */
	public void stay(Gesture gesture) {
		rest = gesture;
		over = 0;
		show(gesture);
	}

	private void show(Gesture gesture) {
		entityData.set(GESTURE, gesture.ordinal() | rest.ordinal() << 8 | (++starts & 0x7FFF) << 16);
	}

	public void hold(ItemStack stack) {
		setItemInHand(InteractionHand.MAIN_HAND, stack);
		// at once, and the game does not look at all whether something has changed for those in an aircraft, see tick()
		if (level() instanceof ServerLevel server) server.getChunkSource().sendToTrackingPlayers(this, new ClientboundSetEquipmentPacket(getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, stack.copy()))));
	}

	/** Is heard for so many ticks. */
	public void speak(int ticks) {
		speaking = tickCount + ticks;
	}

	// ---- every tick --------------------------------------------------------------------------------------------------------

	@Override
	public void tick() {
		if (level() instanceof ServerLevel) {
			if (flungTo != null) {
				double k = Math.min(1, ++flung / (double) flungFor);
				Vec3 at = flungFrom.lerp(flungTo, 1 - (1 - k) * (1 - k));
				setPos(at.add(0, flungHigh * 4 * k * (1 - k), 0));
				if (k >= 1) flungTo = null;
			} else if (!carry()) go();
			gaze();
			fresh = false;
			if (over > 0 && tickCount >= over) {
				over = 0;
				show(rest);
			}
		} else {
			if (!begin()) shownFor++;
			if (moved > 0) moved--;
			Stand on = carrier();
			if (on != null) {
				// the game would let him follow his seat at some distance
				Vec3 at = pinned(on, 1);
				snapTo(at.x, at.y, at.z, getYRot(), getXRot());
			}
		}
		setDeltaMovement(Vec3.ZERO);
		// the game looks for water and ladders around everybody who is alive, and waits for the land where there is none yet: in an aircraft that would be all the time
		if (!(level() instanceof ServerLevel server) || carrier() == null && Land.below(server, this)) super.tick();
	}

	private void go() {
		if (way.isEmpty()) {
			speed = 0;
			setYRot(Mth.approachDegrees(getYRot(), facing, fresh ? 360 : 11));
			return;
		}
		Vec3 to = way.peek().subtract(position()).multiply(1, 0, 1);
		double left = to.length();
		Vec3 last = way.peek();
		for (Vec3 p : way) {
			left += p.subtract(last).horizontalDistance();
			last = p;
		}
		// softly off and softly to a stop
		speed = Math.min(Math.min(pace, speed + 0.02), Math.max(0.035, left * 0.22));
		double distance = to.length();
		if (distance <= speed) {
			Vec3 at = way.poll();
			if (way.isEmpty()) setPos(floor(at));
			return;
		}
		facing = yaw(to, facing);
		setYRot(Mth.approachDegrees(getYRot(), facing, 16));
		setPos(floor(position().add(to.scale(speed / distance))));
		// he can be heard: two steps for every pair that his legs make
		stepped += speed;
		if (stepped > (speed > 0.16 ? 0.95 : 0.55) * size()) {
			stepped = 0;
			BlockState on = level() instanceof ServerLevel server && Land.here(server, getX(), getZ()) ? server.getBlockState(BlockPos.containing(getX(), getY() - 0.2, getZ())) : Blocks.AIR.defaultBlockState();
			if (!on.isAir()) playSound(on.getSoundType().getStepSound(), speed > 0.16 ? 0.22F : 0.11F, on.getSoundType().getPitch() * (0.94F + 0.12F * random.nextFloat()));
		}
	}

	private double stepped;

	/** The place on the floor below or a step above it. */
	private Vec3 floor(Vec3 at) {
		double top = terrain.surface(at.x, getY() + 1.15, at.z, 3.2);
		return new Vec3(at.x, top == FlightModel.Terrain.NONE ? at.y : Mth.approach((float) getY(), (float) top, 0.34F), at.z);
	}

	private void gaze() {
		Vec3 to = gazeAt != null && !gazeAt.isRemoved() ? gazeAt instanceof PersonEntity p && p.rest().low() && p.carrier() == null ? p.head() : gazeAt.getEyePosition() : gazeTo;
		float yaw, pitch;
		Stand on = carrier();
		if (!Float.isNaN(headYaw)) {
			yaw = getYRot() + headYaw;
			pitch = headPitch;
		} else if (on != null) {
			// where it is, seen from his seat with all its turns
			Vector3f v = to == null ? new Vector3f(0, 0, 1) : turned(on, 1).conjugate().transform(to.subtract(position().add(0, 1.56, 0)).toVector3f());
			yaw = getYRot() + Mth.clamp((float) Math.toDegrees(Math.atan2(-v.x, v.z)), -82, 82);
			pitch = (float) -Math.toDegrees(Math.atan2(v.y, Math.hypot(v.x, v.z)));
			if (to == null) {
				if (random.nextInt(50) == 0) {
					glance = random.nextFloat() * 40 - 20;
					nod = random.nextFloat() * 16 - 4;
				}
				yaw = getYRot() + glance;
				pitch = nod;
			}
		} else if (rest.low() || shownLow()) {
			Gesture low = rest.low() ? rest : shownNow();
			yaw = getYRot();
			pitch = 0;
			if (to != null) {
				Vec3 way = to.subtract(head());
				if (low.back()) {
					// what is above him is in front of his face, and his feet are below
					double a = Math.toRadians(getYRot()), x = -Math.sin(a), z = Math.cos(a), down = way.x * x + way.z * z, left = way.x * z - way.z * x, up = Math.max(way.y, 0.05);
					yaw -= Mth.clamp((float) Math.toDegrees(Math.atan2(left, up)), -70, 70);
					pitch = (float) Math.toDegrees(Math.atan2(down, Math.hypot(left, up))) - low.bowed();
				} else {
					yaw += Mth.clamp(Mth.wrapDegrees(yaw(way, facing) - getYRot()), -70, 70);
					if (low.bowed() > 0) pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())) - low.bowed();
				}
			}
		} else if (to == null) {
			if (rest.sits()) facing = chair;
			// somebody who waits looks around a little
			if (random.nextInt(70) == 0) {
				glance = way.isEmpty() ? random.nextFloat() * 50 - 25 : 0;
				nod = random.nextFloat() * 14 - 4;
			}
			yaw = getYRot() + glance;
			pitch = nod;
		} else {
			Vec3 way = to.subtract(getEyePosition());
			yaw = yaw(way, facing);
			pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
			float off = Mth.wrapDegrees(yaw - facing);
			if (rest.sits()) {
				// on a chair the body can turn as well, but not all the way round
				float side = Mth.wrapDegrees(yaw - chair);
				facing = chair + (Math.abs(side) < 60 ? 0 : Mth.clamp(side - Math.signum(side) * 45, -75, 75));
			} else if (this.way.isEmpty() && Math.abs(off) > 48) facing = yaw;
			yaw = getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - getYRot()), -68, 68);
		}
		yHeadRot = Mth.approachDegrees(yHeadRot, yaw, fresh ? 360 : 9);
		setXRot(Mth.approach(getXRot(), Mth.clamp(pitch, -40, 45), fresh ? 180 : 5));
	}

	private boolean shownLow() {
		return shownNow().low();
	}

	private Gesture shownNow() {
		return Gesture.values()[Math.min(entityData.get(GESTURE) & 255, Gesture.values().length - 1)];
	}

	/** Where his head is, also when he lies or kneels. */
	public Vec3 head() {
		double ahead = 0, up = 1.54;
		switch (rest()) {
			case WOUNDED, GONE, FALLEN, SLEEP, COVERED -> {
				ahead = -0.94;
				up = 0.28;
			}
			case STRETCHER -> {
				ahead = -0.94;
				up = 0.94;
			}
			case PRONE -> {
				ahead = 0.94;
				up = 0.20;
			}
			case FLOOR -> {
				ahead = 0.14;
				up = 0.98;
			}
			case PRESS -> {
				ahead = 0.49;
				up = 1.06;
			}
			case CRADLE -> {
				ahead = 0.34;
				up = 1.14;
			}
			case KNEEL -> {
				ahead = 0.16;
				up = 1.22;
			}
			case DUCK -> {
				ahead = 0.34;
				up = 1.02;
			}
			default -> { }
		}
		double yaw = Math.toRadians(getYRot());
		return position().add(-Math.sin(yaw) * ahead * size(), up * size(), Math.cos(yaw) * ahead * size());
	}

	private static float yaw(Vec3 direction, float otherwise) {
		return direction.horizontalDistanceSqr() < 1e-4 ? otherwise : (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
	}

	/** The body follows the feet; the head is free. */
	@Override
	protected void tickHeadTurn(float wish) {
		yBodyRot += Mth.wrapDegrees(getYRot() - yBodyRot) * 0.4F;
	}

	// ---- nobody can do anything to him -----------------------------------------------------------------------------------------

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void pushEntities() {
	}

	/** Mods that show what somebody looks at, with hearts and all, leave him alone: he is no animal. It is only asked for that and for name tags. */
	@Override
	public boolean isInvisibleTo(Player player) {
		return true;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean attackable() {
		return false;
	}

	@Override
	public boolean canBeSeenAsEnemy() {
		return false;
	}

	@Override
	public HumanoidArm getMainArm() {
		return HumanoidArm.RIGHT;
	}

	@Override
	public Component getName() {
		return who().name(false);
	}

	@Override
	public boolean shouldShowName() {
		return false;
	}

	/** The story brings its people along; the land that is not needed any more must not keep them. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}
}
