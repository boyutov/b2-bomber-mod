package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.story.Episodes;
import io.github.boyutov.b2.story.StoryState;
import io.github.boyutov.b2.story.land.StraitGenerator;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.FileUtil;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.jspecify.annotations.Nullable;

/** Makes and finds the worlds in which the story is played. */
public final class StoryWorld {
	/** Every folder of such a world begins like this. */
	public static final String FOLDER = "Strike Wing";
	/** The world without a story has one of its own, so that nothing can happen to what has been played. */
	private static final String FREE = "Free Flight";

	private StoryWorld() {
	}

	/** What has been played so far. @param place where it goes on, "episode/mark" @param places all parts that the players have come to */
	public record Saved(String folder, String place, Set<String> places) {
		private static final String FIRST = Episodes.PARTS.getFirst();

		public String episode() {
			return place.substring(0, place.indexOf('/'));
		}
	}

	/** The story of the world that is running on this computer, or null. */
	public static @Nullable Saved running() {
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		StoryState state = server == null || !Stage.here() ? null : server.overworld().getAttached(B2Registry.STORY);
		return state == null ? null : new Saved("", state.place(), state.places());
	}

	/** The folder of the world that has been played last, of those whose names begin like this. */
	private static @Nullable Path newest(String name) {
		Path best = null;
		try (DirectoryStream<Path> all = Files.newDirectoryStream(Minecraft.getInstance().getLevelSource().getBaseDir(), name + "*")) {
			for (Path p : all) if (Files.exists(p.resolve("level.dat")) && (best == null || Files.getLastModifiedTime(p.resolve("level.dat")).compareTo(Files.getLastModifiedTime(best.resolve("level.dat"))) > 0)) best = p;
		} catch (IOException e) {
			return null;
		}
		return best;
	}

	/** The world of the story with everything that has been decided there, or null when there is none yet. */
	public static @Nullable Saved saved() {
		Path best = newest(FOLDER);
		if (best == null) return null;
		String folder = best.getFileName().toString();
		try {
			CompoundTag story = NbtIo.readCompressed(best.resolve("data/fabric_attachments.dat"), NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data").getCompoundOrEmpty("fabric:attachments").getCompoundOrEmpty("b2:story");
			String episode = story.getStringOr("episode", "");
			return episode.isEmpty() ? new Saved(folder, Saved.FIRST, Set.of()) : new Saved(folder, episode + "/" + story.getStringOr("mark", ""), Set.copyOf(story.getCompoundOrEmpty("marks").keySet()));
		} catch (IOException e) {
			return new Saved(folder, Saved.FIRST, Set.of());
		}
	}

	/** Enters the world of the story, and makes it when it is not there yet. */
	public static void play(Screen from) {
		Saved saved = saved();
		// other mods make files with the name of the world, and not every computer can write every letter there
		if (saved == null) create(from, FOLDER);
		else Minecraft.getInstance().createWorldOpenFlows().openWorld(saved.folder, () -> Minecraft.getInstance().setScreen(from));
	}

	/** Enters the world in which one only flies. */
	public static void free(Screen from) {
		Path there = newest(FREE);
		if (there == null) create(from, FREE);
		else Minecraft.getInstance().createWorldOpenFlows().openWorld(there.getFileName().toString(), () -> Minecraft.getInstance().setScreen(from));
	}

	/** A new world, and the game enters it at once. @param from what is shown when that fails */
	public static void create(Screen from, String title) {
		Minecraft game = Minecraft.getInstance();
		String folder;
		try {
			folder = FileUtil.findAvailableName(game.getLevelSource().getBaseDir(), title, "");
		} catch (IOException e) {
			B2Mod.LOG.error("There is no room for the world of the story", e);
			return;
		}
		GameRules rules = new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures());
		// the story decides about time and weather, and nothing else lives here
		rules.set(GameRules.ADVANCE_TIME, false, null);
		rules.set(GameRules.ADVANCE_WEATHER, false, null);
		rules.set(GameRules.SPAWN_MOBS, false, null);
		rules.set(GameRules.SPAWN_WANDERING_TRADERS, false, null);
		rules.set(GameRules.SPAWN_PATROLS, false, null);
		rules.set(GameRules.SPAWN_PHANTOMS, false, null);
		rules.set(GameRules.MOB_GRIEFING, false, null);
		// what burns goes on burning, and nothing else catches fire
		rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, null);
		rules.set(GameRules.KEEP_INVENTORY, true, null);
		rules.set(GameRules.IMMEDIATE_RESPAWN, true, null);
		rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, null);
		rules.set(GameRules.SHOW_DEATH_MESSAGES, false, null);
		rules.set(GameRules.LOCATOR_BAR, false, null);
		rules.set(GameRules.RESPAWN_RADIUS, 0, null);
		rules.set(GameRules.RANDOM_TICK_SPEED, 0, null);
		rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, null);
		LevelSettings settings = new LevelSettings(title, GameType.ADVENTURE, false, Difficulty.PEACEFUL, false, rules, WorldDataConfiguration.DEFAULT);
		game.createWorldOpenFlows().createFreshLevel(folder, settings, new WorldOptions(0, false, false), StraitGenerator::dimensions, from);
	}
}
