package io.github.boyutov.b2.story;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.BombEntity;
import io.github.boyutov.b2.entity.DebrisEntity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.Puppet;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.CuePayload;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.net.ReplyPayload;
import io.github.boyutov.b2.net.VoicePayload;
import io.github.boyutov.b2.story.land.Skala;
import io.github.boyutov.b2.world.Blasts;
import io.github.boyutov.b2.world.Land;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/**
 * An episode of the story. It is written like a play, in parts: a part begins at a place from which the players can go on after a failure or on
 * another day. Everything that a script calls here may be called while the game stands still; the world itself is only touched in {@link #game}.
 */
public abstract class Play {
	/** Ends the episode instead of going on with another part. */
	protected static final String END = "";
	/** Blocks between the aircraft of the players when they are put into the air. */
	private static final double GAP = 42;

	public final String id;
	protected final Story story;
	protected final ServerLevel level;
	/** The part has been entered from outside, so nobody and nothing is there yet. */
	protected boolean cold;

	private final Map<String, Runnable> parts = new LinkedHashMap<>();
	/** Parts that are left out unless this is true. */
	private final Map<String, BooleanSupplier> wanted = new HashMap<>();
	private final Talk talk = new Talk(this);
	private final List<Fibre> beside = new ArrayList<>();
	private @Nullable Fibre main;
	private @Nullable String jump;
	private final List<Entity> cast = new ArrayList<>();
	private final Map<UUID, JetEntity> own = new HashMap<>();
	private final Map<String, Integer> deeds = new HashMap<>();
	private final List<Vec3> blasts = new ArrayList<>();
	private volatile boolean scene, skipping;
	/** The script that plays the scene: usually the main one, but something that goes on beside it may have a scene as well. */
	private volatile @Nullable Fibre showing;
	private boolean halted;
	private int question, answer, chute, asked, ready;
	/** The scene does without the bodies of the players. */
	private boolean hidden;
	/** Everything in the air stands still until the picture comes back. */
	private boolean held;
	/** Films the talk that goes on now. */
	private @Nullable Cutter cutter;
	/** Ejecting belongs to the plan. */
	protected boolean mayEject;
	private @Nullable Rings rings;

	protected Play(Story story, String id) {
		this.story = story;
		this.level = story.level;
		this.id = id;
	}

	/** A part of the episode, in the order in which they follow each other. */
	protected final void part(String name, Runnable script) {
		parts.put(name, script);
	}

	/** The same, but it is left out when this is not true at that moment. */
	protected final void part(String name, BooleanSupplier when, Runnable script) {
		part(name, script);
		wanted.put(name, when);
	}

	/** What goes on around the people when a part begins, see {@link #around}. */
	protected String surroundings(String part) {
		return "";
	}

	/** Where the picture is going to be when a part is entered from outside: the land there is made while it is still dark. */
	protected Vec3 opens(String part) {
		return new Vec3(-4432, Skala.F, -2112);
	}

	/** What comes after this episode. */
	protected abstract String next();

	// ---- how it runs --------------------------------------------------------------------------------------------------------------

	void start(String from) {
		clean();
		main = new Fibre(id, () -> run(from));
	}

	private void run(String from) {
		List<String> names = new ArrayList<>(parts.keySet());
		int first = Math.max(0, names.indexOf(from)), i = first;
		cold = true;
		while (i < names.size()) {
			String name = names.get(i);
			if (i != first && !wanted.getOrDefault(name, () -> true).getAsBoolean()) {
				i++;
				continue;
			}
			jump = null;
			boolean back = cold;
			game(() -> story.reached(name, back));
			around(surroundings(name));
			panel();
			parts.get(name).run();
			game(this::tidy);
			cold = false;
			if (END.equals(jump)) return;
			i = jump == null ? i + 1 : names.indexOf(jump);
			if (i < 0) throw new IllegalStateException("No part " + jump);
		}
	}

	/** What Ida has given him stands on the panel of every aircraft that he flies. */
	protected final void panel() {
		game(() -> {
			CompoundTag t = new CompoundTag();
			t.putString("name", "paper_plane");
			story.stand("panel", story.state().facts.getOrDefault("plane_on_panel", 0) == 1 ? t : null);
		});
	}

	/** Goes on with another part as soon as this one ends, or not at all with {@link #END}. */
	protected final void jump(String part) {
		jump = part;
	}

	void tick() throws Throwable {
		if (halted) return;
		level.players().forEach(this::watch);
		if (halted) return;
		if (rings != null) rings.tick(plane());
		talk.tick();
		if (level.getGameTime() % 5 == 0) {
			cast.forEach(this::keep);
			own.values().forEach(a -> a.tender = tender());
		}
		main.tick();
		for (Fibre f : List.copyOf(beside)) {
			f.tick();
			if (f.done()) beside.remove(f);
		}
	}

	/** Whoever is in the air or on his way goes on, even where no land is loaded. */
	protected final void keep(Entity e) {
		if (!e.isRemoved() && (e instanceof B2Entity a ? !a.has(B2Entity.GROUND) || a instanceof Puppet p && !p.auto().idle() : e instanceof ParachuteEntity || e instanceof SetEntity || e instanceof PersonEntity person && person.farthest() > 0)) Land.keepGoing(level, e);
	}

	/** How often this part has gone wrong already. */
	protected final int tries() {
		return story.tries();
	}

	/** How much of every knock and hit reaches the aircraft of the players: less and less for somebody who has failed here before. */
	protected float tender() {
		return Math.max(0.4F, 1 - 0.2F * tries());
	}

	boolean over() {
		return !halted && main != null && main.done();
	}

	/** Nothing goes on any more; what is there stays until the next try. */
	void halt() {
		halted = true;
		rate(20);
		for (ServerPlayer p : level.players()) p.setInvisible(false);
		if (main != null) main.stop();
		beside.forEach(Fibre::stop);
		beside.clear();
		talk.hush();
	}

	void stop() {
		halt();
		for (Entity e : cast) e.discard();
		cast.clear();
	}

	private void tidy() {
		shown = null;
		beside.forEach(Fibre::stop);
		beside.clear();
		rings = null;
		story.stand("rings", null);
		story.stand("hint", null);
	}

	/** The world as it has to be before anybody comes on stage. */
	private void clean() {
		story.cue("black", new CompoundTag());
		List<Entity> all = new ArrayList<>();
		for (Entity e : level.getAllEntities()) if (e instanceof B2Entity || e instanceof PersonEntity || e instanceof RocketEntity || e instanceof BombEntity || e instanceof DebrisEntity || e instanceof ParachuteEntity || e instanceof ItemEntity || e instanceof Display || e instanceof SetEntity) all.add(e);
		all.forEach(e -> {
			e.ejectPassengers();
			e.discard();
		});
		for (ServerPlayer p : level.players()) fresh(p);
		story.tear();
	}

	protected final void fresh(ServerPlayer p) {
		p.stopRiding();
		p.setInvisible(false);
		p.setGameMode(GameType.ADVENTURE);
		p.setHealth(p.getMaxHealth());
		p.getFoodData().eat(20, 1);
		p.clearFire();
		p.removeAllEffects();
		p.getInventory().clearContent();
		p.setDeltaMovement(Vec3.ZERO);
	}

	// ---- the players ----------------------------------------------------------------------------------------------------------------

	/** Whose decisions count: the host, or the first who came. */
	protected final @Nullable ServerPlayer lead() {
		List<ServerPlayer> all = level.players();
		for (ServerPlayer p : all) if (level.getServer().isSingleplayerOwner(p.nameAndId())) return p;
		return all.isEmpty() ? null : all.getFirst();
	}

	protected final List<ServerPlayer> crew() {
		return List.copyOf(level.players());
	}

	/** Places for all players: the one who leads stands there, the others beside and behind him. */
	private static Vec3 beside(Vec3 at, float yaw, int n, double gap) {
		if (n == 0) return at;
		double r = Math.toRadians(yaw), side = (n % 2 == 1 ? 1 : -1) * gap * ((n + 1) / 2), back = gap * 0.6 * ((n + 1) / 2);
		return at.add(-Math.cos(r) * side + Math.sin(r) * back, 0, -Math.sin(r) * side - Math.cos(r) * back);
	}

	private List<ServerPlayer> inOrder() {
		List<ServerPlayer> all = new ArrayList<>(level.players());
		ServerPlayer lead = lead();
		all.remove(lead);
		if (lead != null) all.addFirst(lead);
		return all;
	}

	/** Puts the players on their feet somewhere. */
	protected final void place(double x, double y, double z, float yaw) {
		place(new Vec3(x, y, z), yaw, 0);
	}

	protected final void place(Vec3 at, float yaw, float pitch) {
		game(() -> {
			hidden = false;
			int n = 0;
			for (ServerPlayer p : inOrder()) put(p, beside(at, yaw, n++, 1.1), yaw, pitch);
		});
	}

	/** The players look somewhere else, while nobody sees them turn. */
	protected final void turn(float yaw) {
		game(() -> {
			for (ServerPlayer p : level.players()) if (p.getVehicle() == null) p.teleportTo(level, p.getX(), p.getY(), p.getZ(), Set.of(), yaw, 0, true);
		});
	}

	/** On his own feet. */
	protected final void stand(ServerPlayer p, Vec3 at, float yaw) {
		put(p, at, yaw, 0);
	}

	private void put(ServerPlayer p, Vec3 at, float yaw, float pitch) {
		p.stopRiding();
		if (p.gameMode() != GameType.ADVENTURE) p.setGameMode(GameType.ADVENTURE);
		p.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw, pitch, true);
		p.setDeltaMovement(Vec3.ZERO);
	}

	/** Takes the players out of the picture and to a place near which the camera is going to be. */
	protected final void vanish(double x, double y, double z) {
		game(() -> {
			hidden = true;
			for (ServerPlayer p : level.players()) vanish(p, new Vec3(x, y, z));
		});
	}

	private void vanish(ServerPlayer p, Vec3 at) {
		p.stopRiding();
		p.setGameMode(GameType.SPECTATOR);
		p.teleportTo(level, at.x, at.y, at.z, Set.of(), p.getYRot(), 0, true);
		p.setDeltaMovement(Vec3.ZERO);
	}

	// ---- aircraft of the players ------------------------------------------------------------------------------------------------------

	/** The aircraft in which the first player sits, or the one that belongs to him. */
	protected final @Nullable JetEntity plane() {
		ServerPlayer lead = lead();
		if (lead == null) return null;
		if (lead.getVehicle() instanceof JetEntity jet) return jet;
		JetEntity mine = own.get(lead.getUUID());
		return mine == null || mine.isRemoved() ? null : mine;
	}

	/** Every player's aircraft stands in its own hangar. */
	protected final void park() {
		game(() -> {
			int n = 0;
			for (ServerPlayer p : inOrder()) {
				int hangar = Math.min(n++, 2);
				jet(p, new Vec3(Skala.HANGAR_X + 14, Skala.F, Skala.HANGAR_Z[hangar] + 0.5), 90);
			}
		});
	}

	/** A new aircraft for a player. */
	private JetEntity jet(ServerPlayer p, Vec3 at, float yaw) {
		JetEntity old = own.remove(p.getUUID());
		if (old != null) {
			old.ejectPassengers();
			old.discard();
		}
		JetEntity jet = new JetEntity(B2Registry.JET, level);
		jet.paint(JetEntity.NORTH);
		jet.setFlagsOnGround();
		jet.place(at.x, at.y, at.z, yaw);
		jet.renew();
		jet.tender = tender();
		level.addFreshEntity(jet);
		own.put(p.getUUID(), jet);
		return jet;
	}

	/** Every player's aircraft on the ground, with its pilot in it. */
	protected final void seat(Vec3 at, float yaw, double gap) {
		game(() -> {
			hidden = false;
			int n = 0;
			for (ServerPlayer p : inOrder()) board(p, jet(p, beside(at, yaw, n++, gap), yaw));
		});
	}

	/** The same one behind the other, where there is no room beside each other. @param gap blocks between them */
	protected final void queue(Vec3 at, float yaw, double gap) {
		game(() -> {
			hidden = false;
			double r = Math.toRadians(yaw);
			int n = 0;
			for (ServerPlayer p : inOrder()) board(p, jet(p, at.add(Math.sin(r) * gap * n, 0, -Math.cos(r) * gap * n++), yaw));
		});
	}

	/** Every player in the air, wheels up. @param speed m/s */
	protected final void launch(Vec3 at, float yaw, double speed) {
		game(() -> {
			hidden = false;
			int n = 0;
			for (ServerPlayer p : inOrder()) launch(p, beside(at, yaw, n++, GAP), yaw, speed);
		});
	}

	private void launch(ServerPlayer p, Vec3 at, float yaw, double speed) {
		JetEntity jet = jet(p, at, yaw);
		double r = Math.toRadians(yaw);
		jet.airborne(at, new Vec3(-Math.sin(r), 0, Math.cos(r)).scale(speed), 0.62);
		board(p, jet);
	}

	protected final void board(ServerPlayer p, B2Entity jet) {
		if (p.gameMode() != GameType.ADVENTURE) p.setGameMode(GameType.ADVENTURE);
		p.stopRiding();
		p.teleportTo(level, jet.getX(), jet.getY() + 2, jet.getZ(), Set.of(), jet.getYRot(), 0, true);
		p.startRiding(jet, true, true);
	}

	/** The first player sits in an aircraft. */
	protected final boolean aboard() {
		ServerPlayer lead = lead();
		return lead != null && lead.getVehicle() instanceof JetEntity;
	}

	protected final boolean flying() {
		return aboard() && !plane().has(B2Entity.GROUND);
	}

	/** Above the sea, blocks. */
	protected final double height() {
		JetEntity a = plane();
		return a == null ? 0 : a.getY() - 63;
	}

	/** Of the first player's aircraft, km/h. */
	protected final double speed() {
		JetEntity a = plane();
		return a == null ? 0 : a.velocity().length() * 3.6;
	}

	/** From the first player to a place, over the ground. */
	protected final double far(double x, double z) {
		ServerPlayer lead = lead();
		return lead == null ? 1e9 : Math.hypot(lead.getX() - x, lead.getZ() - z);
	}

	protected final double far(Entity e) {
		ServerPlayer lead = lead();
		return lead == null || e == null ? 1e9 : lead.position().distanceTo(e.position());
	}

	// ---- what the players do ------------------------------------------------------------------------------------------------------------

	/** Somebody has come into the world. */
	protected void joined(ServerPlayer p) {
		if (halted || p == lead()) return;
		fresh(p);
		again(p);
	}

	/** Brings a player who has fallen behind back to the first one. */
	protected void again(ServerPlayer p) {
		ServerPlayer lead = lead();
		if (lead == null || lead == p) return;
		if (hidden) vanish(p, lead.position());
		else if (flying()) {
			B2Entity a = plane();
			Vec3 v = a.velocity(), flat = v.horizontalDistance() < 1 ? new Vec3(0, 0, 1) : new Vec3(v.x, 0, v.z).normalize();
			launch(p, a.position().subtract(flat.scale(160)).add(0, 25, 0), (float) Math.toDegrees(Math.atan2(-flat.x, flat.z)), Math.max(60, v.length()));
		} else {
			put(p, lead.position(), lead.getYRot(), 0);
			if (own.containsKey(lead.getUUID()) && !own.containsKey(p.getUUID())) {
				int n = Math.min(own.size(), Skala.HANGAR_Z.length - 1);
				jet(p, new Vec3(Skala.HANGAR_X + 14, Skala.F, Skala.HANGAR_Z[n] + 0.5), 90);
			}
		}
	}

	protected void left(ServerPlayer p) {
		JetEntity jet = own.remove(p.getUUID());
		if (jet != null) jet.discard();
	}

	/** Somebody would have died. */
	void fell(ServerPlayer p) {
		p.setGameMode(GameType.SPECTATOR);
		p.setDeltaMovement(Vec3.ZERO);
		if (p == lead()) game(() -> story.fail(downed()));
		else beside(() -> {
			pause(3);
			game(() -> {
				if (!p.isRemoved()) again(p);
			});
		});
	}

	/** What the black screen says when the first player is down. */
	protected String downed() {
		return "down";
	}

	private void watch(ServerPlayer p) {
		// nobody may fall out of the world or wade through the sea for minutes
		if (!hidden && p.getY() < -20) fell(p);
		if (p != lead() || mayEject || hidden || !(p.getVehicle() instanceof ParachuteEntity)) {
			if (p == lead()) chute = 0;
			return;
		}
		if (++chute == 50) story.fail("ejected");
	}

	void did(ServerPlayer player, String what) {
		if (player == lead() || what.startsWith("spot:") || what.equals("friend")) deeds.merge(what, 1, Integer::sum);
	}

	void reply(ServerPlayer player, ReplyPayload reply) {
		switch (reply.kind()) {
			case ReplyPayload.ANSWER -> {
				if (reply.number() < 0 || reply.number() > 7 || question == 0 || !reply.what().equals(String.valueOf(question))) return;
				if (player == lead()) answer = reply.number();
				else {
					CompoundTag t = new CompoundTag();
					t.putString("who", player.getScoreboardName());
					t.putInt("n", reply.number());
					story.cue("vote", t);
				}
			}
			case ReplyPayload.SKIP -> {
				if (player != lead() || !scene) return;
				skipping = true;
				talk.hush();
			}
			case ReplyPayload.DEED -> did(player, reply.what());
			case ReplyPayload.READY -> {
				if (player == lead()) ready = reply.number();
			}
			case ReplyPayload.AGAIN -> {
				if (player != lead()) {
					// only the first player decides about the story. Everybody else comes back to him
					if (reply.what().isEmpty() && !halted) again(player);
					return;
				}
				if (reply.what().isEmpty()) story.fail("wish");
				else story.go(reply.what());
			}
			default -> { }
		}
	}

	/** How often the first player has done something since {@link #forget}. */
	protected final int done(String deed) {
		return deeds.getOrDefault(deed, 0);
	}

	protected final void forget(String... names) {
		for (String s : names) deeds.remove(s);
	}

	/** Places of all explosions of this episode. */
	protected final List<Vec3> blasts() {
		return blasts;
	}

	/** Back to the last mark. @param why the name of a text */
	protected final void fail(String why) {
		story.fail(why);
	}

	/** A bomb has gone off here long ago. @param fire it still burns */
	protected final void scar(Vec3 at, boolean fire) {
		Blasts.scar(level, at, 5);
		Blasts.hole(level, at.add(0, 0.3, 0), 5, fire);
	}

	/** A bomb has gone off here. @param fire it burns afterwards */
	protected final void crater(Vec3 at, boolean fire) {
		Blasts.scar(level, at, 5);
		level.explode(null, null, null, at.x, at.y + 0.3, at.z, 5, fire, Level.ExplosionInteraction.BLOCK);
		Net.blast(level, new BlastPayload(BlastPayload.BOMB, at, 1, Vec3.ZERO));
	}

	/** Somebody has got out of an aircraft in time. */
	protected final void chutes(@Nullable B2Entity from, Who who, int crew) {
		if (from == null) return;
		for (int i = 0; i < crew; i++) {
			ParachuteEntity p = new ParachuteEntity(B2Registry.PARACHUTE, level);
			p.drift(from.position().add(i * 9, 8 + i * 5, i * 7), from.velocity());
			add(p);
			PersonEntity pilot = new PersonEntity(B2Registry.PERSON, level);
			pilot.who(who);
			pilot.put(p.position(), 0);
			add(pilot);
			pilot.startRiding(p, true, false);
		}
	}

	/** A player sits in his own aircraft at once. */
	protected final void sit(ServerPlayer p) {
		JetEntity jet = own.get(p.getUUID());
		if (jet != null) board(p, jet);
	}

	/** A missile without a charge comes after the first player from behind. */
	protected final RocketEntity lesson() {
		return game(() -> {
			JetEntity a = plane();
			Vec3 v = a.velocity(), way = v.normalize(), at = a.position().add(0, 3, 0).subtract(way.scale(210)).add(0, 14, 0);
			RocketEntity r = new RocketEntity(B2Registry.ROCKET, level);
			r.launch(a, null, a, null, way, at, v.scale(1.15), Vec3.ZERO);
			r.teach();
			level.addFreshEntity(r);
			cast.add(r);
			ServerPlayer lead = lead();
			if (lead != null) ServerPlayNetworking.send(lead, new VoicePayload("rocket", 0));
			return r;
		});
	}

	// ---- facts ----------------------------------------------------------------------------------------------------------------------------

	protected final int fact(String name) {
		return story.state().facts.getOrDefault(name, 0);
	}

	protected final boolean is(String name) {
		return fact(name) != 0;
	}

	/** Remembers something for the rest of the story. */
	protected final void note(String name, int value) {
		game(() -> {
			story.state().facts.put(name, value);
			story.save();
		});
	}

	/** Somebody thinks better or worse of the player, and says so with a small line in the corner. */
	protected final void remember(Who who, String key, int trust) {
		game(() -> {
			story.state().facts.merge("trust." + who.id(), trust, Integer::sum);
			story.save();
			CompoundTag t = new CompoundTag();
			t.putString("who", who.id());
			t.putString("key", key);
			t.putInt("trust", trust);
			story.cue("remember", t);
		});
	}

	// ---- time ------------------------------------------------------------------------------------------------------------------------------

	private static Fibre mine() {
		Fibre f = Fibre.mine();
		if (f == null) throw new IllegalStateException("Only a script can wait");
		return f;
	}

	/** Lets the game do something with the world. */
	protected final <T> T game(Supplier<T> work) {
		Fibre f = Fibre.mine();
		return f == null ? work.get() : f.game(work);
	}

	protected final void game(Runnable work) {
		game(() -> {
			work.run();
			return null;
		});
	}

	/** Only the script of the scene itself is in a hurry when it is skipped, not what goes on beside it. */
	private boolean hurried(Fibre f) {
		return skipping && f == showing;
	}

	/** Whether whoever asks belongs to a scene that is being skipped. */
	private boolean skips() {
		return skips(Fibre.mine());
	}

	private boolean skips(@Nullable Fibre f) {
		Fibre s = showing;
		return skipping && (f == null || s == null || f.under(s));
	}

	/** Waits as long as the scene has planned it; when somebody is speaking who takes his time, a little longer, see {@link Talk#pace}. */
	protected final void pause(double seconds) {
		Fibre me = mine();
		if (hurried(me)) return;
		double[] left = {Math.round(seconds * 20)};
		me.pause(() -> {
			if (hurried(me) || left[0] < 0.01) return true;
			left[0] -= talk.pace();
			return false;
		});
	}

	/** Waits so many seconds, whoever speaks: for what has its own speed, such as a fall, a run or a clock. */
	protected final void exactly(double seconds) {
		Fibre me = mine();
		if (hurried(me)) return;
		long[] left = {Math.round(seconds * 20)};
		me.pause(() -> hurried(me) || left[0]-- <= 0);
	}

	protected final void until(BooleanSupplier true_) {
		Fibre me = mine();
		me.pause(() -> hurried(me) || true_.getAsBoolean());
	}

	/** @return whether it came true in time */
	protected final boolean until(double seconds, BooleanSupplier true_) {
		double[] left = {Math.round(seconds * 20)};
		boolean[] so = new boolean[1];
		Fibre me = mine();
		me.pause(() -> {
			if (hurried(me) || (so[0] = true_.getAsBoolean()) || left[0] < 0.01) return true;
			left[0] -= talk.pace();
			return false;
		});
		return so[0];
	}

	/** Something that goes on at the same time, until it ends by itself or the part is over. */
	protected final Fibre beside(Runnable script) {
		Fibre f = new Fibre(id + " beside", script);
		game(() -> beside.add(f));
		return f;
	}

	protected final void end(@Nullable Fibre f) {
		if (f == null) return;
		game(() -> {
			f.stop();
			beside.remove(f);
		});
	}

	// ---- words -----------------------------------------------------------------------------------------------------------------------------

	/** Whoever speaks over the radio and is seen meanwhile. */
	private @Nullable PersonEntity shown;

	private int line(String key, int breath) {
		Lines.Line line = Lines.of(key);
		return talk.add(key, shown != null && shown.who() == line.who() ? shown : line.radio() ? null : find(line.who()), breath);
	}

	/** Somebody is in the picture while he speaks, over the radio or because there are two of his kind, so that his mouth has to move. */
	protected final void shown(@Nullable PersonEntity who) {
		shown = who;
	}

	/** Says a line and waits for its end. */
	protected final void say(String key) {
		say(key, -1);
	}

	/** @param breath ticks of silence after it, less than usual when somebody is interrupted */
	protected final void say(String key, int breath) {
		if (skips()) return;
		Lines.Line line = Lines.of(key);
		PersonEntity who = cutter == null || line.radio() ? null : find(line.who());
		double long_ = line.ticks() / 20.0;
		if (who != null) {
			film(game(() -> cutter.says(who, long_, line.mood())));
			game(() -> cutter.turn(who));
		}
		int n = game(() -> line(key, breath));
		Fibre me = mine();
		// somebody who speaks for a long time is not looked at all the time
		Cutter c = cutter;
		for (int at = 0; who != null && c != null && !skips(me); ) {
			int from = at, next = game(() -> c.change(line, from));
			if (next < 0) break;
			me.pause(() -> skips(me) || talk.heard(n) || talk.since(n) >= next);
			if (skips(me) || game(() -> talk.heard(n))) break;
			film(game(() -> c.goesOn(who, (line.ticks() - next) / 20.0, line.mood())));
			at = next;
		}
		me.pause(() -> skips(me) || talk.heard(n));
	}

	/** A scene in which people speak with each other. The camera films it by itself: everything that is said gets a take of its own, unless the script has one. */
	protected final void talk(Runnable script, PersonEntity... people) {
		Cutter before = cutter;
		Runnable filmed = () -> {
			cutter = game(() -> new Cutter(level, List.of(people), id + people[0].who() + people.length));
			script.run();
			cutter = before;
		};
		if (scene) filmed.run();
		else scene(filmed);
		cutter = before;
	}

	/** Somebody comes to a talk that goes on already, or goes away from it. */
	protected final void joins(PersonEntity who) {
		if (cutter != null) game(() -> cutter.joins(who));
	}

	protected final void leaves(PersonEntity who) {
		if (cutter != null) game(() -> cutter.leaves(who));
	}

	/** The next lines are filmed by the script itself. */
	protected final void byHand(Runnable script) {
		Cutter c = cutter;
		cutter = null;
		script.run();
		cutter = c;
	}

	/** A laugh, a sob, a breath, beside everything else that is heard; without a recording of it there is nothing. */
	protected final void breathe(String key) {
		if (skips() || !Lines.known(key)) return;
		game(() -> {
			PersonEntity who = shown != null && shown.who() == Lines.of(key).who() ? shown : find(Lines.of(key).who());
			CompoundTag t = new CompoundTag();
			t.putString("key", key);
			if (who != null && who.carrier() == null) t.putInt("person", who.getId());
			cue("breath", t);
		});
	}

	/** The same, and the script goes on when it is nearly over. @param least seconds without a recording of it */
	protected final void breathe(String key, double least) {
		breathe(key);
		exactly(Math.max(least, takes(key) - 0.25));
	}

	/** What the one whom the player plays does without a word: gasp, sigh, relief, pain or sob. */
	protected final void sigh(String what) {
		if (skips()) return;
		game(() -> {
			CompoundTag t = new CompoundTag();
			t.putString("what", what);
			cue("sigh", t);
		});
	}

	/** Seconds that a laugh or a sob takes, 0 without a recording. */
	protected final double takes(String key) {
		return Lines.known(key) ? Lines.of(key).ticks() / 20.0 : 0;
	}

	/** Lines that are spoken while the script goes on. */
	protected final void tell(String... keys) {
		if (skips()) return;
		game(() -> {
			for (String key : keys) line(key, -1);
		});
	}

	/** Waits until nobody speaks any more. */
	protected final void silence() {
		Fibre me = mine();
		me.pause(() -> skips(me) || talk.silent());
	}

	protected final boolean quiet() {
		return talk.silent();
	}

	protected final void hush() {
		game(talk::hush);
	}

	/** Lets the players choose. @param options names of lines that the player says, without a voice, @return which one, from 0 */
	protected final int ask(String... options) {
		return ask(0, 0, options);
	}

	/** @param otherwise what counts when nobody has chosen after some seconds */
	protected final int ask(double seconds, int otherwise, String... options) {
		boolean skipped = skipping;
		skipping = false;
		PersonEntity me = cutter == null ? null : find(Who.YOU);
		if (me != null && !skipped) film(game(() -> cutter.thinks(me)));
		int n = game(() -> {
			answer = -1;
			question++;
			ListTag list = new ListTag();
			for (String o : options) list.add(StringTag.valueOf(o));
			CompoundTag t = new CompoundTag();
			t.put("options", list);
			t.putInt("ticks", (int) (seconds * 20));
			t.putString("id", String.valueOf(question));
			story.stand("ask", t);
			return question;
		});
		long[] left = {seconds == 0 ? Long.MAX_VALUE : Math.round(seconds * 20)};
		mine().pause(() -> answer >= 0 && answer < options.length || left[0]-- <= 0);
		return game(() -> {
			int chosen = answer >= 0 && answer < options.length ? answer : otherwise;
			story.stand("ask", null);
			CompoundTag t = new CompoundTag();
			t.putInt("n", chosen);
			t.putString("id", String.valueOf(n));
			story.cue("asked", t);
			skipping = skipped;
			return chosen;
		});
	}

	// ---- tasks -------------------------------------------------------------------------------------------------------------------------------

	private CompoundTag words(String key, Object... values) {
		CompoundTag t = new CompoundTag();
		t.putString("key", key);
		ListTag list = new ListTag();
		for (Object v : values) list.add(StringTag.valueOf(String.valueOf(v)));
		t.put("with", list);
		return t;
	}

	/** What there is to do now, in the corner of the screen. */
	protected final void goal(String key, Object... values) {
		game(() -> story.stand("goal", words(key, values)));
	}

	/** It is done. */
	protected final void done() {
		game(() -> {
			story.stand("goal", null);
			story.cue("done", new CompoundTag());
		});
	}

	protected final void noGoal() {
		game(() -> story.stand("goal", null));
	}

	/** Which keys to press; {@code {gear}} in the text stands for the key that the player has chosen. */
	protected final void hint(String key, Object... values) {
		game(() -> story.stand("hint", words(key, values)));
	}

	protected final void noHint() {
		game(() -> story.stand("hint", null));
	}

	/** Marks a place in the world. @param id marks with the same name replace each other */
	protected final void mark(String id, Vec3 at, String label) {
		game(() -> {
			CompoundTag t = words(label);
			t.putDouble("x", at.x);
			t.putDouble("y", at.y);
			t.putDouble("z", at.z);
			story.stand("mark." + id, t);
		});
	}

	protected final void mark(String id, Entity on, String label) {
		game(() -> {
			CompoundTag t = words(label);
			t.putInt("on", on.getId());
			story.stand("mark." + id, t);
		});
	}

	protected final void noMark(String id) {
		game(() -> story.stand("mark." + id, null));
	}

	/** Something that can be used with the right button. {@link #used} says whether somebody has. */
	protected final void spot(String id, Vec3 at, String label) {
		game(() -> {
			deeds.remove("spot:" + id);
			CompoundTag t = words(label);
			t.putDouble("x", at.x);
			t.putDouble("y", at.y);
			t.putDouble("z", at.z);
			story.stand("spot." + id, t);
		});
	}

	protected final void spot(String id, Entity on, String label) {
		game(() -> {
			deeds.remove("spot:" + id);
			CompoundTag t = words(label);
			t.putInt("on", on.getId());
			story.stand("spot." + id, t);
		});
	}

	protected final void noSpot(String id) {
		game(() -> story.stand("spot." + id, null));
	}

	protected final boolean used(String id) {
		return done("spot:" + id) > 0;
	}

	/** Waits until the player speaks to somebody. */
	protected final void meet(PersonEntity who) {
		String id = who.who().id();
		spot(id, who, "talk");
		mine().pause(() -> used(id));
		noSpot(id);
		game(() -> {
			ServerPlayer lead = lead();
			if (lead != null) who.look(lead);
		});
	}

	/** Rings in the air, one after the other. */
	protected final Rings rings(double radius, List<Vec3> at) {
		return game(() -> rings = new Rings(story, radius, at));
	}

	protected final void noRings() {
		game(() -> {
			rings = null;
			story.stand("rings", null);
		});
	}

	/** This is no story: the players can change what they have chosen at any time. */
	protected final void offer() {
		game(() -> {
			CompoundTag t = new CompoundTag();
			for (Choices c : Choices.values()) t.putInt(c.key, fact(c.key));
			story.stand("free", t);
		});
	}

	// ---- pictures ------------------------------------------------------------------------------------------------------------------------------

	void cue(String kind, CompoundTag data) {
		story.cue(kind, data);
	}

	private void cue(String kind, String name, double value) {
		CompoundTag t = new CompoundTag();
		t.putDouble(name, value);
		game(() -> story.cue(kind, t));
	}

	/** A scene that belongs to the camera: black bars, no hands on the controls. The first player may skip it. */
	protected final void scene(Runnable script) {
		Fibre mine = mine();
		skipping = false;
		showing = mine;
		scene = true;
		List<Fibre> before = game(() -> List.copyOf(beside));
		game(() -> {
			talk.hush();
			CompoundTag t = new CompoundTag();
			t.putBoolean("on", true);
			story.stand("scene", t);
		});
		script.run();
		boolean skipped = skipping;
		scene = skipping = false;
		showing = null;
		game(() -> {
			if (skipped) {
				talk.hush();
				story.cue("black", new CompoundTag());
				// what only belonged to the scene ends with it
				for (Fibre f : List.copyOf(beside)) if (!before.contains(f) && f.under(mine)) {
					f.stop();
					beside.remove(f);
				}
			}
			rate(20);
			for (ServerPlayer p : level.players()) p.setInvisible(false);
			if (skipped) story.cue("photo", new CompoundTag());
			for (Entity e : cast) if (skipped && e instanceof PersonEntity p) p.arrive();
			story.stand("scene", null);
			tellPlaces();
			story.cue("cut", new CompoundTag());
		});
		if (skipped) light(0.6);
	}

	final boolean watching() {
		return scene;
	}

	protected final boolean skipped() {
		return skips();
	}

	/** A take of the camera, and waits for its end. */
	protected final void shot(Shot shot) {
		if (skips()) return;
		film(shot);
		pause(shot.ticks() / 20.0);
	}

	/** The same, but the script goes on. */
	protected final void film(Shot shot) {
		if (skips()) return;
		game(() -> {
			tellPlaces();
			story.cue("shot", shot.save());
		});
	}

	/** What everybody has been asked for until now belongs to the next picture, see {@link PersonEntity#tell}. */
	private void tellPlaces() {
		for (Entity e : cast) if (e instanceof PersonEntity p) p.tell();
	}

	/** The picture goes dark, and waits for it. */
	protected final void dark(double seconds) {
		if (skips()) return;
		cue("dark", "s", seconds);
		exactly(seconds);
	}

	/** The picture is black at once. */
	protected final void black() {
		if (skips()) return;
		game(() -> story.cue("black", new CompoundTag()));
	}

	/** Behind the black: waits until the land around the players is there and can be seen, but not for ever. @param usual seconds that are enough almost everywhere; a slow computer gets more */
	protected final void settle(double usual) {
		if (skips()) return;
		if (!wait(Math.max(24, usual * 3))) B2Mod.LOG.info("The land around the camera has not arrived in time");
	}

	private boolean wait(double most) {
		int n = game(() -> {
			ready = 0;
			held = true;
			CompoundTag t = new CompoundTag(), on = new CompoundTag();
			t.putInt("n", ++asked);
			on.putBoolean("on", true);
			// the curtain may still be open when a scene has been skipped
			story.cue("black", new CompoundTag());
			story.stand("hold", on);
			story.cue("settle", t);
			return asked;
		});
		boolean so = until(most, () -> ready == n && !story.torn());
		game(() -> {
			held = false;
			story.stand("hold", null);
		});
		return so;
	}

	/** Whether the aircraft of the story have to wait where they are. */
	boolean held() {
		return held;
	}

	/** The first take after the black: the camera goes to its places and waits there until the land in front of it can be seen. */
	protected final void open(Shot shot) {
		glance(shot);
		film(shot);
	}

	/** Behind the black as well: everything that a take is going to show is there at once then. The place where it begins comes last. */
	protected final void glance(Shot shot) {
		double left = 30;
		for (int i = shot.stops() - 1; i >= 0 && !skips(); i--) {
			film(shot.still(i));
			long begin = game(level::getGameTime);
			wait(i == 0 ? Math.max(4, left) : left / 3);
			left -= (game(level::getGameTime) - begin) / 20.0;
		}
	}

	/** Whether the land around some places is there, and nothing of the last time is left on it. Asks for it as well. */
	protected final boolean there(List<Vec3> places, double wide) {
		boolean all = !story.torn();
		for (Vec3 p : places) all &= Land.ready(level, p, wide);
		return all;
	}

	/** Has the land around a place made while something else goes on, so that nobody has to wait for it when the story goes there. */
	protected final void ahead(double x, double z) {
		beside(() -> {
			while (true) {
				game(() -> Land.prepare(level, x, z, 5));
				pause(1);
			}
		});
	}

	/** The picture comes back. */
	protected final void light(double seconds) {
		if (skips()) return;
		cue("light", "s", seconds);
	}

	/** Large letters in the middle: a name and what it belongs to. */
	protected final void title(String key, double seconds) {
		if (skips()) return;
		CompoundTag t = words(key);
		t.putDouble("s", seconds);
		game(() -> story.cue("title", t));
	}

	/** Small letters in the corner: where and when. */
	protected final void caption(String key) {
		if (skips()) return;
		game(() -> story.cue("caption", words(key)));
	}

	protected final void music(@Nullable String name, double fade) {
		CompoundTag t = new CompoundTag();
		t.putString("name", name == null ? "" : name);
		t.putDouble("s", fade);
		game(() -> story.stand("music", t));
	}

	/** Heard by everybody as if it were right beside him. */
	protected final void sound(String name, double volume, double pitch) {
		if (skips()) return;
		CompoundTag t = new CompoundTag();
		t.putString("name", name);
		t.putDouble("v", volume);
		t.putDouble("p", pitch);
		game(() -> story.cue("sound", t));
	}

	protected final void sound(String name, Vec3 at, double volume, double pitch) {
		if (skips()) return;
		// to everybody: the camera may be there while the players themselves wait far away
		game(() -> {
			ClientboundSoundPacket packet = new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(B2Registry.sound(name)), SoundSource.NEUTRAL, at.x, at.y, at.z, (float) volume, (float) pitch, level.getRandom().nextLong());
			for (ServerPlayer p : level.players()) p.connection.send(packet);
		});
	}

	/** Disturbs the instruments and the radio. @param k 0 to 1 */
	protected final void noise(double k) {
		CompoundTag t = new CompoundTag();
		t.putDouble("k", k);
		game(() -> story.stand("noise", k == 0 ? null : t));
	}

	/** What the television in the canteen shows. */
	protected final void screen(@Nullable String picture) {
		CompoundTag t = new CompoundTag();
		t.putString("name", picture == null ? "" : picture);
		game(() -> story.stand("tv", t));
	}

	/** Anything else that the picture needs. */
	protected final void show(String kind, String name) {
		CompoundTag t = new CompoundTag();
		t.putString("name", name);
		game(() -> story.cue(kind, t));
	}

	// ---- the world ------------------------------------------------------------------------------------------------------------------------------

	/** Time of day. */
	protected final void hour(double hour) {
		game(() -> clock(hour));
	}

	/** What time it is. */
	protected final double hour() {
		return (level.getDayTime() / 1000.0 + 6) % 24;
	}

	private void clock(double hour) {
		level.setDayTime(Math.floorMod(Math.round((hour - 6) * 1000), 24000L));
		ClientboundSetTimePacket p = new ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(), false);
		for (ServerPlayer player : level.players()) player.connection.send(p);
	}

	/** The day goes on while something else happens. */
	protected final Fibre hour(double from, double to, double seconds) {
		return beside(() -> {
			int n = (int) (seconds * 20);
			for (int i = 0; i <= n; i++) {
				double now = from + (to - from) * i / n;
				game(() -> clock(now));
				mine().pause(new Once());
			}
		});
	}

	/** True from the second question on. */
	private static final class Once implements BooleanSupplier {
		private boolean asked;

		@Override
		public boolean getAsBoolean() {
			boolean before = asked;
			asked = true;
			return before;
		}
	}

	/** Waits for the next tick. */
	protected final void beat() {
		mine().pause(new Once());
	}

	protected final void weather(double rain, double thunder) {
		game(() -> {
			level.setWeatherParameters(rain > 0 ? 0 : 1 << 24, rain > 0 ? 1 << 24 : 0, rain > 0, thunder > 0);
			level.setRainLevel((float) rain);
			level.setThunderLevel((float) thunder);
			for (ServerPlayer p : level.players()) {
				p.connection.send(new ClientboundGameEventPacket(rain > 0 ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0));
				p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, (float) rain));
				p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, (float) thunder));
			}
		});
	}

	/** Lightning, seen from far away and by everybody. The bolts of the game end where the loaded land ends. */
	protected final void bolt(Vec3 at) {
		if (skips()) return;
		CompoundTag t = new CompoundTag();
		t.putDouble("x", at.x);
		t.putDouble("y", at.y);
		t.putDouble("z", at.z);
		game(() -> story.cue("bolt", t));
	}

	/** The colours of the next takes, a name that the client knows: dawn, warm, cold, alarm, grey, office, memory, war, fire; or nothing for the usual ones. */
	protected final void tone(String name) {
		tone = name;
		show("tone", name);
	}

	private String tone = "";

	// ---- the player in front of the camera --------------------------------------------------------------------------------------------------

	/** Somebody who stands for the first player as long as the camera films him. Those who play with him stand behind him. */
	protected final PersonEntity self(Vec3 at, float yaw) {
		return game(() -> {
			PersonEntity first = null;
			cast.removeIf(e -> {
				boolean old = e instanceof PersonEntity p && p.who() == Who.YOU;
				if (old) e.discard();
				return old;
			});
			int n = 0;
			for (ServerPlayer p : inOrder()) {
				PersonEntity d = new PersonEntity(B2Registry.PERSON, level);
				d.who(Who.YOU);
				d.stands(p);
				d.put(beside(at, yaw, n++, 1.15), yaw);
				add(d);
				if (first == null) first = d;
			}
			if (first == null) {
				first = new PersonEntity(B2Registry.PERSON, level);
				first.who(Who.YOU);
				first.put(at, yaw);
				add(first);
			}
			return first;
		});
	}

	protected final PersonEntity self(double x, double y, double z, float yaw) {
		return self(new Vec3(x, y, z), yaw);
	}

	/** For a talk: somebody stands for the player in front of somebody else, where the player has come from, and the player himself is out of the way. */
	protected final PersonEntity before(PersonEntity who, double far) {
		return game(() -> {
			ServerPlayer lead = lead();
			Vec3 to = lead == null ? new Vec3(0, 0, 1) : lead.position().subtract(who.position()).multiply(1, 0, 1);
			to = to.lengthSqr() < 0.04 ? new Vec3(0, 0, 1) : to.normalize();
			Vec3 at = who.position().add(to.scale(far));
			PersonEntity me = self(at, (float) Math.toDegrees(Math.atan2(to.x, -to.z)));
			me.look(who);
			aside(at);
			return me;
		});
	}

	/** The players are out of the picture, but near: below the ground, where nobody sees them. */
	protected final void aside(Vec3 at) {
		vanish(at.x, at.y - 5, at.z);
	}

	/** Where a third one stands who joins two. @param side degrees from the line between them, @param far blocks from the first */
	protected static Vec3 third(PersonEntity a, PersonEntity b, double side, double far) {
		Vec3 to = b.position().subtract(a.position()).multiply(1, 0, 1).normalize();
		double r = Math.toRadians(side);
		return a.position().add(new Vec3(to.x * Math.cos(r) - to.z * Math.sin(r), 0, to.x * Math.sin(r) + to.z * Math.cos(r)).scale(far));
	}

	/** Somebody is at once at another place, while the camera looks somewhere else. */
	protected final void jump(PersonEntity who, Vec3 at, Vec3 facing) {
		game(() -> {
			Vec3 to = facing.subtract(at);
			who.put(at, (float) Math.toDegrees(Math.atan2(-to.x, to.z)));
		});
	}

	/** Something that lies or stands around in a scene. @param turn all its turns, @param size 1 is the size of a block */
	protected final @Nullable Entity prop(ItemStack what, Vec3 at, Quaternionf turn, float size) {
		return game(() -> {
			CompoundTag t = new CompoundTag(), form = new CompoundTag();
			t.putString("id", "minecraft:item_display");
			ItemStack.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), what).result().ifPresent(i -> t.put("item", i));
			form.put("left_rotation", numbers(turn.x, turn.y, turn.z, turn.w));
			form.put("right_rotation", numbers(0, 0, 0, 1));
			form.put("scale", numbers(size, size, size));
			form.put("translation", numbers(0, 0, 0));
			t.put("transformation", form);
			t.putInt("teleport_duration", 2);
			Entity e = EntityType.loadEntityRecursive(t, level, EntitySpawnReason.EVENT, made -> made);
			if (e == null) return null;
			e.snapTo(at.x, at.y, at.z, 0, 0);
			return add(e);
		});
	}

	/** Lets something glide through some places, softly, while the script goes on. */
	protected final void glide(@Nullable Entity what, double seconds, Vec3... way) {
		if (what == null || skips()) return;
		beside(() -> {
			int n = (int) (seconds * 20);
			for (int i = 1; i <= n; i++) {
				double at = (way.length - 1) * (double) i / n;
				int k = Math.min((int) at, way.length - 2);
				double t = at - k;
				Vec3 a = way[Math.max(0, k - 1)], b = way[k], c = way[k + 1], d = way[Math.min(way.length - 1, k + 2)];
				Vec3 now = b.scale(2).add(c.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t * t)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(t * t * t)).scale(0.5);
				Vec3 dir = now.subtract(game(what::position));
				game(() -> what.snapTo(now.x, now.y, now.z, (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), (float) -Math.toDegrees(Math.atan2(dir.y, dir.horizontalDistance()))));
				beat();
			}
		});
	}

	/** The one who stood for the player is gone, and the player stands somewhere himself again. */
	protected final void leave(Vec3 at, float yaw) {
		place(at, yaw, 0);
		game(() -> cast.removeIf(e -> {
			boolean old = e instanceof PersonEntity p && p.who() == Who.YOU;
			if (old) e.discard();
			return old;
		}));
	}

	private static ListTag numbers(float... n) {
		ListTag list = new ListTag();
		for (float f : n) list.add(FloatTag.valueOf(f));
		return list;
	}

	/** The camera goes into the eyes of whoever stands for the player, and then it is him again. The scene has to end with this. */
	protected final void wake(PersonEntity me) {
		if (!skips()) {
			game(() -> {
				me.stay(PersonEntity.Gesture.NONE);
				me.look((Entity) null);
			});
			film(Shot.of(0.95).on(me, Shot.FACING).watch(me, Shot.FACING).hand(0.1).soft(0.4).key(0.62, 1.95, 1.75, 0, 1.56, -7, 50).key(0.02, 1.64, 0.05, 0, 1.56, -7, 0));
			pause(0.95);
		}
		back(me);
	}

	/** The player stands where the other one stood. */
	protected final void back(PersonEntity me) {
		Vec3 at = game(() -> me.position());
		float yaw = game(() -> me.getYRot());
		place(at, yaw, 0);
		game(() -> cast.removeIf(e -> {
			boolean old = e instanceof PersonEntity p && p.who() == Who.YOU;
			if (old) e.discard();
			return old;
		}));
	}

	// ---- in the air, and in rooms that fly along ---------------------------------------------------------------------------------------

	/** Somebody sits at the controls of a fighter, and can be seen there from near. For the players themselves it is somebody who stands for them. */
	protected final PersonEntity pilot(Who who, B2Entity in) {
		return aboard(who, in, 0, 2.56, -5.44, 0, PersonEntity.Gesture.FLY);
	}

	/** Somebody has his place on something that moves. @param yaw away from where it looks, degrees to the right */
	protected final PersonEntity aboard(Who who, Entity on, double x, double y, double z, float yaw, PersonEntity.Gesture how) {
		return game(() -> {
			PersonEntity p = new PersonEntity(B2Registry.PERSON, level);
			p.who(who);
			p.pin(on, new Vec3(x, y, z), yaw);
			p.stay(how);
			if (who == Who.YOU) {
				ServerPlayer lead = lead();
				if (lead != null) p.stands(lead);
				// nobody sits there twice
				for (ServerPlayer player : level.players()) if (player.getVehicle() == on) player.setInvisible(true);
			}
			add(p);
			return p;
		});
	}

	/** A room in which a scene plays, somewhere below or above somebody who flies. @param yaw where its front looks */
	protected final SetEntity room(SetEntity.Kind kind, Entity with, Vec3 off, float yaw) {
		return game(() -> {
			SetEntity s = new SetEntity(B2Registry.SET, level);
			s.kind(kind);
			s.setYRot(yaw);
			s.with(with, off);
			add(s);
			return s;
		});
	}

	private float rate = 20;

	/** Time goes slower for everybody. @param k 1 is usual */
	protected final void slow(double k) {
		game(() -> rate((float) (20 * k)));
	}

	private void rate(float to) {
		if (to == rate) return;
		rate = to;
		level.getServer().tickRateManager().setTickRate(to);
	}

	/** The camera gets a blow. */
	protected final void jolt(double k) {
		if (skips()) return;
		cue("jolt", "k", k);
	}

	/** What hangs in the air: "ash", "dust", or nothing. */
	protected final void air(String name) {
		show("air", name);
	}

	/** What goes on around the people, so that the places sound like it. @param what "war", "ash" when it is over, "crowd", or "" on a quiet day */
	protected final void around(String what) {
		CompoundTag t = new CompoundTag();
		t.putString("name", what);
		game(() -> story.stand("around", t));
	}

	/** One or two pictures of nothing but black and white. */
	protected final void ink() {
		if (skips()) return;
		String before = tone;
		show("tone", "ink2");
		beat();
		show("tone", "ink");
		beat();
		beat();
		show("tone", before);
	}

	/** The photo of the last evening. @param what "take", "new", "burnt", or nothing to put it away */
	protected final void photo(String what) {
		if (skips() && !what.isEmpty()) return;
		show("photo", what);
	}

	/** Something throws somebody to another place, and he stays there. */
	protected final void fling(PersonEntity who, Vec3 to, PersonEntity.Gesture how) {
		game(() -> {
			who.stay(how);
			who.fling(to, 9, 0.7);
		});
		sound("fall", to, 0.9, 1);
	}

	// ---- who is on stage ----------------------------------------------------------------------------------------------------------------------------

	protected final @Nullable PersonEntity find(Who who) {
		for (Entity e : cast) if (e instanceof PersonEntity p && p.who() == who && !p.nameless && !p.isRemoved()) return p;
		return null;
	}

	/** Somebody stands somewhere; if he is there already he is moved. */
	protected final PersonEntity person(Who who, double x, double y, double z, float yaw) {
		return game(() -> {
			PersonEntity p = find(who);
			if (p == null) {
				p = new PersonEntity(B2Registry.PERSON, level);
				p.who(who);
				p.put(new Vec3(x, y, z), yaw);
				add(p);
			} else p.put(new Vec3(x, y, z), yaw);
			return p;
		});
	}

	/** Somebody keeps looking at somebody else. */
	protected final void look(@Nullable PersonEntity who, @Nullable Entity at) {
		if (who != null) game(() -> who.look(at));
	}

	/** What his face shows when he does not speak. */
	protected final void mood(PersonEntity who, PersonEntity.Mood mood) {
		game(() -> who.mood(mood));
	}

	/** Something goes from one hand to another: both reach for the same place between them. */
	protected final void give(PersonEntity from, PersonEntity to, ItemStack what) {
		game(() -> {
			Vec3 a = from.position(), b = to.position(), mid = a.add(b).scale(0.5).add(0, 1.2, 0);
			from.hold(what);
			from.aim(mid);
			to.aim(mid);
			from.face(b);
			to.face(a);
			from.stay(PersonEntity.Gesture.GIVE);
		});
		pause(0.9);
		game(() -> to.stay(PersonEntity.Gesture.TAKE));
		pause(0.7);
		game(() -> {
			from.hold(ItemStack.EMPTY);
			to.hold(what);
		});
		pause(0.35);
		game(() -> {
			from.stay(PersonEntity.Gesture.NONE);
			to.stay(PersonEntity.Gesture.HOLD_UP);
			from.noAim();
			to.noAim();
		});
	}

	protected final void look(@Nullable PersonEntity who, Vec3 at) {
		if (who != null) game(() -> who.look(at));
	}

	/** Walks somewhere and waits for him. */
	protected final void go(PersonEntity who, double pace, Vec3... way) {
		game(() -> who.walk(pace, List.of(way)));
		if (skips()) game(who::arrive);
		else {
			Fibre me = mine();
			me.pause(() -> skips(me) || !who.walking());
			if (skips(me)) game(who::arrive);
		}
	}

	/** Walks somewhere while the script goes on. */
	protected final void send(PersonEntity who, double pace, Vec3... way) {
		boolean there = skips();
		game(() -> {
			who.walk(pace, List.of(way));
			if (there) who.arrive();
		});
	}

	protected final WingmanEntity wingman(Who who, Vec3 at, float yaw) {
		return game(() -> {
			WingmanEntity w = new WingmanEntity(B2Registry.WINGMAN, level);
			w.sign(who);
			w.paint(JetEntity.NORTH);
			w.setFlagsOnGround();
			w.place(at.x, at.y, at.z, yaw);
			w.renew();
			w.auto().floor(at.y);
			add(w);
			return w;
		});
	}

	protected final HeavyEntity heavy(EntityType<HeavyEntity> type, Vec3 at, Vec3 speed) {
		return game(() -> {
			HeavyEntity h = type.create(level, EntitySpawnReason.EVENT);
			h.auto().put(at, speed);
			add(h);
			return h;
		});
	}

	protected final <E extends Entity> E add(E e) {
		return game(() -> {
			cast.removeIf(Entity::isRemoved);
			cast.add(e);
			level.addFreshEntity(e);
			keep(e);
			return e;
		});
	}

	protected final void remove(@Nullable Entity e) {
		if (e != null) game(() -> {
			e.discard();
			cast.remove(e);
		});
	}

	/** Nobody is left on stage but the players. */
	protected final void empty() {
		game(() -> {
			cast.forEach(Entity::discard);
			cast.clear();
		});
	}

	protected final <P extends B2Entity & Puppet> void fly(P who, double eager, double pace, Vec3... way) {
		game(() -> who.auto().fly(eager, List.of(way), pace));
	}
}
