package io.github.boyutov.b2.story;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.net.CuePayload;
import io.github.boyutov.b2.net.ReplyPayload;
import io.github.boyutov.b2.story.land.Skala;
import io.github.boyutov.b2.story.land.StraitGenerator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The story of a world: which episode runs, who takes part, and what has been decided so far. */
public final class Story {
	/** What the title screen wants from the world that it opens: null to go on, {@link #NEW} to begin again, or an episode and a place in it, "peace/school". */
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
	/** How often it has gone wrong since the last mark. */
	private int tries;
	/** The curtain is closed. */
	private boolean dark = true;

	private Story(ServerLevel level) {
		this.level = level;
		StoryState saved = level.getAttached(B2Registry.STORY);
		String w = wish;
		wish = null;
		state = saved == null || NEW.equals(w) ? new StoryState() : saved.copy();
		if (w != null && !w.equals(NEW)) {
			String[] parts = w.split("/");
			state.episode = parts[0];
			state.mark = parts.length > 1 ? parts[1] : "";
		}
		level.setAttached(B2Registry.RUNWAYS, List.of(Skala.RUNWAY));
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
		if (now != null && now.level == level) now.state.scars.add(chunk);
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
		if (kind.equals("black") || kind.equals("dark") || kind.equals("failed")) dark = true;
		else if (kind.equals("light")) dark = false;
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
		if (level.players().isEmpty()) return;
		state.played++;
		if (again > 0) {
			if (--again == 0) begin(state.episode, state.mark);
			return;
		}
		if (play == null) {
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
		level.setAttached(B2Registry.STORY, state.copy());
	}

	/** Back to the last mark. @param why shown on the black screen */
	void fail(String why) {
		if (again > 0 || play == null) return;
		if (!why.equals("wish")) tries++;
		curtain("failed", why);
	}

	private void curtain(String kind, String why) {
		play.halt();
		CompoundTag t = new CompoundTag();
		t.putString("kind", kind);
		t.putString("why", why);
		cue("failed", t);
		again = 84;
	}

	/** On with another part of the story, if the players have been there before. */
	void go(String place) {
		String[] p = place.split("/");
		if (again > 0 || play == null || p.length != 2 || !state.marks.containsKey(place)) return;
		curtain("part", p[1]);
		state.episode = p[0];
		state.mark = p[1];
		tries = 0;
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
