package io.github.boyutov.b2.story;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.net.CuePayload;
import io.github.boyutov.b2.net.ReplyPayload;
import io.github.boyutov.b2.story.land.Mender;
import io.github.boyutov.b2.story.land.Skala;
import io.github.boyutov.b2.story.land.StraitGenerator;
import io.github.boyutov.b2.world.Land;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The story of a world: which episode runs, who takes part, and what has been decided so far. */
public final class Story {
	/** What the title screen wants from the world that it opens: null to go on, {@link #NEW} to begin again, or an episode and a place in it, "peace/school", perhaps with {@link Choices}. */
	public static volatile @Nullable String wish;
	public static final String NEW = "new";
	private static @Nullable Story now;

	final ServerLevel level;
	private final StoryState state;
	private @Nullable Play play;
	/** Goals, marks and pictures that somebody who comes later has to know as well. */
	private final Map<String, CompoundTag> standing = new LinkedHashMap<>();
	/** Ticks until the next try after a failure. */
	private int again;
	/** Chunks with craters of the last time, which are filled up as soon as the land is there. */
	private final Set<Long> torn = new HashSet<>();
	/** Some of them are there and still have to wait. */
	private boolean mending;
	/** What is going to be seen first. */
	private Vec3 opening;
	/** How often it has gone wrong since the last mark. */
	private int tries;
	/** The curtain is closed. */
	private boolean dark = true;
	/** Since when, milliseconds. */
	private long shut = Util.getMillis();

	private Story(ServerLevel level) {
		this.level = level;
		StoryState saved = level.getAttached(B2Registry.STORY);
		String w = wish;
		wish = null;
		state = saved == null || NEW.equals(w) ? new StoryState() : saved.copy();
		if (w != null && !w.equals(NEW)) {
			String[] parts = Choices.bare(w).split("/");
			state.episode = parts[0];
			state.mark = parts.length > 1 ? parts[1] : "";
			choose(w);
		}
		level.setAttached(B2Registry.RUNWAYS, List.of(Skala.RUNWAY));
		tear();
		look();
	}

	/** What has been chosen for a free flight counts from now on, also after a failure. */
	private void choose(String place) {
		Map<String, Integer> chosen = Choices.read(place);
		if (chosen.isEmpty()) return;
		state.facts.putAll(chosen);
		state.marks.put(state.place(), Map.copyOf(state.facts));
	}

	/** Everything that has been torn up is to be put right. */
	void tear() {
		torn.addAll(state.scars);
		state.scars.clear();
	}

	/** Whether craters of the last time may still be seen. */
	boolean torn() {
		return mending;
	}

	/** Where the next part begins. */
	private void look() {
		opening = Episodes.make(this, state.episode.isEmpty() ? Episodes.first() : state.episode).opens(state.mark);
	}

	/** Has the land made that is going to be seen first, while nobody can see anything yet. */
	private void ahead() {
		if (level.getGameTime() % 20 == 0) Land.prepare(level, opening.x, opening.z, 5);
	}

	public static void init() {
		PayloadTypeRegistry.playS2C().register(CuePayload.TYPE, CuePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ReplyPayload.TYPE, ReplyPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ReplyPayload.TYPE, (payload, context) -> {
			Story story = now;
			if (story != null && story.play != null && context.player().level() == story.level) story.play.reply(context.player(), payload);
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> now = StraitGenerator.of(server.overworld()) ? new Story(server.overworld()) : null);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (now != null) now.close();
			now = null;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (now != null) now.tick();
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (now != null) now.join(handler.getPlayer());
		});
		// a connection ends on a thread of its own
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> {
			if (now != null && now.play != null) now.play.left(handler.getPlayer());
		}));
		// nobody sees the screen of the dead: the story goes back a little instead
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player) || now == null || player.level() != now.level) return true;
			player.setHealth(player.getMaxHealth());
			if (now.play != null) now.play.fell(player);
			return false;
		});
	}

	/** The story of this world, or null when it is an ordinary one. */
	public static @Nullable Story of(Level level) {
		return now != null && now.level == level ? now : null;
	}

	/** Where somebody comes into this world: to the others, or to the place where the story goes on; null in an ordinary world. */
	public static @Nullable Vec3 entrance(ServerLevel level) {
		if (now == null || now.level != level) return null;
		return level.players().isEmpty() ? now.opening : level.players().getFirst().position();
	}

	/** Whether that is high in the air. */
	public static boolean aloft(ServerLevel level) {
		Vec3 at = entrance(level);
		return at != null && at.y > 160;
	}

	/** Nobody can see anything yet, and nothing in the air may move. */
	public static boolean held(Level level) {
		return now != null && now.level == level && now.play != null && now.play.held();
	}

	/** Everybody watches a scene and has no hand on the stick: nothing may happen to his aircraft meanwhile. */
	public static boolean watching(Level level) {
		return now != null && now.level == level && now.play != null && now.play.watching();
	}

	/** A player has done something that a script may be waiting for. */
	public static void deed(ServerPlayer player, String what) {
		if (now != null && now.play != null && player.level() == now.level) now.play.did(player, what);
	}

	/** The land has changed here, and has to be put right before the next episode. */
	public static void scarred(ServerLevel level, long chunk) {
		if (now == null || now.level != level) return;
		now.state.scars.add(chunk);
		// old and new ones in one place are filled up together
		now.torn.remove(chunk);
	}

	/** Something has gone up in the air. */
	public static void blast(ServerLevel level, Vec3 at) {
		if (now != null && now.level == level && now.play != null) now.play.blasts().add(at);
	}

	StoryState state() {
		return state;
	}

	// ---- what the players are told ---------------------------------------------------------------------------------------------

	void cue(String kind, CompoundTag data) {
		if (kind.equals("black") || kind.equals("dark") || kind.equals("failed")) {
			if (!dark) shut = Util.getMillis();
			dark = true;
		} else if (kind.equals("light")) {
			if (dark) B2Mod.LOG.info("The curtain over {} opens after {} s", state.place(), String.format(Locale.ROOT, "%.1f", (Util.getMillis() - shut) / 1000.0));
			dark = false;
		}
		CuePayload payload = new CuePayload(kind, data);
		for (ServerPlayer p : level.players()) ServerPlayNetworking.send(p, payload);
	}

	/** The same, but it stays until something else of its kind comes, also for players who come later. @param data null to take it away */
	void stand(String kind, @Nullable CompoundTag data) {
		if (data == null) {
			if (standing.remove(kind) == null) return;
			data = new CompoundTag();
		} else standing.put(kind, data);
		cue(kind, data);
	}

	// ---- the course of the story --------------------------------------------------------------------------------------------------

	private void join(ServerPlayer player) {
		standing.forEach((kind, data) -> ServerPlayNetworking.send(player, new CuePayload(kind, data)));
		if (play != null) play.joined(player);
		// the others can see already: for him the curtain opens as soon as his land is there
		if (!dark) ServerPlayNetworking.send(player, new CuePayload("arrive", new CompoundTag()));
	}

	private void tick() {
		mending = !torn.isEmpty() && Mender.mend(level, torn, dark ? 8 : 1);
		if (level.players().isEmpty()) {
			ahead();
			return;
		}
		state.played++;
		if (again > 0) {
			ahead();
			if (--again == 0) begin(state.episode, state.mark);
			return;
		}
		if (play == null) {
			if (!state.mark.isEmpty()) sign("part", state.mark);
			begin(state.episode.isEmpty() ? Episodes.first() : state.episode, state.mark);
			return;
		}
		try {
			play.tick();
		} catch (Throwable e) {
			B2Mod.LOG.error("The story has stumbled in {}/{}", state.episode, state.mark, e);
			stop();
			again = 60;
			return;
		}
		if (play != null && play.over()) {
			String next = play.next();
			if (!state.done.contains(play.id)) state.done.add(play.id);
			stop();
			begin(next, "");
		}
	}

	private void begin(String episode, String mark) {
		stop();
		if (!episode.equals(state.episode) || !mark.equals(state.mark)) tries = 0;
		state.episode = episode;
		state.mark = mark;
		save();
		play = Episodes.make(this, episode);
		play.start(mark);
	}

	/** The script has come to a place from which it can go on later. @param back the players have come back to it, and nothing that they decided afterwards has happened */
	void reached(String mark, boolean back) {
		Map<String, Integer> then = back ? state.marks.get(state.episode + "/" + mark) : null;
		if (then != null) {
			state.facts.clear();
			state.facts.putAll(then);
		} else state.marks.put(state.episode + "/" + mark, Map.copyOf(state.facts));
		if (!back) tries = 0;
		point(mark);
	}

	/** Whoever comes back later begins there. */
	public void point(String mark) {
		state.mark = mark;
		save();
	}

	void save() {
		StoryState copy = state.copy();
		copy.scars.addAll(torn);
		level.setAttached(B2Registry.STORY, copy);
	}

	/** Back to the last mark. @param why shown on the black screen */
	void fail(String why) {
		if (again > 0 || play == null) return;
		if (!why.equals("wish")) tries++;
		curtain("failed", why);
		look();
	}

	private void curtain(String kind, String why) {
		play.halt();
		sign(kind, why);
		again = 84;
	}

	/** The picture goes dark, and says what comes next. */
	private void sign(String kind, String why) {
		CompoundTag t = new CompoundTag();
		t.putString("kind", kind);
		t.putString("why", why);
		cue("failed", t);
	}

	/** On with another part of the story, if the players have been there before. */
	void go(String place) {
		String bare = Choices.bare(place);
		String[] p = bare.split("/");
		if (again > 0 || play == null || p.length != 2 || !state.marks.containsKey(bare)) return;
		curtain("part", p[1]);
		state.episode = p[0];
		state.mark = p[1];
		choose(place);
		tries = 0;
		look();
	}

	boolean failing() {
		return again > 0;
	}

	int tries() {
		return tries;
	}

	private void stop() {
		if (play != null) play.stop();
		play = null;
		for (String kind : List.copyOf(standing.keySet())) stand(kind, null);
	}

	private void close() {
		if (play != null) play.stop();
		play = null;
		save();
	}
}
