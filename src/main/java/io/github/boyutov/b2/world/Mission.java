package io.github.boyutov.b2.world;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.OutpostEntity;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.VoicePayload;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A mission: fly to the enemy base, destroy its buildings, shake the fighters off and land at home. One at a time in each world, for everybody who was near when it began or joined later. */
public final class Mission {
	public enum Stage {
		/** The base is being prepared. */
		PLANNING,
		/** On the way to it, nobody has noticed anything. */
		APPROACH,
		/** The alarm has gone off, targets are left. */
		STRIKE,
		/** Everything is destroyed, fighters are still behind somebody. */
		ESCAPE,
		/** Nobody is behind us any more. */
		RETURN,
		WON, LOST
	}

	/**
	 * What the three difficulties mean: fighters on patrol, fighters on the ground, guns, ticks between their shots, ticks until the base has another rocket for a
	 * fighter, and how many times longer that takes during a raid (0: nobody brings any).
	 */
	private record Rules(int patrol, int ground, int guns, int pause, int supply, int raid, List<BasePlan.Kind> targets) {
	}

	private static final Rules[] RULES = {
			new Rules(0, 1, 0, 0, 400, 0, List.of(BasePlan.Kind.TANK, BasePlan.Kind.TANK, BasePlan.Kind.HANGAR)),
			new Rules(1, 1, 2, 30, 320, 4, List.of(BasePlan.Kind.TANK, BasePlan.Kind.TANK, BasePlan.Kind.HANGAR, BasePlan.Kind.RADAR, BasePlan.Kind.DEPOT)),
			new Rules(2, 2, 4, 24, 240, 1, List.of(BasePlan.Kind.TANK, BasePlan.Kind.TANK, BasePlan.Kind.HANGAR, BasePlan.Kind.RADAR, BasePlan.Kind.DEPOT, BasePlan.Kind.STAFF))
	};
	/** An aircraft is noticed within these distances: a bomber with everything shut, and any other. */
	private static final double QUIET = 185, LOUD = 340;
	/** After the alarm the base watches the sky more closely, as long as its radar stands. */
	private static final double AWAKE = 1.35;
	/** Nobody within this distance of the base: fighters may come down again. */
	private static final double UNSEEN = 560;
	/** The fighters turn back at this distance from their base, and near our own. */
	public static final double TOO_FAR = 1000, TOO_NEAR_HOME = 380;
	/** While somebody of the crew is this near, the base and the land around it stay loaded. */
	private static final double NEAR = 900;
	/** As many rounds of a cannon does a rocket count when it strikes a building. */
	private static final int ROCKET = 15;

	private static final List<Mission> RUNNING = new ArrayList<>();

	/** A building or a gun of the base as it stands in the world. */
	private final class Target {
		final BasePlan.Part part;
		/** Its number in the drawing. */
		final int number;
		final boolean wanted;
		boolean standing = true;
		/** Bombs and rounds of a cannon that have hit it. */
		int hits, holes;

		Target(BasePlan.Part part, int number, boolean wanted) {
			this.part = part;
			this.number = number;
			this.wanted = wanted;
		}

		Vec3 middle(double height) {
			return at((part.a0 + part.a1) / 2.0, (part.b0 + part.b1) / 2.0, 1 + part.top * height);
		}

		/** Distance of a point from the building, 0 inside. */
		double distance(Vec3 p) {
			Vec3 l = local(p);
			double da = Math.max(Math.max(part.a0 - 0.5 - l.x, l.x - part.a1 - 0.5), 0), db = Math.max(Math.max(part.b0 - 0.5 - l.z, l.z - part.b1 - 0.5), 0), dy = Math.max(Math.max(-1 - l.y, l.y - part.top - 1), 0);
			return Math.sqrt(da * da + db * db + dy * dy);
		}

		/** Share of the blocks that are gone. */
		float ruined() {
			int gone = 0;
			for (BlockPos c : part.cells) if (level.getBlockState(cell(c)).isAir()) gone++;
			return (float) gone / part.cells.size();
		}
	}

	private final ServerLevel level;
	private final int difficulty;
	private final Rules rules;
	private final Set<UUID> members = new HashSet<>();
	/** Aircraft of the members that have been in the air. */
	private final Set<B2Entity> wings = new HashSet<>();
	private final Vec3 home;
	private BaseSite site;
	/** From this the drawing of the base can be made again. */
	private long seed;
	private BlockPos origin = BlockPos.ZERO;
	private Direction along = Direction.EAST;
	/** What shows the base to those who are far away, and what the ground there looks like. */
	private OutpostEntity outpost;
	private BlockState turf = Blocks.GRASS_BLOCK.defaultBlockState();
	private int grass = -1;
	private final List<Target> targets = new ArrayList<>();
	private final List<FighterEntity> fighters = new ArrayList<>();
	private final Set<FighterEntity> shotDown = new HashSet<>();
	/** Those of them that fell before the world was closed in between. */
	private int fallen;
	/** What has been written down about fighters that are not there again yet, and aircraft of the crew that have not been found again. */
	private @Nullable List<CompoundTag> asleep;
	private final Set<UUID> lost = new HashSet<>();
	private int waking;
	/** Tick from which the guns of the base shoot. */
	private int spared;
	private Stage stage = Stage.PLANNING;
	private boolean alarm, chased, flak;
	private int ticks, over, lonely, stars, hull, warned, awaited;

	private Mission(ServerLevel level, int difficulty, Vec3 home, double heading) {
		this.level = level;
		this.difficulty = difficulty;
		this.rules = RULES[difficulty];
		this.home = home;
		this.site = new BaseSite(level, home, heading);
	}

	// ---- when the world is closed in between --------------------------------------------------------------------------------------

	/** Goes on with one that has been written down. */
	private Mission(ServerLevel level, CompoundTag t) {
		this.level = level;
		difficulty = Math.clamp(t.getIntOr("difficulty", 1), 0, RULES.length - 1);
		rules = RULES[difficulty];
		home = t.read("home", Vec3.CODEC).orElse(Vec3.ZERO);
		members.addAll(t.read("members", UUIDUtil.CODEC_SET).orElse(Set.of()));
		if (t.contains("site")) {
			site = new BaseSite(level, home, t.getCompoundOrEmpty("site"));
			return;
		}
		origin = t.read("origin", BlockPos.CODEC).orElse(BlockPos.ZERO);
		along = Direction.from2DDataValue(t.getIntOr("along", 0));
		seed = t.getLongOr("seed", 0);
		turf = t.read("turf", BlockState.CODEC).orElse(turf);
		grass = t.getIntOr("grass", -1);
		place(new BasePlan(seed));
		int[] marks = t.getIntArray("targets").orElse(new int[0]);
		for (int i = 0; i < targets.size() && i * 3 + 2 < marks.length; i++) {
			Target target = targets.get(i);
			target.standing = marks[i * 3] > 0;
			target.hits = marks[i * 3 + 1];
			target.holes = marks[i * 3 + 2];
		}
		stage = Stage.values()[Math.clamp(t.getIntOr("stage", 1), 1, 4)];
		alarm = t.getBooleanOr("alarm", false);
		chased = t.getBooleanOr("chased", false);
		flak = t.getBooleanOr("flak", false);
		ticks = t.getIntOr("ticks", 0);
		fallen = t.getIntOr("fallen", 0);
		lost.addAll(t.read("wings", UUIDUtil.CODEC_SET).orElse(Set.of()));
		asleep = new ArrayList<>();
		for (Tag fighter : t.getListOrEmpty("fighters")) if (fighter instanceof CompoundTag c) asleep.add(c);
	}

	private CompoundTag write() {
		CompoundTag t = new CompoundTag();
		t.putInt("difficulty", difficulty);
		t.store("home", Vec3.CODEC, home);
		t.store("members", UUIDUtil.CODEC_SET, members);
		if (stage == Stage.PLANNING) {
			t.put("site", site.write());
			return t;
		}
		t.store("origin", BlockPos.CODEC, origin);
		t.putInt("along", along.get2DDataValue());
		t.putLong("seed", seed);
		t.store("turf", BlockState.CODEC, turf);
		t.putInt("grass", grass);
		int[] marks = new int[targets.size() * 3];
		for (int i = 0; i < targets.size(); i++) {
			Target target = targets.get(i);
			marks[i * 3] = target.standing ? 1 : 0;
			marks[i * 3 + 1] = target.hits;
			marks[i * 3 + 2] = target.holes;
		}
		t.putIntArray("targets", marks);
		t.putInt("stage", stage.ordinal());
		t.putBoolean("alarm", alarm);
		t.putBoolean("chased", chased);
		t.putBoolean("flak", flak);
		t.putInt("ticks", ticks);
		t.putInt("fallen", fallen + shotDown.size());
		Set<UUID> ours = new HashSet<>(lost);
		for (B2Entity a : wings) if (!a.wrecked()) ours.add(a.getUUID());
		t.store("wings", UUIDUtil.CODEC_SET, ours);
		ListTag list = new ListTag();
		if (asleep != null) list.addAll(asleep);
		for (FighterEntity f : fighters) {
			CompoundTag fighter = f.write();
			if (fighter != null) list.add(fighter);
		}
		t.put("fighters", list);
		return t;
	}

	/** Writes down all missions before the worlds are saved. */
	public static void save() {
		for (Mission m : RUNNING) m.remember();
	}

	private void remember() {
		if (over > 0) level.removeAttached(B2Registry.MISSION);
		else level.setAttached(B2Registry.MISSION, write());
	}

	/** Somebody of a crew that had gone is there again. */
	private static void wake(ServerLevel level) {
		CompoundTag t = level.getAttached(B2Registry.MISSION);
		if (t == null) return;
		Set<UUID> members = t.read("members", UUIDUtil.CODEC_SET).orElse(Set.of());
		if (level.players().stream().noneMatch(p -> members.contains(p.getUUID()))) return;
		Mission m = new Mission(level, t);
		RUNNING.add(m);
		m.tell(Component.translatable("b2.mission.goes_on"));
		m.send();
	}

	/** Puts the fighters back as soon as the land around the base is there. @return whether that is done */
	private boolean awake() {
		if (asleep == null) return true;
		if (waking++ % 20 == 0) Land.hold(level, middle(), 5);
		if (!loaded() && waking < 20 * 60) return false;
		float yaw = along.toYRot();
		int standing = 0;
		for (CompoundTag t : asleep) {
			FighterEntity f = new FighterEntity(B2Registry.FIGHTER, level);
			f.instruct(difficulty, p -> members.contains(p.getUUID()));
			f.resume(t, stand(t.getIntOr("Task", 0) == 0 ? standing++ : 0), yaw, middle());
			level.addFreshEntity(f);
			Land.keepGoing(level, f);
			fighters.add(f);
		}
		asleep = null;
		spared = ticks + FighterEntity.GRACE;
		return true;
	}

	/** Finds the aircraft again in which the crew was sitting. */
	private void find() {
		for (UUID id : List.copyOf(lost)) if (level.getEntity(id) instanceof B2Entity a) {
			wings.add(a);
			lost.remove(id);
		}
	}

	// ---- orders ------------------------------------------------------------------------------------------------------------------

	private static Mission in(Level level) {
		for (Mission m : RUNNING) if (m.level == level) return m;
		return null;
	}

	/** A player signs the order. */
	public static void begin(ServerPlayer player, int difficulty) {
		ServerLevel level = player.level();
		Mission running = in(level);
		if (running != null && running.over == 0) {
			running.join(player);
			return;
		}
		if (level.dimensionType().hasCeiling() || !level.dimensionType().hasSkyLight()) {
			player.displayClientMessage(Component.translatable("b2.mission.no_sky"), false);
			return;
		}
		if (running != null) {
			running.close();
			RUNNING.remove(running);
		}
		// home is where the aircraft stands, or its runway
		B2Entity bomber = player.getVehicle() instanceof B2Entity a ? a : null;
		if (bomber == null) for (B2Entity a : level.getEntitiesOfClass(B2Entity.class, player.getBoundingBox().inflate(80), a -> !a.has(B2Entity.OPPONENT))) if (bomber == null || a.distanceToSqr(player) < bomber.distanceToSqr(player)) bomber = a;
		Vec3 here = bomber == null ? player.position() : bomber.position(), home = here;
		// in the air, a runway farther away will do too
		double near = bomber != null && !bomber.has(B2Entity.GROUND) ? 4000 : 320;
		for (Runway r : level.getAttachedOrElse(B2Registry.RUNWAYS, List.of())) {
			Vec3 middle = new Vec3((r.thresholdX(false) + r.thresholdX(true)) / 2, r.start().getY(), (r.thresholdZ(false) + r.thresholdZ(true)) / 2);
			if (flat(middle, here) > near) continue;
			near = flat(middle, here);
			home = middle;
		}
		Mission mission = new Mission(level, Math.clamp(difficulty, 0, RULES.length - 1), home, Math.toRadians(bomber == null ? player.getYRot() : bomber.getYRot()));
		mission.members.add(player.getUUID());
		for (ServerPlayer p : level.players()) if (p.distanceToSqr(player) < 256 * 256) mission.members.add(p.getUUID());
		RUNNING.add(mission);
		mission.voice("order");
		mission.send();
	}

	/** A member ends the mission early. At home, with something destroyed, it still counts. */
	public static void handIn(ServerPlayer player) {
		Mission m = in(player.level());
		if (m == null || m.over > 0 || !m.members.contains(player.getUUID())) return;
		if (m.targets.stream().noneMatch(t -> t.wanted && !t.standing) || !m.landed()) player.displayClientMessage(Component.translatable("b2.mission.not_home"), false);
	}

	/** A member gives the mission up for everybody. */
	public static void cancel(ServerPlayer player) {
		Mission m = in(player.level());
		if (m == null || !m.members.contains(player.getUUID())) return;
		m.tell(Component.translatable("b2.mission.cancelled"));
		m.close();
		RUNNING.remove(m);
		m.level.removeAttached(B2Registry.MISSION);
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 == 0) for (ServerLevel level : server.getAllLevels()) if (in(level) == null) wake(level);
		if (RUNNING.isEmpty()) return;
		for (Mission m : List.copyOf(RUNNING)) {
			m.run();
			if (m.over > 20 * 30) {
				m.close();
				RUNNING.remove(m);
			} else if (m.lonely > 20 * 120) {
				// nobody is there any more: it goes on when somebody comes back
				m.remember();
				m.close();
				m.fighters.forEach(FighterEntity::discard);
				RUNNING.remove(m);
			}
		}
	}

	public static void clear() {
		RUNNING.clear();
	}

	/** A bomb went off. @return whether that destroyed one of the targets */
	public static boolean blast(ServerLevel level, Vec3 at) {
		return struck(level, at, t -> ++t.hits >= t.part.kind.tough);
	}

	/** A rocket struck, which does as much as a burst of the cannon. @return whether that destroyed one of the targets */
	public static boolean rocket(ServerLevel level, Vec3 at) {
		return struck(level, at, t -> (t.holes += ROCKET) >= t.part.kind.thick);
	}

	/** A rocket is on its way from far away. If it flies to the base, the land there has to be ready when it arrives. */
	public static void expect(ServerLevel level, Vec3 place) {
		Mission m = in(level);
		if (m != null && m.origin != BlockPos.ZERO && flat(place, m.middle()) < 150) m.awaited = m.ticks + 20 * 20;
	}

	/** @param enough counts the hit and tells whether the building falls */
	private static boolean struck(ServerLevel level, Vec3 at, Predicate<Target> enough) {
		Mission m = in(level);
		if (m == null || m.origin == BlockPos.ZERO || m.over > 0) return false;
		boolean near = Math.abs(m.local(at).x) < BasePlan.HALF + 25 && Math.abs(m.local(at).z - BasePlan.MIDDLE) < 70;
		if (!near) return false;
		boolean destroyed = false;
		for (Target t : List.copyOf(m.targets)) {
			if (!t.standing || t.distance(at) > 2.5 || !enough.test(t)) continue;
			m.destroy(t);
			destroyed |= t.wanted;
		}
		m.raiseAlarm();
		return destroyed;
	}

	/** A round of a cannon went into a block. Buildings of the base wear down and fall in the end. */
	public static void strafe(ServerLevel level, BlockPos block, Vec3 at) {
		Mission m = in(level);
		if (m == null || m.origin == BlockPos.ZERO || m.over > 0) return;
		Vec3 l = m.local(at);
		if (Math.abs(l.x) > BasePlan.HALF + 10 || Math.abs(l.z - BasePlan.MIDDLE) > 60) return;
		for (Target t : List.copyOf(m.targets)) {
			if (!t.standing || t.distance(at) > 0.8) continue;
			if (level.getRandom().nextInt(3) == 0) level.destroyBlock(block, false);
			if (++t.holes >= t.part.kind.thick) m.destroy(t);
			break;
		}
		m.raiseAlarm();
	}

	/** Whether the ground crew at home loads bombs into this aircraft. */
	public static boolean supplies(B2Entity aircraft) {
		Mission m = in(aircraft.level());
		return m != null && m.over == 0 && m.wings.contains(aircraft) && aircraft.position().distanceToSqr(m.home) < 260 * 260;
	}

	// ---- places ------------------------------------------------------------------------------------------------------------------

	private Vec3 at(double a, double b, double y) {
		return BasePlan.place(origin, along, a, b, y);
	}

	private BlockPos cell(BlockPos c) {
		return BasePlan.place(origin, along, c.getX(), c.getZ(), c.getY());
	}

	/** Along, up and across, as in the drawing. */
	private Vec3 local(Vec3 p) {
		double x = p.x - origin.getX() - 0.5, z = p.z - origin.getZ() - 0.5;
		Direction right = along.getClockWise();
		return new Vec3(x * along.getStepX() + z * along.getStepZ(), p.y - origin.getY(), x * right.getStepX() + z * right.getStepZ());
	}

	private Vec3 middle() {
		return at(0, BasePlan.MIDDLE, 1);
	}

	/** Whether the land around the base is there, so that its blocks can be looked at. */
	private boolean loaded() {
		for (int a = -72; a <= 72; a += 24) {
			BlockPos p = BlockPos.containing(at(a, BasePlan.MIDDLE, 0));
			if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) return false;
		}
		return true;
	}

	// ---- people ------------------------------------------------------------------------------------------------------------------

	private List<ServerPlayer> crew() {
		List<ServerPlayer> list = new ArrayList<>();
		for (ServerPlayer p : level.players()) if (members.contains(p.getUUID()) && !p.hasDisconnected()) list.add(p);
		return list;
	}

	private void join(ServerPlayer player) {
		if (members.add(player.getUUID())) tell(Component.translatable("b2.mission.joined", player.getDisplayName()));
		send();
	}

	private void send() {
		List<MissionPayload.Target> list = new ArrayList<>();
		for (Target t : targets) {
			Vec3 p = t.middle(0.7);
			if (t.wanted) list.add(new MissionPayload.Target(t.part.kind.ordinal(), (float) p.x, (float) p.y, (float) p.z, t.standing));
		}
		MissionPayload state = new MissionPayload(stage.ordinal(), difficulty, alarm, origin == BlockPos.ZERO ? origin : BlockPos.containing(middle()), BlockPos.containing(home), list, rules.patrol + rules.ground, hunters(), guards(), fallen + shotDown.size(), stars, hull, ticks / 20);
		for (ServerPlayer p : crew()) ServerPlayNetworking.send(p, state);
	}

	private void voice(String line) {
		for (ServerPlayer p : crew()) ServerPlayNetworking.send(p, new VoicePayload(line, 0));
	}

	private void tell(Component message) {
		for (ServerPlayer p : crew()) p.displayClientMessage(message, false);
	}

	private void close() {
		if (outpost != null) outpost.discard();
		for (FighterEntity f : fighters) if (!f.isRemoved() && !f.has(B2Entity.DYING)) f.dismiss(middle().subtract(home));
		for (ServerPlayer p : crew()) ServerPlayNetworking.send(p, MissionPayload.NONE);
	}

	// ---- every tick ----------------------------------------------------------------------------------------------------------------

	private void run() {
		List<ServerPlayer> crew = crew();
		lonely = crew.isEmpty() ? lonely + 1 : 0;
		if (stage == Stage.PLANNING) {
			prepare();
			if (level.getGameTime() % 20 == 0) send();
			return;
		}
		if (over > 0) {
			over++;
			if (over % 20 == 0) send();
			return;
		}
		if (!awake()) {
			if (waking % 20 == 0) send();
			return;
		}
		ticks++;
		if (ticks % 10 == 0 && !lost.isEmpty()) find();
		if (ticks % 20 == 1) {
			show();
			// the base is there before they come, and until the last bomb has fallen
			Vec3 base = middle();
			if (ticks < awaited || crew.stream().anyMatch(p -> p.position().distanceToSqr(base) < NEAR * NEAR)) Land.hold(level, base, 5);
			// also before they have moved for the first time, because the land around them may still be missing
			for (FighterEntity f : fighters) if (!f.isRemoved()) Land.keepGoing(level, f);
		}
		for (ServerPlayer p : crew) if (p.getVehicle() instanceof B2Entity a && a.isPilot(p) && !a.has(B2Entity.GROUND)) wings.add(a);
		if (alarm && rules.pause > 0 && ticks > spared) shootFlak();
		if (ticks % 10 != 0) return;
		if (ticks % 40 == 0) for (ServerPlayer p : level.players()) if (!members.contains(p.getUUID()) && p.getVehicle() instanceof B2Entity a && wings.stream().anyMatch(w -> w != a && !w.isRemoved() && w.distanceToSqr(a) < 350 * 350)) join(p);
		watchFighters();
		if (ticks % 20 == 0 && loaded()) for (Target t : List.copyOf(targets)) if (t.standing && t.ruined() > (t.part.kind == BasePlan.Kind.HANGAR ? 0.2F : 0.3F)) destroy(t);
		if (!alarm && spotted()) raiseAlarm();
		else if (alarm && spotted()) meet();
		judge();
		if (ticks % 20 == 0) send();
	}

	private void prepare() {
		site.tick();
		if (site.failed()) {
			tell(Component.translatable("b2.mission.no_place"));
			close();
			RUNNING.remove(this);
			level.removeAttached(B2Registry.MISSION);
			return;
		}
		if (!site.ready()) return;
		origin = site.origin;
		along = site.along;
		seed = site.seed();
		place(site.plan());
		look(site.plan());
		site = null;
		float yaw = along.toYRot();
		for (int i = 0; i < rules.ground; i++) {
			FighterEntity f = new FighterEntity(B2Registry.FIGHTER, level);
			f.park(stand(i), yaw, middle());
			add(f);
		}
		for (int i = 0; i < rules.patrol; i++) {
			FighterEntity f = new FighterEntity(B2Registry.FIGHTER, level);
			Vec3 middle = middle(), p = middle.add(new Vec3(170, 100 + i * 16, 0).yRot((float) (Math.PI * 2 * i / rules.patrol + level.getRandom().nextFloat() * 3)));
			f.patrol(middle, p.x, p.y, p.z, level.getRandom().nextFloat() * 360);
			add(f);
		}
		stage = Stage.APPROACH;
		ticks = 0;
		Vec3 to = middle().subtract(home);
		tell(Component.translatable("b2.mission.ready", (int) to.horizontalDistance()));
		voice("target_marked");
		B2Mod.LOG.info("Enemy base at {} {} {}", origin.getX(), origin.getY(), origin.getZ());
		send();
	}

	/** Which of the buildings count, and which guns are manned. */
	private void place(BasePlan plan) {
		List<BasePlan.Kind> wanted = new ArrayList<>(rules.targets);
		int guns = 0;
		for (int i = 0; i < plan.parts.size(); i++) {
			BasePlan.Part part = plan.parts.get(i);
			if (part.kind != BasePlan.Kind.GUN) targets.add(new Target(part, i, wanted.remove(part.kind)));
			else if (guns++ < rules.guns) targets.add(new Target(part, i, false));
		}
	}

	/** Remembers what the levelled ground looks like. */
	private void look(BasePlan plan) {
		Map<BlockState, Integer> seen = new HashMap<>();
		for (int a = -78; a <= 78; a += 6) for (int b = BasePlan.FRONT + 3; b < BasePlan.BACK; b += 6) if (plan.free(a, b)) seen.merge(level.getBlockState(cell(new BlockPos(a, 0, b))), 1, Integer::sum);
		seen.entrySet().stream().filter(e -> !e.getKey().isAir()).max(Map.Entry.comparingByValue()).ifPresent(e -> turf = e.getKey());
		BlockPos middle = BlockPos.containing(middle());
		grass = turf.is(Blocks.GRASS_BLOCK) ? level.getBiome(middle).value().getGrassColor(middle.getX(), middle.getZ()) & 0xFFFFFF : -1;
	}

	/** Shows the base to everybody who is far away. */
	private void show() {
		if (outpost != null && !outpost.isRemoved()) return;
		outpost = new OutpostEntity(B2Registry.OUTPOST, level);
		outpost.found(origin, along, turf, grass);
		for (Target t : targets) if (!t.standing) outpost.fell(t.number);
		Vec3 middle = middle();
		outpost.snapTo(middle.x, middle.y, middle.z, 0, 0);
		level.addFreshEntity(outpost);
	}

	/** Where a fighter stands on the runway. */
	private Vec3 stand(int i) {
		return at(-52 - i * 17, i % 2 == 0 ? -3 : 3, 1);
	}

	private void add(FighterEntity f) {
		f.instruct(difficulty, p -> members.contains(p.getUUID()));
		level.addFreshEntity(f);
		Land.keepGoing(level, f);
		fighters.add(f);
	}

	private int hunters() {
		int n = 0;
		for (FighterEntity f : fighters) if (f.hunting()) n++;
		return n;
	}

	/** Fighters that wait at the base or are on the way there. */
	private int guards() {
		int n = 0;
		for (FighterEntity f : fighters) if (f.patrolling() || f.parked()) n++;
		return n;
	}

	private boolean stands(BasePlan.Kind kind) {
		for (Target t : targets) if (t.part.kind == kind && t.standing) return true;
		return false;
	}

	private void watchFighters() {
		boolean supplies = stands(BasePlan.Kind.HANGAR), seen = false;
		for (ServerPlayer p : level.players()) seen |= !p.isSpectator() && flat(p.position(), middle()) < UNSEEN;
		for (int i = 0; i < fighters.size(); i++) {
			FighterEntity f = fighters.get(i);
			if (f.wrecked() && shotDown.add(f)) {
				if (stage != Stage.PLANNING) raiseAlarm();
				continue;
			}
			if (f.patrolling() || f.parked()) {
				boolean near = flat(f.position(), middle()) < 330;
				// new rockets come from the hangar, quickly only when it is quiet; without it an empty fighter is of no use here any more
				int pace = seen ? rules.supply * rules.raid : rules.supply;
				if (near && supplies && pace > 0 && (ticks / 10 + i * 5) % (pace / 10) == 0) f.supply();
				if (f.patrolling() && f.spent() && !supplies) f.leave(middle().subtract(home));
				// those that started from the runway come down again when it is quiet
				else if (f.patrolling() && near && i < rules.ground && !seen) comeDown(f);
				continue;
			}
			if (!f.hunting()) continue;
			// they do not follow for ever
			boolean anybody = false;
			for (B2Entity a : wings) {
				if (a.isRemoved() || a.has(B2Entity.DYING) || a.has(B2Entity.GROUND)) continue;
				anybody |= flat(a.position(), middle()) < TOO_FAR && flat(a.position(), home) > TOO_NEAR_HOME;
			}
			if (!anybody) f.goBack();
		}
	}

	/** A fighter comes down to the farthest place that is free, one after the other, and quickly when nobody can see it. */
	private void comeDown(FighterEntity f) {
		int place = -1;
		for (int i = 0; i < rules.ground; i++) {
			Vec3 at = stand(i);
			if (fighters.stream().anyMatch(o -> o != f && (o.landing() || (o.parked() || o.hunting()) && o.position().distanceToSqr(at) < 12 * 12))) break;
			place = i;
		}
		float yaw = along.toYRot();
		if (place < 0 || f.landing() || !f.mayUse(stand(place), yaw)) return;
		if (Watch.watched(level, middle(), UNSEEN)) f.land(level, stand(place), yaw, middle());
		else f.park(stand(place), yaw, middle());
	}

	/** All fighters, those in front of the others on the runway first: they are the first to roll. */
	private List<FighterEntity> inLine() {
		List<FighterEntity> all = new ArrayList<>(fighters);
		all.sort(Comparator.comparingDouble(f -> f.parked() ? -local(f.position()).x : -1e6));
		return all;
	}

	private static double flat(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	/** The base sees a bomber only from near, unless its doors or wheels are open, and everybody else from far away. Low flying helps. */
	private boolean spotted() {
		double watch = alarm && stands(BasePlan.Kind.RADAR) ? AWAKE : 1;
		for (B2Entity a : wings) {
			if (a.isRemoved() || a.has(B2Entity.GROUND) || a.has(B2Entity.DYING)) continue;
			double range = (a.stealthy() ? QUIET * a.echo() : LOUD) * watch;
			if (a.getY() - origin.getY() < 45) range *= 0.72;
			if (flat(a.position(), middle()) < range) return true;
		}
		return false;
	}

	/** Somebody comes back after the alarm: the fighters that wait at the base go for him. */
	private void meet() {
		int delay = 24, sent = 0;
		for (FighterEntity f : inLine()) {
			if (!f.ready()) continue;
			if (f.parked()) {
				f.scramble(delay);
				delay += 64;
			} else {
				f.hunt();
			}
			sent++;
		}
		if (sent == 0) return;
		if (ticks - warned > 20 * 12) voice("spotted");
		warned = ticks;
		judge();
		send();
	}

	private void raiseAlarm() {
		if (alarm || over > 0) return;
		alarm = true;
		int delay = 24;
		for (FighterEntity f : inLine()) {
			if (f.parked()) {
				f.scramble(delay);
				delay += 64;
			} else {
				f.hunt();
			}
		}
		voice("spotted");
		warned = ticks;
		judge();
		send();
	}

	/** Which stage it is now. */
	private void judge() {
		boolean left = false;
		for (Target t : targets) left |= t.wanted && t.standing;
		int hunters = hunters();
		boolean near = false, flying = false, lost = !wings.isEmpty() && this.lost.isEmpty();
		for (B2Entity a : wings) {
			lost &= a.isRemoved() && a.wrecked();
			if (a.isRemoved() || a.has(B2Entity.DYING)) continue;
			flying |= !a.has(B2Entity.GROUND);
			near |= !a.has(B2Entity.GROUND) && flat(a.position(), middle()) < 420;
		}
		wings.removeIf(a -> a.isRemoved() && !a.wrecked());
		if (lost) {
			finish(false);
			return;
		}
		if (hunters > 0) chased = true;
		else if (chased && flying && waiting() == 0) {
			chased = false;
			voice(!left ? "clear_home" : guards() > 0 ? "clear" : "sky_clear");
		}
		Stage before = stage;
		stage = left ? alarm && (hunters > 0 || near) ? Stage.STRIKE : Stage.APPROACH : hunters > 0 ? Stage.ESCAPE : Stage.RETURN;
		if (stage != before) send();
		if (!left) landed();
	}

	/** Ends the mission well if one of the bombers stands at home. */
	private boolean landed() {
		for (B2Entity a : wings) {
			if (a.isRemoved() || !a.has(B2Entity.GROUND) || a.has(B2Entity.DYING) || a.velocity().length() > 2 || flat(a.position(), home) > 260) continue;
			hull = Math.round(a.hull());
			finish(true);
			return true;
		}
		return false;
	}

	/** Fighters that are still about to take off. */
	private int waiting() {
		int n = 0;
		for (FighterEntity f : fighters) if (f.starting()) n++;
		return n;
	}

	// ---- the base ----------------------------------------------------------------------------------------------------------------------

	/** A building is done for: the fuel or the ammunition in it goes up, and what is left collapses. */
	private void destroy(Target t) {
		if (!t.standing) return;
		t.standing = false;
		if (outpost != null) outpost.fell(t.number);
		BasePlan.Kind kind = t.part.kind;
		RandomSource random = level.getRandom();
		boolean fuel = kind == BasePlan.Kind.TANK, boxes = kind == BasePlan.Kind.DEPOT;
		Vec3 centre = t.middle(0.35);
		float size = kind == BasePlan.Kind.GUN ? 0.45F : fuel ? 1.1F : boxes ? 1 : 0.75F;
		Net.blast(level, new BlastPayload(BlastPayload.CRASH, centre, size, Vec3.ZERO));
		if (kind != BasePlan.Kind.GUN) Net.blast(level, new BlastPayload(BlastPayload.PLUME, t.middle(0.1), fuel ? 1.4F : 1, Vec3.ZERO));
		int bursts = kind == BasePlan.Kind.GUN ? 1 : boxes ? 9 : 4;
		for (int i = 0; i < bursts; i++) {
			Vec3 p = at(t.part.a0 + random.nextDouble() * (t.part.a1 - t.part.a0), t.part.b0 + random.nextDouble() * (t.part.b1 - t.part.b0), 1 + random.nextDouble() * t.part.top * 0.6);
			boolean strong = i % 2 == 0;
			Blasts.later(level, 3 + i * (boxes ? 6 : 8) + random.nextInt(4), () -> {
				Net.blast(level, new BlastPayload(BlastPayload.SECONDARY, p, strong ? 0.9F : 0.6F, Vec3.ZERO));
				level.explode(null, p.x, p.y, p.z, strong ? 4 : 3, true, Level.ExplosionInteraction.BLOCK);
			});
		}
		Blasts.later(level, 6, () -> collapse(t));
		if (t.wanted) {
			int all = 0, down = 0;
			for (Target o : targets) if (o.wanted) {
				all++;
				if (!o.standing) down++;
			}
			tell(Component.translatable("b2.mission.target_down", Component.translatable("b2.target." + kind.name().toLowerCase(java.util.Locale.ROOT)), down, all));
			voice(down == all ? "all_down" : "target_down");
			if (kind == BasePlan.Kind.HANGAR && shotDown.size() < fighters.size()) tell(Component.translatable("b2.mission.no_supplies"));
		}
		raiseAlarm();
		send();
	}

	/** Tears big holes into the walls, the higher the more, and lets fall whatever stands on nothing. */
	private void collapse(Target t) {
		if (!loaded()) return;
		RandomSource random = level.getRandom();
		double p = random.nextDouble() * 6, q = random.nextDouble() * 6, r = random.nextDouble() * 6;
		Set<BlockPos> left = new HashSet<>(), standing = new HashSet<>();
		for (BlockPos c : t.part.cells) {
			if (level.getBlockState(cell(c)).isAir()) continue;
			double torn = Math.sin(c.getX() * 0.52 + p) + Math.sin(c.getZ() * 0.47 + q) + 0.6 * Math.sin(c.getY() * 0.9 + r) + random.nextDouble() * 0.5;
			if (torn > 1.3 - 2.6 * c.getY() / t.part.top) clear(c, random);
			else left.add(c);
		}
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		for (BlockPos c : left) if (c.getY() == 1 && standing.add(c)) next.add(c);
		while (!next.isEmpty()) {
			BlockPos c = next.poll();
			for (Direction d : Direction.values()) if (left.contains(c.relative(d)) && standing.add(c.relative(d))) next.add(c.relative(d));
		}
		for (BlockPos c : left) if (!standing.contains(c)) clear(c, random);
	}

	/** Air, or rubble near the ground. */
	private void clear(BlockPos c, RandomSource random) {
		BlockState state = (c.getY() > 1 || random.nextInt(3) > 0 ? Blocks.AIR : random.nextBoolean() ? Blocks.COBBLED_DEEPSLATE : Blocks.GRAVEL).defaultBlockState();
		BlockPos p = cell(c), above = p.above();
		level.setBlock(p, state, 2 | 16 | 32);
		if (level.getBlockState(above).is(BlockTags.FIRE)) level.setBlock(above, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
	}

	/** The guns fire at the nearest bomber: puffs around the place where it will be. Turning and height make them miss. */
	private void shootFlak() {
		int n = 0;
		for (Target gun : targets) {
			if (gun.part.kind != BasePlan.Kind.GUN || !gun.standing) continue;
			if ((ticks + n++ * 7) % rules.pause != 0) continue;
			Vec3 from = gun.middle(1);
			B2Entity prey = null;
			for (B2Entity a : wings) if (!a.isRemoved() && !a.has(B2Entity.GROUND) && !a.has(B2Entity.DYING) && a.position().distanceTo(from) < 300 && (prey == null || a.distanceToSqr(from) < prey.distanceToSqr(from))) prey = a;
			if (prey == null) continue;
			if (!flak) {
				flak = true;
				voice("flak");
			}
			B2Entity target = prey;
			RandomSource random = level.getRandom();
			double distance = target.position().distanceTo(from), time = distance / 130, spread = 9 + distance * 0.06;
			Vec3 burst = target.toWorld(0, 3, 0).add(target.velocity().scale(time)).add(random.nextGaussian() * spread, random.nextGaussian() * spread * 0.7, random.nextGaussian() * spread);
			Net.blast(level, new BlastPayload(BlastPayload.FLAK, burst, (float) time, from.subtract(burst)));
			Blasts.later(level, Math.max(1, (int) (time * 20)), () -> {
				if (!target.isRemoved() && target.reach(burst) < 6) target.graze(level, 1.5F + random.nextFloat() * 1.5F);
			});
		}
	}

	// ---- the end ------------------------------------------------------------------------------------------------------------------------

	private void finish(boolean won) {
		over = 1;
		stage = won ? Stage.WON : Stage.LOST;
		int all = 0, down = 0;
		for (Target t : targets) if (t.wanted) {
			all++;
			if (!t.standing) down++;
		}
		// one for coming home, one for half of the targets and one for all, one for a whole aircraft, one for the fighters
		stars = !won ? 0 : 1 + (down * 2 >= all ? 1 : 0) + (down == all ? 1 : 0) + (hull >= 70 ? 1 : 0) + (fallen + shotDown.size() == rules.patrol + rules.ground ? 1 : 0);
		level.removeAttached(B2Registry.MISSION);
		for (FighterEntity f : fighters) if (f.hunting() || f.patrolling()) f.leave(middle().subtract(home));
		voice(won ? "mission_done" : "mission_failed");
		send();
		if (!won) return;
		for (ServerPlayer p : crew()) {
			p.giveExperiencePoints(40 * stars * (difficulty + 1));
			if (!p.getAbilities().instabuild) p.getInventory().placeItemBackInInventory(new ItemStack(B2Registry.BOMB_ITEM, 4 * stars));
		}
		if (stars >= 4) fireworks();
	}

	private void fireworks() {
		RandomSource random = level.getRandom();
		for (int i = 0; i < 14; i++) {
			double angle = random.nextDouble() * Math.PI * 2, r = 34 + random.nextDouble() * 16;
			B2Entity near = wings.stream().filter(a -> !a.isRemoved()).findFirst().orElse(null);
			if (near == null) return;
			Vec3 p = near.position().add(Math.cos(angle) * r, 1, Math.sin(angle) * r);
			int[] colours = {0xFF4030, 0xFFD040, 0x40C0FF, 0xFFFFFF, 0x50E070};
			ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
			rocket.set(DataComponents.FIREWORKS, new Fireworks(2, List.of(new FireworkExplosion(FireworkExplosion.Shape.LARGE_BALL, IntList.of(colours[random.nextInt(colours.length)]), IntList.of(colours[random.nextInt(colours.length)]), true, random.nextBoolean()))));
			Blasts.later(level, 20 + i * 11, () -> level.addFreshEntity(new FireworkRocketEntity(level, p.x, p.y, p.z, rocket)));
		}
	}
}
