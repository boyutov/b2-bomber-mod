package io.github.boyutov.b2.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.world.Watch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;

/** What the player has chosen. The file is config/strike-wing.json. */
public final class Settings {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("strike-wing.json");
	private static Settings now = new Settings();

	/** From how far away aircraft and rockets are seen, blocks. */
	public int distance = Watch.USUAL;
	/** Scenes of the story get a lens and the colours of a film. */
	public boolean film = true;
	/** What the war does to people can be seen. */
	public boolean blood = true;

	public static Settings get() {
		return now;
	}

	static void load() {
		if (!Files.isRegularFile(FILE)) return;
		try {
			Settings read = GSON.fromJson(Files.readString(FILE), Settings.class);
			if (read != null) now = read;
		} catch (IOException | JsonParseException e) {
			B2Mod.LOG.warn("The settings cannot be read, the usual ones are taken", e);
		}
		now.distance = Mth.clamp(now.distance, Watch.LEAST, Watch.MOST);
	}

	static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(now));
		} catch (IOException e) {
			B2Mod.LOG.warn("The settings cannot be saved", e);
		}
	}
}
