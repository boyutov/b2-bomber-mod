package io.github.boyutov.b2.entity;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.flight.FlightModel;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.ControlPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.RadarPayload;
import io.github.boyutov.b2.net.VoicePayload;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.world.Blasts;
import io.github.boyutov.b2.world.Course;
import io.github.boyutov.b2.world.Land;
import io.github.boyutov.b2.world.Mission;
import io.github.boyutov.b2.world.Runway;
import io.github.boyutov.b2.world.Watch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The aircraft. The pilot's client flies it and reports every tick; the server owns everything that matters to others:
 * damage, bombs, the radar and the crash. Without a pilot the server lets it glide.
 */
public class B2Entity extends Entity implements Distant, Stand {
	public static final float CG = (float) FlightModel.CG_HEIGHT;

	/** Set by the pilot's client. */
	public static final int GEAR = 1, BAY = 2, BRAKE = 4, ENGINES = 8, GROUND = 16, STALL = 32;
	/** Set by the server. */
	public static final int DYING = 64, GEAR_BROKEN = 128, HATCH = 256, FIRE_LEFT = 512, FIRE_RIGHT = 1024, SPIN_LEFT = 2048;
	/** Flown by the game: an opponent for training. */
	public static final int OPPONENT = 4096;
	/** Doors that open for a rocket: between the engines, and under the root of the wing. Set by the server. */
	public static final int AFT = 65536, FLANK = 131072;
	/** Set by the pilot's client: aerobatics, everything is allowed; the trigger of the cannon; the brake parachute; the engines keep the speed of another aircraft. */
	public static final int STUNT = 8192, FIRE = 16384, CHUTE = 32768, BESIDE = 262144;
	private static final int PILOT_FLAGS = GEAR | BAY | BRAKE | ENGINES | GROUND | STALL | STUNT | FIRE | CHUTE | BESIDE;

	private static final EntityDataAccessor<Float> QX = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> QY = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> QZ = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> QW = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> POWER = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> LOAD = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> HULL = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ENGINE_LEFT = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ENGINE_RIGHT = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> WING_LEFT = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> WING_RIGHT = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> FLAGS = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> STORES = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> STICKS = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.INT);
	/** Counts how often something other than the physics moved the aircraft, for example a teleport command. */
	private static final EntityDataAccessor<Integer> MOVES = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.INT);

	/** Rockets in the low byte, bursts of decoys in the next one, rounds of the cannon above them. */
	private static final EntityDataAccessor<Integer> AMMO = SynchedEntityData.defineId(B2Entity.class, EntityDataSerializers.INT);
	public static final int ROCKETS = 4, DECOYS = 8;
	/** From how far away the radar sees other aircraft at least, blocks; everything else only appears when it is near. */
	public static final int FAR = 2000;

	/** From how far away a rocket finds its target, and from where on the pilots of the computer take one seriously, blocks. */
	public static final double LOCK = 2000, WARNED = 260;

	/** Rough boxes of the airframe in body axes, used for hits and for climbing aboard: x0 y0 z0 x1 y1 z1. */
	private static final double[][] BOXES = {
			{-4.6, 1.2, -10.2, 4.6, 5.3, 7}, {4.6, 2, -4.5, 14, 4.7, 8.5}, {-14, 2, -4.5, -4.6, 4.7, 8.5},
			{14, 2.6, 1, 26.2, 3.7, 9}, {-26.2, 2.6, 1, -14, 3.7, 9}, {5.2, 0, -0.6, 7.1, 2.6, 2.1}, {-7.1, 0, -0.6, -5.2, 2.6, 2.1}, {-1.7, 0, -9.4, 0.7, 2.2, -5}
	};

	/** Runs the local pilot's controls; set by the client part of the mod. */
	public static Consumer<B2Entity> localPilot = aircraft -> { };

	private static final double DT = 0.05;
	public final FlightModel flight = new FlightModel();
	public final LevelTerrain terrain;
	private final FlightModel.Controls idle = new FlightModel.Controls();
	private final InterpolationHandler interpolation = new InterpolationHandler(this, 3);
	private boolean ready;
	private int localFlags;
	/** Where the pilot points the cannon, as he reported it last. */
	private int gun;

	private final Quaternionf attitude = new Quaternionf(), attitudeOld = new Quaternionf(), attitudeTarget = new Quaternionf();
	private boolean attitudeKnown;
	/** When somebody from the story was last seen in it; only the client knows. */
	public int crewed = -1000;

	/** Moving parts, 0..1, now and one tick ago. {@code gear} is 0 when the wheels are down. */
	public float chute, chuteOld, gear, gearOld, bay, bayOld, aft, aftOld, flank, flankOld, hatch, hatchOld, aux = 1, auxOld = 1, brake, brakeOld, wheels, wheelsOld, launcherLeft, launcherLeftOld, launcherRight, launcherRightOld;
	public float pitchStick, pitchStickOld, rollStick, rollStickOld, yawStick, yawStickOld, steer, steerOld;
	/** Degrees by which the pilot's own view turns with the aircraft in this tick, only used by the game of the pilot. */
	public float takenAlong;
	private boolean animated;

	private int rocketPause, decoyPause;
	/** The doors behind the last rocket shut at this tick. */
	private int shut;
	/** Game time of the last rocket that an interceptor fired at this aircraft; they take turns. */
	long huntedAt;
	private Opponent opponent;
	private final Course course = new Course();
	private int silence, astray, impactPause, dropPause, dyingTicks, fireLeft, fireRight, drowning;
	/** The next sign to other pilots may be given from this tick on. */
	private int signed;
	private float worstImpact;
	/** How much of a knock or a hit reaches it, 1 as usual. The story spares somebody who fails at the same place again and again. */
	public float tender = 1;
	private Entity attacker;
	/** Who has flown it last, or has put it there. */
	private UUID owner;
	private boolean gone, light;
	/** Where the physics left the aircraft. */
	private Vec3 own;

	public B2Entity(EntityType<? extends B2Entity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.terrain = new LevelTerrain(level);
		this.idle.unmanned = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(QX, 0F).define(QY, 0F).define(QZ, 0F).define(QW, 1F).define(POWER, 0F).define(LOAD, 1F).define(HULL, 100F)
				.define(ENGINE_LEFT, 1F).define(ENGINE_RIGHT, 1F).define(WING_LEFT, 1F).define(WING_RIGHT, 1F)
				.define(FLAGS, GEAR | GROUND | HATCH).define(STORES, racks()).define(STICKS, 0).define(MOVES, 0).define(AMMO, maxRockets() | DECOYS << 8 | maxRounds() << 16);
	}

	// ---- state for everyone ------------------------------------------------------------------------------------------

	public boolean has(int flag) {
		return (flags() & flag) != 0;
	}

	public int flags() {
		int synced = entityData.get(FLAGS);
		return isLocalPilot() ? localFlags & PILOT_FLAGS | synced & ~PILOT_FLAGS : synced;
	}

	final void set(int flag, boolean on) {
		int f = entityData.get(FLAGS);
		entityData.set(FLAGS, on ? f | flag : f & ~flag);
	}

	final void setFlags(int flags) {
		entityData.set(FLAGS, flags);
	}

	/** Thrust of the engines, 0..1. */
	public float power() {
		return isLocalPilot() ? (float) flight.power : entityData.get(POWER);
	}

	public float load() {
		return isLocalPilot() ? (float) flight.loadFactor : entityData.get(LOAD);
	}

	public float hull() {
		return entityData.get(HULL);
	}

	public float engine(boolean left) {
		return entityData.get(left ? ENGINE_LEFT : ENGINE_RIGHT);
	}

	public float wing(boolean left) {
		return entityData.get(left ? WING_LEFT : WING_RIGHT);
	}

	/** Bit k: bomb k is aboard. 0-7 hang on the right launcher, 8-15 on the left one. */
	public int stores() {
		return entityData.get(STORES);
	}

	public int bombs() {
		return Integer.bitCount(stores() & 0xFFFF);
	}

	public int rockets() {
		return entityData.get(AMMO) & 0xFF;
	}

	/** Bursts of decoys that are left. */
	public int decoys() {
		return entityData.get(AMMO) >> 8 & 0xFF;
	}

	/** Rounds that are left for the cannon. */
	public int rounds() {
		return entityData.get(AMMO) >>> 16;
	}

	final void setAmmo(int rockets, int decoys) {
		setAmmo(rockets, decoys, rounds());
	}

	final void setAmmo(int rockets, int decoys, int rounds) {
		entityData.set(AMMO, Mth.clamp(rockets, 0, maxRockets()) | Mth.clamp(decoys, 0, DECOYS) << 8 | Mth.clamp(rounds, 0, maxRounds()) << 16);
	}

	public boolean isLocalPilot() {
		return level().isClientSide() && getFirstPassenger() instanceof Player player && player.isLocalPlayer();
	}

	public boolean isPilot(Entity entity) {
		return getFirstPassenger() == entity;
	}

	/** Velocity in blocks per second. That of somebody else's aircraft is told by the server: how far its picture moves in a tick depends on when the news arrive. */
	public Vec3 velocity() {
		return isLocalPilot() || !level().isClientSide() ? new Vec3(flight.vx, flight.vy, flight.vz) : getDeltaMovement().scale(20);
	}

	@Override
	public Quaternionf attitude(float partial) {
		return new Quaternionf(attitudeOld).slerp(attitude, partial);
	}

	/** A point of the airframe (body axes, origin on the ground under the centre of gravity) in the world. */
	@Override
	public Vec3 toWorld(double x, double y, double z, float partial) {
		Vector3f v = attitude(partial).transform(new Vector3f((float) x, (float) y - CG, (float) z));
		return new Vec3(Mth.lerp(partial, xo, getX()) + v.x, Mth.lerp(partial, yo, getY()) + CG + v.y, Mth.lerp(partial, zo, getZ()) + v.z);
	}

	public Vec3 toWorld(double x, double y, double z) {
		return toWorld(x, y, z, 1);
	}

	/** A direction of the world in body axes. */
	public Vec3 toBodyAxes(Vec3 direction) {
		return new Vec3(new Quaternionf(attitude).conjugate().transform(direction.toVector3f()));
	}

	private Vec3 toBody(Vec3 p) {
		Vector3f v = new Quaternionf(attitude).conjugate().transform(new Vector3f((float) (p.x - getX()), (float) (p.y - getY() - CG), (float) (p.z - getZ())));
		return new Vec3(v.x, v.y + CG, v.z);
	}

	// ---- what other aircraft do differently --------------------------------------------------------------------------

	protected double[][] boxes() {
		return BOXES;
	}

	/** Places for bombs, one bit each as in {@link #stores}. */
	public int racks() {
		return 0xFFFF;
	}

	public final int maxBombs() {
		return Integer.bitCount(racks());
	}

	public int maxRockets() {
		return ROCKETS;
	}

	/** Rounds for the cannon, 0 without one. */
	public int maxRounds() {
		return 0;
	}

	public int seats() {
		return 2;
	}

	/** Bombs fall out of a bay with doors. Without one the same switch chooses between cannon and bombs. */
	public boolean hasBay() {
		return true;
	}

	/** Bombs and rockets hang inside, behind doors that open by themselves. */
	public boolean internal() {
		return false;
	}

	/** From how much further away than the bomber it is noticed when it hides as well as it can. */
	public double echo() {
		return 1;
	}

	/** How easily it is noticed, compared with an ordinary aircraft; closed doors and wheels are part of the bargain. */
	public boolean stealthy() {
		return !has(BAY) && !has(GEAR);
	}

	/** Where a bomb leaves the aircraft, in body axes. */
	protected Vec3 rack(int bit) {
		return new Vec3(bit < 8 ? 1.26 : -1.26, 1.2, -0.8);
	}

	/** Where a rocket hangs. @param left how many are aboard before it goes */
	protected Vec3 rail(int left) {
		return new Vec3((left & 1) == 1 ? -8.5 : 8.5, 1.6, -1);
	}

	/** Distance of the camera behind the aircraft and above it, and the distance in aerobatics. */
	public double[] watch() {
		return new double[] {40, 4.5, 56};
	}

	/** What one gets back for picking it up. */
	protected Item item() {
		return B2Registry.AIRCRAFT_ITEM;
	}

	/** Width of the wings compared with the bomber. */
	public double size() {
		return 1;
	}

	/** What a hit counts for. */
	protected float frailty() {
		return 1;
	}

	/** How hard its rockets hit. */
	protected float punch() {
		return 1;
	}

	/** Name of whoever flies it, for the messages of the air combat. */
	public Component title() {
		return getFirstPassenger() instanceof Player p ? p.getDisplayName() : Component.translatable(has(OPPONENT) ? "b2.message.opponent_name" : "entity.b2.b2");
	}

	/** Whether the engines run and somebody is at the controls, for lights and sounds. */
	public boolean manned() {
		return !getPassengers().isEmpty() && !has(DYING);
	}

	/** Who has flown it last, or has put it there, or null. */
	public UUID owner() {
		return owner;
	}

	public void belongTo(Player player) {
		owner = player.getUUID();
	}

	/** Stands on the ground with nobody in it. */
	public boolean waits() {
		return has(GROUND) && !has(DYING) && getPassengers().isEmpty() && velocity().lengthSqr() < 1 && getType().canSerialize();
	}

	/** Distance from a point to the airframe. */
	public double reach(Vec3 point) {
		Vec3 p = toBody(point);
		double best = Double.MAX_VALUE;
		for (double[] b : boxes()) {
			double dx = Math.max(Math.max(b[0] - p.x, p.x - b[3]), 0), dy = Math.max(Math.max(b[1] - p.y, p.y - b[4]), 0), dz = Math.max(Math.max(b[2] - p.z, p.z - b[5]), 0);
			best = Math.min(best, dx * dx + dy * dy + dz * dz);
		}
		return Math.sqrt(best);
	}

	/** Distance along a line of sight to the airframe, or -1. */
	public double pick(Vec3 from, Vec3 direction, double limit) {
		return pick(from, direction, limit, 0);
	}

	/** @param grow by how much the airframe counts as larger than it is */
	double pick(Vec3 from, Vec3 direction, double limit, double grow) {
		Vec3 a = toBody(from), d = toBody(from.add(direction)).subtract(a);
		double best = -1;
		for (double[] b : boxes()) {
			double t0 = 0, t1 = limit;
			double[] o = {a.x, a.y, a.z}, r = {d.x, d.y, d.z};
			for (int i = 0; i < 3 && t0 <= t1; i++) {
				if (Math.abs(r[i]) < 1e-7) {
					if (o[i] < b[i] - grow || o[i] > b[i + 3] + grow) t1 = -1;
					continue;
				}
				double u = (b[i] - grow - o[i]) / r[i], v = (b[i + 3] + grow - o[i]) / r[i];
				t0 = Math.max(t0, Math.min(u, v));
				t1 = Math.min(t1, Math.max(u, v));
			}
			if (t0 <= t1 && (best < 0 || t0 < best)) best = t0;
		}
		return best;
	}

	// ---- every tick ---------------------------------------------------------------------------------------------------

	@Override
	public void tick() {
		if (!(level() instanceof ServerLevel server) || Land.below(server, this)) super.tick();
		attitudeOld.set(attitude);
		if (level() instanceof ServerLevel level) {
			tickServer(level);
		} else if (isLocalPilot()) {
			localPilot.accept(this);
			interpolation.cancel();
		} else {
			interpolation.interpolate();
			attitudeTarget.set(entityData.get(QX), entityData.get(QY), entityData.get(QZ), entityData.get(QW));
			if (attitudeKnown) {
				attitude.slerp(attitudeTarget, 0.4F).normalize();
			} else {
				attitude.set(attitudeTarget);
				attitudeOld.set(attitudeTarget);
				attitudeKnown = true;
			}
			int s = entityData.get(STICKS);
			flight.stickPitch = (byte) s / 127.0;
			flight.stickRoll = (byte) (s >> 8) / 127.0;
			flight.stickYaw = (byte) (s >> 16) / 127.0;
			flight.steering = (byte) (s >> 24) / 127.0;
		}
		animate();
	}

	private void animate() {
		chuteOld = chute;
		gearOld = gear;
		bayOld = bay;
		aftOld = aft;
		flankOld = flank;
		hatchOld = hatch;
		auxOld = aux;
		brakeOld = brake;
		launcherLeftOld = launcherLeft;
		launcherRightOld = launcherRight;
		wheelsOld = wheels;
		pitchStickOld = pitchStick;
		rollStickOld = rollStick;
		yawStickOld = yawStick;
		steerOld = steer;
		boolean down = has(GEAR), ground = has(GROUND);
		double speed = velocity().length();
		float step = animated ? 1 : 1000;
		gear = Mth.approach(gear, down ? 0 : 1, step / (float) flight.frame.gearTicks);
		bay = Mth.approach(bay, has(BAY) ? 1 : 0, step / (hasBay() ? 32F : internal() ? 11F : 8F));
		aft = Mth.approach(aft, has(AFT) ? 1 : 0, has(AFT) ? step / 5F : step / 9F);
		flank = Mth.approach(flank, has(FLANK) ? 1 : 0, has(FLANK) ? step / 4F : step / 9F);
		chute = Mth.approach(chute, has(CHUTE) ? 1 : 0, has(CHUTE) ? step / 12F : 1);
		hatch = Mth.approach(hatch, has(HATCH) ? 1 : 0, step / 24F);
		aux = Mth.approach(aux, down && speed < 42 && has(ENGINES) || ground ? 1 : 0, step / 22F);
		brake = Mth.approach(brake, has(BRAKE) && !(ground && speed < 1) ? 1 : 0, step / 14F);
		launcherRight = Mth.approach(launcherRight, 45 * Integer.numberOfTrailingZeros(stores() & 0xFF | 0x100) % 360, step * 5);
		launcherLeft = Mth.approach(launcherLeft, 45 * Integer.numberOfTrailingZeros(stores() >> 8 & 0xFF | 0x100) % 360, step * 5);
		if (ground) wheels += (float) (speed * 0.05 / 0.5);
		pitchStick = (float) flight.stickPitch;
		rollStick = (float) flight.stickRoll;
		yawStick = (float) flight.stickYaw;
		steer = (float) flight.steering;
		if (!animated) {
			animated = true;
			animate();
		}
	}

	/** The local pilot's client moved the aircraft. */
	public void flown(int flags) {
		localFlags = flags;
		attitude.set((float) flight.qx, (float) flight.qy, (float) flight.qz, (float) flight.qw);
		setPos(flight.x, flight.y - CG, flight.z);
		face();
	}

	/** @param gun where the cannon points, see {@link ControlPayload#gun} */
	public ControlPayload report(int gun) {
		return new ControlPayload(getId(), getX(), getY(), getZ(), (float) flight.vx, (float) flight.vy, (float) flight.vz, (float) flight.qx, (float) flight.qy, (float) flight.qz, (float) flight.qw,
				(float) flight.power, (float) flight.loadFactor, localFlags, sticks(), (float) flight.wheelImpact, (float) flight.hullImpact, flight.hullPoint, moves(), gun);
	}

	public int moves() {
		return entityData.get(MOVES);
	}

	private int sticks() {
		return stick(flight.stickPitch) | stick(flight.stickRoll) << 8 | stick(flight.stickYaw) << 16 | stick(flight.steering) << 24;
	}

	private static int stick(double v) {
		return (int) Math.round(Mth.clamp(v, -1, 1) * 127) & 0xFF;
	}

	private void face() {
		// straight up or down there is no heading, so the last one is kept
		if (Math.abs(flight.pitch()) < Math.toRadians(80)) setYRot((float) Math.toDegrees(flight.heading()));
		setXRot((float) -Math.toDegrees(flight.pitch()));
	}

	/** Whether the pilot's game has done that. An aircraft that it has lost sight of and found again is a new one for it. */
	public boolean ready() {
		return ready;
	}

	/** Takes position, attitude and speed over into the physics; needed before this side starts to fly the aircraft. */
	public void readyToFly() {
		Vec3 at = position();
		if (level().isClientSide()) {
			localFlags = entityData.get(FLAGS);
			// the newest place the server named, not the one that the picture has got to or that this side has flown to
			at = getPositionCodec().getBase();
			setPos(at.x, at.y, at.z);
			flight.power = entityData.get(POWER);
			ready = true;
		}
		flight.x = at.x;
		flight.y = at.y + CG;
		flight.z = at.z;
		Quaternionf q = new Quaternionf(entityData.get(QX), entityData.get(QY), entityData.get(QZ), entityData.get(QW));
		flight.qx = q.x;
		flight.qy = q.y;
		flight.qz = q.z;
		flight.qw = q.w;
		flight.gear = 1 - gear;
		flight.bay = bay;
		damageToFlight();
	}

	/** What the damage does to the handling. */
	public void damageToFlight() {
		flight.engineLeft = has(DYING) ? 0 : engineThrust(engine(true));
		flight.engineRight = has(DYING) ? 0 : engineThrust(engine(false));
		flight.wingLeft = 0.45 + 0.55 * wing(true);
		flight.wingRight = 0.45 + 0.55 * wing(false);
		flight.authority = has(DYING) ? 0 : hull() < 25 ? 0.65 : hull() < 50 ? 0.85 : 1;
		flight.spinDirection = has(SPIN_LEFT) ? -1 : 1;
		flight.gearBroken = has(GEAR_BROKEN);
	}

	private static double engineThrust(float health) {
		return health <= 0 ? 0 : health < 0.5F ? 0.35 + health * 0.7 : 1;
	}

	// ---- server ----------------------------------------------------------------------------------------------------------

	private void tickServer(ServerLevel level) {
		if (gone) {
			discard();
			return;
		}
		if (movedByOthers()) {
			// go on from there, and let the pilot's game do the same; a teleport takes the speed away, but not from an aircraft in the air
			if (terrain.surface(getX(), getY() + 1, getZ(), 8) != FlightModel.Terrain.NONE) flight.stop();
			setDeltaMovement(flight.vx / 20, flight.vy / 20, flight.vz / 20);
			readyToFly();
			entityData.set(MOVES, moves() + 1);
		}
		own = position();
		ServerPlayer pilot = getFirstPassenger() instanceof ServerPlayer player ? player : null;
		if (pilot == null) {
			// whoever stands there waits until the land is back
			if (!has(GROUND) || Land.here(level, getX(), getZ())) glide(level);
		} else {
			if (++silence == 40) flight.stop();
			belongTo(pilot);
			course.tick(level, this, pilot);
		}
		attitude.set((float) flight.qx, (float) flight.qy, (float) flight.qz, (float) flight.qw).normalize();
		entityData.set(QX, attitude.x);
		entityData.set(QY, attitude.y);
		entityData.set(QZ, attitude.z);
		entityData.set(QW, attitude.w);
		entityData.set(POWER, (float) flight.power);
		entityData.set(LOAD, (float) flight.loadFactor);
		entityData.set(STICKS, sticks());

		double speed = velocity().length();
		set(HATCH, pilot == null && has(GROUND) && speed < 0.3 && !has(DYING) && opens());
		if (dropPause > 0) dropPause--;
		if (rocketPause > 0) rocketPause--;
		if (decoyPause > 0) decoyPause--;
		if (tickCount > shut && (has(AFT) || has(FLANK))) {
			set(AFT, false);
			set(FLANK, false);
		}
		if (pilot == null) set(FIRE, false);
		else if (has(FIRE) && rounds() > 0 && !has(BAY) && !has(DYING)) fire(level, pilot);
		if (tickCount % 40 == 0 && has(GROUND) && speed < 0.5 && (rockets() < maxRockets() || decoys() < DECOYS || rounds() < maxRounds())) rearm(level, pilot);
		if (tickCount % 20 == 0 && has(GROUND) && speed < 0.5 && bombs() < maxBombs() && Mission.supplies(this)) entityData.set(STORES, stores() | Integer.lowestOneBit(~stores() & racks()));
		if (impactPause > 0 && --impactPause == 0) worstImpact = 0;
		if (speed > 5) brushAside(level);
		burn(level);
		if (!Land.here(level, getX(), getZ()) || level.getFluidState(BlockPos.containing(getX(), getY() - 0.2, getZ())).isEmpty()) drowning = 0;
		else if (++drowning > 60 && drowning % 20 == 0) damage(level, 4, 0);
		if (pilot != null && tickCount % 10 == 0) scan(level, pilot);
	}

	/** A command or another mod has put the aircraft somewhere else since the last tick. */
	private boolean movedByOthers() {
		return own != null && own.distanceToSqr(position()) > 1;
	}

	/** Moves an aircraft without a pilot for one tick. */
	protected void glide(ServerLevel level) {
		silence = 0;
		boolean competes = has(OPPONENT) && !has(DYING);
		if (competes) {
			if (opponent == null) opponent = new Opponent(this);
			opponent.think(level);
			if (tickCount % 600 == 0) setAmmo(rockets() + 1, decoys() + 1);
		}
		boolean still = has(GROUND) && flight.vx * flight.vx + flight.vy * flight.vy + flight.vz * flight.vz < 0.0025 && tickCount > 40;
		if (still && tickCount % 20 != 0) return;   // parked: wake up once a second in case the ground was dug away
		if (tickCount <= 1) readyToFly();
		damageToFlight();
		idle.gearDown = has(GEAR);
		idle.bayOpen = false;
		idle.throttle = 0;
		flight.tick(competes ? opponent.controls : idle, terrain);
		if (still && flight.onGround && Math.abs(flight.y - CG - getY()) < 0.01) {
			flight.stop();
			return;
		}
		follow(level, competes && opponent.controls.free);
		impact(level, (float) flight.wheelImpact, (float) flight.hullImpact, flight.hullPoint);
	}

	/** Puts the entity where the physics has moved the aircraft. */
	final void follow(ServerLevel level, boolean stunt) {
		set(BAY, false);
		set(ENGINES, flight.power > 0.02);
		set(BRAKE, false);
		set(STUNT, stunt);
		set(FIRE, false);
		set(CHUTE, false);
		set(BESIDE, follows());
		set(GROUND, flight.onGround);
		set(STALL, flight.stalled);
		setPos(flight.x, flight.y - CG, flight.z);
		own = position();
		face();
		setDeltaMovement(flight.vx / 20, flight.vy / 20, flight.vz / 20);
		if (has(OPPONENT) || !flight.onGround) Land.keepGoing(level, this);
		// it comes down where the land has not been made yet
		if (!flight.onGround && (!has(OPPONENT) || has(DYING)) && !Land.here(level, getX(), getZ()) && getY() < Land.height(level, getX(), getZ())) explode(level);
	}

	public void receive(ControlPayload p) {
		if (!p.valid() || p.moves() != moves() || movedByOthers() || isRemoved() || gone || !(level() instanceof ServerLevel level)) return;
		if (distanceToSqr(p.x(), p.y(), p.z()) > 96 * 96) {
			// the pilot's game is somewhere else and does not come back by itself: let it go on from here
			if (++astray > 20) {
				astray = 0;
				entityData.set(MOVES, moves() + 1);
			}
			return;
		}
		astray = 0;
		silence = 0;
		flight.x = p.x();
		flight.y = p.y() + CG;
		flight.z = p.z();
		flight.vx = p.vx();
		flight.vy = p.vy();
		flight.vz = p.vz();
		flight.qx = p.qx();
		flight.qy = p.qy();
		flight.qz = p.qz();
		flight.qw = p.qw();
		flight.power = Mth.clamp(p.power(), 0, 1);
		flight.loadFactor = p.load();
		flight.stickPitch = (byte) p.sticks() / 127.0;
		flight.stickRoll = (byte) (p.sticks() >> 8) / 127.0;
		flight.stickYaw = (byte) (p.sticks() >> 16) / 127.0;
		flight.steering = (byte) (p.sticks() >> 24) / 127.0;
		gun = p.gun();
		int f = entityData.get(FLAGS);
		entityData.set(FLAGS, f & ~PILOT_FLAGS | p.flags() & PILOT_FLAGS);
		setPos(p.x(), p.y(), p.z());
		own = position();
		face();
		setDeltaMovement(p.vx() / 20, p.vy() / 20, p.vz() / 20);
		// the crew comes along at once: the game only moves what is near a player, so an aircraft that has got away from its own pilot would never be moved again
		for (Entity e : getPassengers()) {
			positionRider(e);
			if (e instanceof ServerPlayer player) level.getChunkSource().move(player);
		}
		impact(level, p.wheelImpact(), p.hullImpact(), p.hullPoint());
	}

	/** Touching the ground or something solid. */
	final void impact(ServerLevel level, float wheel, float hull, int point) {
		float felt = 0.5F + tender / 2;
		wheel *= felt;
		hull *= felt;
		if (tickCount < 20 || impactPause > 0 && Math.max(wheel, hull) < worstImpact + 1) return;
		boolean bad = false;
		if (wheel > 5 && !has(GEAR_BROKEN)) {
			if (wheel > 13) {
				explode(level);
				return;
			}
			bad = true;
			damage(level, (wheel - 5) * 5, 0);
			if (wheel > 8.5F) {
				set(GEAR_BROKEN, true);
				Net.blast(level, new BlastPayload(BlastPayload.BURST, toWorld(0, 0.5, 0), 0.6F, velocity().scale(0.3)));
			}
		}
		if (hull > 2.2F) {
			if (hull > 15 || has(DYING) && hull > 4) {
				explode(level);
				return;
			}
			bad = true;
			double side = point >= 0 && point < flight.frame.hull.length ? flight.frame.hull[point][0] : 0;
			damage(level, (hull - 2.2F) * 4.5F, side < -5 ? -1 : side > 5 ? 1 : 0);
		}
		if (bad) {
			worstImpact = Math.max(wheel, hull);
			impactPause = 10;
			level.playSound(null, getX(), getY(), getZ(), B2Registry.sound("crash"), SoundSource.NEUTRAL, 3, 0.9F + random.nextFloat() * 0.2F);
		}
	}

	/** Leaves and plants in the way of the wings are torn off. */
	private void brushAside(ServerLevel level) {
		for (double[] h : flight.frame.hull) {
			BlockPos at = BlockPos.containing(toWorld(h[0], h[1], h[2]));
			if (!Land.here(level, at.getX(), at.getZ())) continue;
			for (int i = 0; i < 2; i++) {
				BlockPos p = at.below(i);
				BlockState state = level.getBlockState(p);
				if (!state.isAir() && !state.is(Blocks.LIGHT) && state.getFluidState().isEmpty() && LevelTerrain.yields(state)) level.destroyBlock(p, false, this);
			}
		}
	}

	private void burn(ServerLevel level) {
		if (fireLeft > 0 && --fireLeft == 0) set(FIRE_LEFT, false);
		if (fireRight > 0 && --fireRight == 0) set(FIRE_RIGHT, false);
		if (has(FIRE_LEFT) && fireLeft == 0) fireLeft = 260;
		if (has(FIRE_RIGHT) && fireRight == 0) fireRight = 260;
		int fires = (fireLeft > 0 ? 1 : 0) + (fireRight > 0 ? 1 : 0);
		if (fires > 0 && tickCount % 10 == 0 && !has(DYING)) damage(level, 0.6F * fires, 0);
		if (!has(DYING)) return;
		dyingTicks++;
		// parts keep giving way on the way down
		if (random.nextInt(16) == 0) {
			Vec3 at = toWorld((random.nextDouble() - 0.5) * 26 * size(), 3.4, 1 + random.nextDouble() * 6);
			Net.blast(level, new BlastPayload(BlastPayload.BURST, at, 0.5F + random.nextFloat() * 0.5F, velocity()));
		}
		if (has(GROUND) && dyingTicks > 50 || dyingTicks > 900) explode(level);
	}

	/** @param side -1 left wing, 1 right wing, 0 anywhere */
	final void damage(ServerLevel level, float points, int side) {
		if (points <= 0 || gone || !vulnerable()) return;
		if (getFirstPassenger() instanceof ServerPlayer && Story.watching(level)) return;
		points *= frailty() * tender;
		if (hasLuckyCrew()) points *= 0.6F;
		float before = hull();
		if (points > 1.5F && !has(DYING)) {
			float share = points / frailty() / 45 * (0.7F + random.nextFloat());
			int part = side != 0 ? 4 : random.nextInt(7);
			if (part == 4 || part == 5) hitWing(side != 0 ? side < 0 : random.nextBoolean(), share);
			else if (part < 4) hitEngine(level, random.nextBoolean(), share * (light ? 0.8F : 1.5F));
		}
		entityData.set(HULL, Math.max(0, before - points));
		if (hull() > 0 || has(DYING)) return;
		if (bursts(points) || has(GROUND) && velocity().length() < 8 && points > 25) {
			explode(level);
			return;
		}
		set(DYING, true);
		set(SPIN_LEFT, wing(true) < wing(false) || wing(true) == wing(false) && random.nextBoolean());
		hitEngine(level, true, 1);
		hitEngine(level, false, 1);
		Net.blast(level, new BlastPayload(BlastPayload.BURST, toWorld((has(SPIN_LEFT) ? -6 : 6) * size(), 3.6, 2), 1.6F, velocity()));
	}

	/** False when nothing can harm it. */
	protected boolean vulnerable() {
		return true;
	}

	/** It keeps a place beside somebody else: nobody can be led by it. */
	protected boolean follows() {
		return false;
	}

	/** Whether the hatch opens while nobody is aboard. */
	protected boolean opens() {
		return true;
	}

	/** The radar does not show it at all. */
	public boolean unseen() {
		return false;
	}

	/** An enemy on every radar. */
	public boolean hostile() {
		return false;
	}

	/** Whether the last hit tears the aircraft apart at once; otherwise it falls burning. */
	protected boolean bursts(float points) {
		return points > 60;
	}

	/** Creative players still want to see something: the aircraft of a creative pilot is a little tougher. */
	private boolean hasLuckyCrew() {
		return getFirstPassenger() instanceof Player player && player.getAbilities().instabuild;
	}

	private void hitWing(boolean left, float share) {
		EntityDataAccessor<Float> key = left ? WING_LEFT : WING_RIGHT;
		entityData.set(key, Math.max(0, entityData.get(key) - share));
	}

	private void hitEngine(ServerLevel level, boolean left, float share) {
		EntityDataAccessor<Float> key = left ? ENGINE_LEFT : ENGINE_RIGHT;
		float before = entityData.get(key), after = Math.max(0, before - share);
		entityData.set(key, after);
		if (after < 0.3F && before >= 0.3F) {
			set(left ? FIRE_LEFT : FIRE_RIGHT, true);
			Net.blast(level, new BlastPayload(BlastPayload.BURST, toWorld((left ? -4 : 4) * size(), 4, 4), 0.9F, velocity()));
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved() || gone || isInvulnerableToBase(source)) return false;
		if (source.getEntity() instanceof Player player && source.isDirect() && player.getAbilities().instabuild && player.isSecondaryUseActive()) {
			discard();
			return true;
		}
		if (source.getEntity() != null) attacker = source.getEntity();
		float factor = source.is(DamageTypeTags.IS_EXPLOSION) ? 0.8F : source.is(DamageTypeTags.IS_PROJECTILE) ? 0.6F : 0.15F;
		if (amount * factor > 0.4F) level.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_GOLEM_HURT, SoundSource.NEUTRAL, 1.5F, 0.6F);
		damage(level, amount * factor, 0);
		return true;
	}

	/** Explosions and wreckage. */
	protected void wreck(ServerLevel level, Entity attacker) {
		Blasts.crash(level, this, attacker);
	}

	/** Shot down or crashed, not just picked up. */
	public boolean wrecked() {
		return gone || has(DYING);
	}

	/** A splinter from the ground. */
	public void graze(ServerLevel level, float points) {
		if (isRemoved() || has(DYING)) return;
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_GOLEM_HURT, SoundSource.NEUTRAL, 2, 0.7F);
		damage(level, points, 0);
	}

	/** The end: the aircraft bursts, the fuel and the remaining bombs follow, wreckage flies. */
	public void explode(ServerLevel level) {
		if (gone) return;
		gone = true;
		List<Entity> crew = new ArrayList<>(getPassengers());
		ejectPassengers();
		for (Entity e : crew) perish(level, e);
		wreck(level, attacker);
		discard();
	}

	/** Whoever is still aboard dies, on peaceful as well; only the game mode saves a creative player. What the dead carried does not burn. */
	private void perish(ServerLevel level, Entity person) {
		// the nose may be deep in the ground by now
		Vec3 at = Blasts.settle(level, person.position());
		if (at.y > person.getY()) person.teleportTo(at.x, at.y, at.z);
		// where players cannot harm each other nobody is to blame, but it is a crash all the same
		boolean blame = !(attacker instanceof Player enemy) || enemy != person && person instanceof Player victim && victim.canHarmPlayer(enemy);
		person.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(B2Registry.CRASH), blame ? attacker : null), Float.MAX_VALUE);
		if (person.isAlive()) return;
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, person.getBoundingBox().inflate(3), i -> i.tickCount == 0)) item.setInvulnerable(true);
	}

	private void scan(ServerLevel level, ServerPlayer pilot) {
		double wide = flight.frame.nimble() ? 800 : 520, far = Math.max(FAR, Watch.reach(pilot));
		// aircraft are seen from very far, unless they stand somewhere on the ground
		List<Entity> seen = new ArrayList<>(Land.aloft(level, B2Entity.class, AABB.ofSize(position(), far * 2, far, far * 2), a -> a != this && a.isAlive() && !a.unseen() && a.position().subtract(position()).horizontalDistance() < (a.has(GROUND) ? wide / 2 : far)));
		List<LivingEntity> creatures = level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(position(), wide, 700, wide), e -> e.isAlive() && !e.isSpectator() && !(e.getRootVehicle() instanceof B2Entity)
				&& e.getY() > (Land.here(level, e.getX(), e.getZ()) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, e.getBlockX(), e.getBlockZ()) : Land.height(level, e.getX(), e.getZ())) - 3);
		creatures.sort(Comparator.comparingDouble(e -> e.distanceToSqr(this)));
		seen.addAll(creatures);
		List<RadarPayload.Contact> contacts = new ArrayList<>();
		for (Entity e : seen) {
			if (contacts.size() == RadarPayload.LIMIT) break;
			int kind = e instanceof B2Entity a && a.hostile() ? RadarPayload.FIGHTER : e instanceof JetEntity ? RadarPayload.JET : e instanceof B2Entity ? RadarPayload.AIRCRAFT : e instanceof Player ? RadarPayload.PLAYER : e instanceof Enemy ? RadarPayload.HOSTILE : RadarPayload.NEUTRAL;
			contacts.add(new RadarPayload.Contact(e.getId(), kind, (float) e.getX(), (float) e.getY(), (float) e.getZ(), e.getYRot()));
		}
		RadarPayload payload = new RadarPayload(contacts);
		for (Entity e : getPassengers()) if (e instanceof ServerPlayer player) ServerPlayNetworking.send(player, payload);
	}

	/** The pilot rocks the wings or does something else that the others are meant to see. */
	public void sign(ServerPlayer player, int which) {
		if (which < 0 || which > ActionPayload.WHEELS || tickCount < signed || has(DYING) || !(level() instanceof ServerLevel level)) return;
		signed = tickCount + 40;
		Story.deed(player, which == ActionPayload.WINGS ? "wings" : which == ActionPayload.NOSE ? "nose" : "wheels");
		String[] names = {"wings", "nose", "wheels"};
		for (B2Entity other : Land.aloft(level, B2Entity.class, getBoundingBox().inflate(700), a -> a != this)) {
			for (Entity e : other.getPassengers()) {
				if (!(e instanceof ServerPlayer friend)) continue;
				friend.displayClientMessage(Component.translatable("b2.sign." + names[which], player.getDisplayName()), true);
				ServerPlayNetworking.send(friend, new VoicePayload("sign", 0));
			}
		}
	}

	public void release(ServerPlayer player, ActionPayload action) {
		if (dropPause > 0 || bay < 0.85F || has(DYING) || !hasBay() && has(GROUND) || !(level() instanceof ServerLevel level)) return;
		int right = stores() & 0xFF, left = stores() >> 8 & 0xFF;
		if (right == 0 && left == 0) return;
		boolean fromRight = Integer.bitCount(right) >= Integer.bitCount(left);
		int bit = Integer.numberOfTrailingZeros(fromRight ? right : left) + (fromRight ? 0 : 8);
		entityData.set(STORES, stores() & ~(1 << bit));
		dropPause = 7;
		Story.deed(player, "bomb");
		BombEntity bomb = new BombEntity(B2Registry.BOMB, level);
		Vec3 rack = rack(bit);
		bomb.launch(this, player, toWorld(rack.x, rack.y, rack.z), velocity());
		if (action.action() == ActionPayload.DROP_AT_ENTITY) bomb.aimAt(level.getEntity(action.target()));
		else if (action.action() == ActionPayload.DROP_AT_POINT) bomb.aimAt(new Vec3(action.x(), action.y(), action.z()));
		level.addFreshEntity(bomb);
		level.playSound(null, getX(), getY(), getZ(), B2Registry.sound("bomb_release"), SoundSource.NEUTRAL, 1.6F, 1);
	}

	// ---- air combat --------------------------------------------------------------------------------------------------------

	/** The rule for both sides in a near fight: the target is in front, not too close and not so far away that it gets away. */
	public boolean mayShoot(Vec3 target) {
		return inFront(target, 280, 0.34);
	}

	boolean mayShoot(B2Entity target) {
		// a little generous: the pilot's game saw everything a moment earlier
		return inFront(target.toWorld(0, 3, 0), 300, 0.25);
	}

	private boolean inFront(Vec3 target, double far, double cosine) {
		Vec3 middle = toWorld(0, 3, 0), to = target.subtract(middle);
		double distance = to.length();
		return distance > 30 && distance < far && to.dot(toWorld(0, 3, -1).subtract(middle)) > distance * cosine;
	}

	/** A rocket can follow something from here: it is ahead, near enough to be reached and not so near that the rocket would miss it. */
	public boolean mayFollow(Vec3 target) {
		return inFront(target, LOCK, 0.34);
	}

	/** Something lies in the direction in which a rocket could follow it, but too far away. */
	public boolean outOfReach(Vec3 target) {
		return !mayFollow(target) && inFront(target, 1e6, 0.34);
	}

	/** The pilot pressed the key for a rocket. It goes after what he has chosen if that is ahead, and straight on otherwise. */
	public void shoot(ServerPlayer by, ActionPayload order) {
		Entity prey = order.action() == ActionPayload.ROCKET ? level().getEntity(order.target()) : null;
		if (prey == this || prey != null && !inFront(prey instanceof B2Entity other ? other.toWorld(0, 3, 0) : prey.position(), LOCK + 80, 0.25)) prey = null;
		Player pilot = prey instanceof Player p ? p : prey != null && prey.getFirstPassenger() instanceof Player p ? p : null;
		if (pilot != null && !by.canHarmPlayer(pilot)) {
			by.displayClientMessage(Component.translatable("b2.message.no_fight"), true);
			return;
		}
		Vec3 goal = order.action() == ActionPayload.ROCKET_AT_POINT ? new Vec3(order.x(), order.y(), order.z()) : null;
		shoot(by, prey, goal != null && inFront(goal, LOCK + 80, 0.25) ? goal : null);
	}

	/** @param by the pilot, or null for the training opponent, @param prey what the rocket shall follow, or null, @param goal the place it shall hit, or null */
	void shoot(ServerPlayer by, Entity prey, Vec3 goal) {
		if (rockets() == 0 || rocketPause > 0 || has(DYING) || !(level() instanceof ServerLevel level)) return;
		rocketPause = by == null ? 24 : 12;
		if (!internal()) {
			launch(level, by, prey, goal);
			return;
		}
		// first the doors, then the rocket
		boolean rear = rockets() > 2, open = rear ? aft == 1 : flank == 1;
		set(rear ? AFT : FLANK, true);
		shut = tickCount + 24;
		Blasts.later(level, open ? 1 : 5, () -> {
			if (!isRemoved() && !gone && !has(DYING) && rockets() > 0) launch(level, by, prey == null || prey.isAlive() ? prey : null, goal);
		});
	}

	private void launch(ServerLevel level, ServerPlayer by, Entity prey, Vec3 goal) {
		if (by != null) Story.deed(by, "rocket");
		Vec3 rail = rail(rockets());
		setAmmo(rockets() - 1, decoys());
		RocketEntity rocket = new RocketEntity(B2Registry.ROCKET, level);
		// the pilot's game shows the rocket a little late, so it starts where his aircraft is by then
		Vec3 start = toWorld(rail.x, rail.y, rail.z).add(velocity().scale(by == null ? 0 : 0.15)), way = aimOfGun(gun, 1);
		// from the ground it climbs a little and is not pushed down out of the bay
		boolean standing = has(GROUND);
		if (standing) way = way.add(0, 0.05, 0).normalize();
		rocket.launch(this, by, prey, goal, way, start, velocity(), internal() && !standing ? toWorld(0, -0.42, 0).subtract(toWorld(0, 0, 0)) : Vec3.ZERO);
		level.addFreshEntity(rocket);
		if (goal != null) Mission.expect(level, goal);
		level.playSound(null, getX(), getY(), getZ(), B2Registry.sound("rocket_launch"), SoundSource.NEUTRAL, 6, 1);
		// the rocket itself may still be too far away for the other pilot's game to know it
		if (prey instanceof B2Entity && prey.getFirstPassenger() instanceof ServerPlayer pilot) ServerPlayNetworking.send(pilot, new VoicePayload("rocket", 0));
	}

	/** One round of the cannon in the nose. */
	private void fire(ServerLevel level, ServerPlayer pilot) {
		setAmmo(rockets(), decoys(), rounds() - 1);
		Story.deed(pilot, "cannon");
		Vec3 muzzle = muzzle(1);
		Cannon.fire(level, this, pilot, muzzle, aimOfGun(gun, 1));
	}

	/** Mouth of the cannon. */
	public Vec3 muzzle(float partial) {
		return toWorld(0, 3, -10, partial);
	}

	/** Direction of the cannon in the world. @param gun as in {@link ControlPayload#gun} */
	public Vec3 aimOfGun(int gun, float partial) {
		Vec3 from = toWorld(0, 0, 0, partial);
		return toWorld((short) gun / 10000.0, (short) (gun >> 16) / 10000.0, -1, partial).subtract(from).normalize();
	}

	/** Hit by a round of a cannon. */
	void riddled(ServerLevel level, ServerPlayer by, B2Entity from) {
		if (gone || isRemoved()) return;
		if (by != null && !vulnerable()) Story.deed(by, "friend");
		if (by != null) attacker = by;
		boolean flying = !has(DYING);
		Component loser = title();
		light = true;
		damage(level, (hasLuckyCrew() ? 1 / 0.6F : 1) * (3.6F + random.nextFloat() * 1.2F), 0);
		light = false;
		if (flying && (gone || has(DYING))) announce(level, by, from, loser);
	}

	private void announce(ServerLevel level, ServerPlayer by, B2Entity from, Component loser) {
		// there the others say it over the radio
		if (Story.of(level) != null) return;
		Component winner = by != null ? by.getDisplayName() : from != null ? from.title() : Component.translatable("b2.message.opponent_name");
		level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("b2.message.shot_down", winner, loser), false);
	}

	/** Six burning decoys to both sides; every rocket behind the aircraft may fall for one, more likely in a hard turn. */
	public void throwDecoys() {
		if (decoys() == 0 || decoyPause > 0 || has(DYING) || has(GROUND) || !(level() instanceof ServerLevel level)) return;
		setAmmo(rockets(), decoys() - 1);
		if (getFirstPassenger() instanceof ServerPlayer pilot) Story.deed(pilot, "decoys");
		decoyPause = 18;
		for (int i = 0; i < 6; i++) {
			int n = i;
			Blasts.later(level, 1 + i / 2 * 3, () -> {
				if (!isRemoved()) toss(level, n);
			});
		}
		level.playSound(null, getX(), getY(), getZ(), B2Registry.sound("decoys"), SoundSource.NEUTRAL, 5, 1);
	}

	private void toss(ServerLevel level, int n) {
		int side = n % 2 == 0 ? -1 : 1;
		DecoyEntity decoy = new DecoyEntity(B2Registry.DECOY, level);
		Vec3 out = toWorld(side * (11 + random.nextDouble() * 6), -6 - random.nextDouble() * 3, 2).subtract(toWorld(0, 0, 0));
		decoy.toss(toWorld(side * 5 * size(), 2.2, 6), velocity().scale(0.55).add(out));
		level.addFreshEntity(decoy);
		if (n != 1) return;
		for (RocketEntity rocket : Land.aloft(level, RocketEntity.class, getBoundingBox().inflate(180), r -> r.prey() == getId())) rocket.tempt(decoy, dodges() ? 0.75F : 0.5F);
	}

	/** Whether the aircraft is hard to follow: in a hard turn, or turning quickly about its nose. */
	public boolean dodges() {
		return load() > flight.frame.hardTurn || has(STUNT) && 2 * Math.acos(Math.min(1, Math.abs(attitudeOld.dot(attitude)))) > Math.toRadians(3);
	}

	/** The nearest rocket that is after this aircraft, or null as long as they are far away. */
	RocketEntity pursuer(ServerLevel level) {
		RocketEntity best = null;
		for (RocketEntity r : Land.aloft(level, RocketEntity.class, getBoundingBox().inflate(WARNED), r -> r.prey() == getId())) if (best == null || r.distanceToSqr(this) < best.distanceToSqr(this)) best = r;
		return best;
	}

	/** A rocket found its way. Two or three of them bring the bomber down. @param from the aircraft that carried it */
	void struck(ServerLevel level, Vec3 at, ServerPlayer by, B2Entity from) {
		if (gone || isRemoved()) return;
		if (by != null && !vulnerable()) Story.deed(by, "friend");
		if (by != null) attacker = by;
		boolean flying = !has(DYING);
		Component loser = title();
		double side = toBody(at).x;
		float points = (46 + random.nextFloat() * 10) * (from == null ? 1 : from.punch());
		// a small rocket scratches an engine rather than tearing it off
		light = from != null && from.punch() < 0.9F;
		// creative pilots are tougher against bumps, not against rockets
		damage(level, hasLuckyCrew() ? points / 0.6F : points, side < -6 * size() ? -1 : side > 6 * size() ? 1 : 0);
		light = false;
		if (flying && (gone || has(DYING))) announce(level, by, from, loser);
	}

	/** Rockets and decoys come back while the aircraft stands on a runway. */
	private void rearm(ServerLevel level, ServerPlayer pilot) {
		if (level.getAttachedOrElse(B2Registry.RUNWAYS, List.<Runway>of()).stream().noneMatch(r -> r.contains(position()))) return;
		setAmmo(rockets() + 1, decoys() + 1, rounds() + 25);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 0.8F, 1.1F);
		if (pilot != null && rockets() == maxRockets() && decoys() == DECOYS && rounds() == maxRounds()) ServerPlayNetworking.send(pilot, new VoicePayload("rearmed", 0));
	}

	/** Puts a training opponent into the air, already flying. */
	public void sendOff(double x, double y, double z, float yaw) {
		double r = Math.toRadians(yaw), speed = 42;
		gear = gearOld = 1;
		setFlags(ENGINES | OPPONENT);
		place(x, y, z, yaw);
		flight.vx = -Math.sin(r) * speed;
		flight.vy = 0;
		flight.vz = Math.cos(r) * speed;
		flight.power = 0.6;
		flight.onGround = false;
		setDeltaMovement(flight.vx / 20, 0, flight.vz / 20);
	}

	/** Puts the aircraft of a player into the air, wheels up, with a speed in m/s. His own game goes on from there. */
	public void airborne(Vec3 at, Vec3 speed, double thrust) {
		setFlags(ENGINES);
		gear = gearOld = 1;
		place(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-speed.x, speed.z)));
		flight.vx = speed.x;
		flight.vy = speed.y;
		flight.vz = speed.z;
		flight.power = thrust;
		flight.gear = 0;
		flight.onGround = false;
		flight.airspeed = speed.length();
		entityData.set(POWER, (float) thrust);
		setDeltaMovement(speed.scale(DT));
		own = null;
		entityData.set(MOVES, moves() + 1);
	}

	/** Everything that it can carry is there again. */
	public void fill() {
		setAmmo(maxRockets(), DECOYS, maxRounds());
		entityData.set(STORES, racks());
	}

	/** A little of it comes back: one rocket, one burst of decoys, and rounds when there are hardly any. @param bombs all of them as well, if the last one is gone */
	public void refill(boolean bombs) {
		setAmmo(rockets() + 1, decoys() + 1, rounds() < 20 ? maxRounds() : rounds());
		if (bombs && bombs() == 0) entityData.set(STORES, racks());
	}

	/** Whether nothing is missing and nothing is broken. */
	public boolean complete() {
		return hull() > 99 && rockets() == maxRockets() && rounds() == maxRounds() && stores() == racks();
	}

	/** Stands on its wheels. */
	public void setFlagsOnGround() {
		setFlags(GEAR | GROUND);
	}

	/** As new: whole and filled up. */
	public void renew() {
		for (EntityDataAccessor<Float> part : List.of(ENGINE_LEFT, ENGINE_RIGHT, WING_LEFT, WING_RIGHT)) entityData.set(part, 1F);
		entityData.set(HULL, 100F);
		for (int flag : new int[] {FIRE_LEFT, FIRE_RIGHT, GEAR_BROKEN}) set(flag, false);
		setAmmo(maxRockets(), DECOYS, maxRounds());
		entityData.set(STORES, racks());
	}

	// ---- people ----------------------------------------------------------------------------------------------------------

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean client = level().isClientSide();
		// next to the aircraft the order is still something to read
		if (stack.is(B2Registry.ORDER)) return InteractionResult.PASS;
		if (stack.is(B2Registry.BOMB_ITEM)) {
			if (!client) load(player, stack);
			return InteractionResult.SUCCESS;
		}
		if (stack.is(Items.IRON_INGOT) || stack.is(Items.IRON_BLOCK)) {
			if (!client) repair(player, stack);
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			if (!stack.isEmpty() || !getPassengers().isEmpty() || !has(GROUND)) return InteractionResult.PASS;
			if (!client) {
				if (hull() < 99) player.displayClientMessage(Component.translatable("b2.message.repair_first"), true);
				else {
					player.getInventory().placeItemBackInInventory(new ItemStack(item()));
					discard();
				}
			}
			return InteractionResult.SUCCESS;
		}
		if (!client) board(player);
		return InteractionResult.SUCCESS;
	}

	public void board(Player player) {
		if (level().isClientSide() || player.isPassenger() || player.isSpectator() || !canAddPassenger(player)) return;
		readyToFly();
		player.startRiding(this);
	}

	private void load(Player player, ItemStack stack) {
		if (!has(GROUND) || velocity().length() > 1) return;
		int free = ~stores() & racks();
		if (free == 0) {
			player.displayClientMessage(Component.translatable("b2.message.bombs_full"), true);
			return;
		}
		int side = Integer.bitCount(free & 0xFF) >= Integer.bitCount(free >> 8) ? free & 0xFF : free & 0xFF00;
		entityData.set(STORES, stores() | Integer.highestOneBit(side));
		if (!player.getAbilities().instabuild) stack.shrink(1);
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 1, 0.8F);
		player.displayClientMessage(Component.translatable("b2.message.bombs", bombs(), maxBombs()), true);
	}

	private void repair(Player player, ItemStack stack) {
		if (!has(GROUND) || has(DYING) || velocity().length() > 1) return;
		boolean whole = hull() >= 100 && engine(true) >= 1 && engine(false) >= 1 && wing(true) >= 1 && wing(false) >= 1 && !has(GEAR_BROKEN);
		if (whole) {
			player.displayClientMessage(Component.translatable("b2.message.intact"), true);
			return;
		}
		float points = stack.is(Items.IRON_BLOCK) ? 30 : 4;
		entityData.set(HULL, Math.min(100, hull() + points));
		for (EntityDataAccessor<Float> key : List.of(ENGINE_LEFT, ENGINE_RIGHT, WING_LEFT, WING_RIGHT)) entityData.set(key, hull() >= 100 ? 1 : Math.min(1, entityData.get(key) + points / 80));
		if (hull() >= 60) set(GEAR_BROKEN, false);
		fireLeft = fireRight = 0;
		set(FIRE_LEFT, false);
		set(FIRE_RIGHT, false);
		if (!player.getAbilities().instabuild) stack.shrink(1);
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.8F, 1.2F);
		if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 2, getZ(), 12, 3, 1, 3, 0.2);
		player.displayClientMessage(Component.translatable("b2.message.hull", Math.round(hull())), true);
		if (hull() >= 100 && player instanceof ServerPlayer p) ServerPlayNetworking.send(p, new VoicePayload("repaired", 0));
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return passenger instanceof Player && getPassengers().size() < seats() && !has(DYING) && !has(OPPONENT);
	}

	/** Where the eyes of the pilot (left) or the copilot are, in body axes: leaning forward, so that the horizon is in the middle of the windscreen. */
	public Vec3 eye(int index) {
		return new Vec3(index == 0 ? -0.62 : 0.62, 4.25, -6.88);
	}

	/** The same place in the world. */
	public final Vec3 view(int index, float partial) {
		Vec3 eye = eye(index);
		return toWorld(eye.x, eye.y, eye.z, partial);
	}

	/** A camera at the tail for crews that have no window at the back, in body axes, or null. */
	public Vec3 rearCamera() {
		return new Vec3(0, 4.5, 8.4);
	}

	/** Eyes of the pilot (left seat) or the copilot as others see them: low enough for the square head to stay under the roof. */
	public Vec3 seat(int index, float partial) {
		return toWorld(index == 0 ? -0.62 : 0.62, 4.21, -6.36, partial);
	}

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		int index = getPassengers().indexOf(passenger);
		if (index < 0) return;
		Vec3 eye = seat(index, 1);
		move.accept(passenger, eye.x, eye.y - passenger.getEyeHeight(), eye.z);
		if (passenger instanceof LivingEntity living) {
			living.setYBodyRot(getYRot());
			living.resetFallDistance();
		}
		if (index == 0 && takenAlong != 0) {
			passenger.setYRot(passenger.getYRot() + takenAlong);
			takenAlong = 0;
		}
	}

	/** Leaving in the air needs a held key, so that nobody ejects by accident. */
	public boolean mayLeave(int ticksHeld) {
		return has(GROUND) && velocity().length() < 12 || ticksHeld > 12;
	}

	@Override
	protected void removePassenger(Entity passenger) {
		boolean pilot = getFirstPassenger() == passenger;
		super.removePassenger(passenger);
		// the pilot's game has moved the wheels and the doors, this side goes on from there
		if (pilot && !level().isClientSide()) {
			flight.gear = 1 - gear;
			flight.bay = bay;
		}
		if (level() instanceof ServerLevel level && passenger instanceof ServerPlayer player && !gone && !isRemoved() && !has(GROUND)) {
			Vec3 up = toWorld(0, 8, 0).subtract(toWorld(0, 0, 0)).normalize();
			Blasts.later(level, 1, () -> {
				// a player who was teleported away does not need the ejection seat
				if (player.level() == level && player.distanceToSqr(this) < 30 * 30) ParachuteEntity.eject(level, player, this, velocity(), up.y < 0.2 ? new Vec3(0, 1, 0) : up);
			});
		}
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		if (!has(GROUND)) return toWorld(getPassengers().isEmpty() ? -0.62 : 0.62, 5.6, -6.36);
		// in front of the wing: under the belly the head would be inside the hull
		Vec3 beside = toWorld(getPassengers().isEmpty() ? -5.4 : 5.4, 0.3, -8.6);
		double top = terrain.surface(beside.x, beside.y + 2, beside.z, 5);
		return new Vec3(beside.x, top == FlightModel.Terrain.NONE ? beside.y : top + 0.05, beside.z);
	}

	// ---- plumbing ------------------------------------------------------------------------------------------------------------

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putFloat("QX", entityData.get(QX));
		out.putFloat("QY", entityData.get(QY));
		out.putFloat("QZ", entityData.get(QZ));
		out.putFloat("QW", entityData.get(QW));
		out.putDouble("VX", flight.vx);
		out.putDouble("VY", flight.vy);
		out.putDouble("VZ", flight.vz);
		out.putFloat("Hull", hull());
		out.putFloat("EngineLeft", engine(true));
		out.putFloat("EngineRight", engine(false));
		out.putFloat("WingLeft", wing(true));
		out.putFloat("WingRight", wing(false));
		out.putInt("Stores", stores());
		out.putInt("Ammo", entityData.get(AMMO));
		out.putInt("Flags", entityData.get(FLAGS));
		out.storeNullable("Owner", UUIDUtil.CODEC, owner);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(QX, in.getFloatOr("QX", 0));
		entityData.set(QY, in.getFloatOr("QY", 0));
		entityData.set(QZ, in.getFloatOr("QZ", 0));
		entityData.set(QW, in.getFloatOr("QW", 1));
		flight.vx = in.getDoubleOr("VX", 0);
		flight.vy = in.getDoubleOr("VY", 0);
		flight.vz = in.getDoubleOr("VZ", 0);
		entityData.set(HULL, in.getFloatOr("Hull", 100));
		entityData.set(ENGINE_LEFT, in.getFloatOr("EngineLeft", 1));
		entityData.set(ENGINE_RIGHT, in.getFloatOr("EngineRight", 1));
		entityData.set(WING_LEFT, in.getFloatOr("WingLeft", 1));
		entityData.set(WING_RIGHT, in.getFloatOr("WingRight", 1));
		entityData.set(STORES, in.getIntOr("Stores", racks()) & racks());
		int ammo = in.getIntOr("Ammo", maxRockets() | DECOYS << 8 | maxRounds() << 16);
		setAmmo(ammo & 0xFF, ammo >> 8 & 0xFF, ammo >>> 16);
		entityData.set(FLAGS, in.getIntOr("Flags", GEAR | GROUND | HATCH));
		owner = in.read("Owner", UUIDUtil.CODEC).orElse(null);
		gear = has(GEAR) ? 0 : 1;
		readyToFly();
	}

	/** Puts a new aircraft on its wheels, nose towards {@code yaw} degrees. */
	public void place(double x, double y, double z, float yaw) {
		flight.setAttitude(Math.toRadians(yaw), 0, 0);
		entityData.set(QX, (float) flight.qx);
		entityData.set(QY, (float) flight.qy);
		entityData.set(QZ, (float) flight.qz);
		entityData.set(QW, (float) flight.qw);
		attitude.set((float) flight.qx, (float) flight.qy, (float) flight.qz, (float) flight.qw);
		attitudeOld.set(attitude);
		snapTo(x, y, z, yaw, 0);
		readyToFly();
	}

	@Override
	public InterpolationHandler getInterpolation() {
		return interpolation;
	}

	@Override
	public boolean canUsePortal(boolean withPassengers) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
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
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(item());
	}

	/** It is often faster than the chunks are loaded. Without this it would hang in the air above those that are missing. */
	@Override
	public boolean isAlwaysTicking() {
		return true;
	}

	/** The aircraft of the story are put where they are needed every time. */
	@Override
	public boolean shouldBeSaved() {
		return super.shouldBeSaved() && Story.of(level()) == null;
	}

	/** The server names only what is meant to be seen. */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}
}
