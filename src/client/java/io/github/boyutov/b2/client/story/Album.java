package io.github.boyutov.b2.client.story;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.audio.Audio;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** The photo of the last evening: it is a real picture of the scene, with the player in it, and it turns up again later. */
public final class Album {
	/** Width and height of the picture, pixels. */
	public static final int WIDE = 960, HIGH = 600;
	private static final Identifier PHOTO = B2Mod.id("photo"), OTHER = B2Mod.id("textures/story/photo.png");
	private static boolean wanted, ready, asked;
	private static String shown = "";
	private static long since;

	private Album() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("b2_photo.png");
	}

	static void cue(String what) {
		switch (what) {
			case "take" -> wanted = true;
			case "flash" -> Audio.ui("shutter", 0.9F, 1);
			default -> {
				shown = what;
				since = Stage.now();
			}
		}
	}

	static void clear() {
		shown = "";
		wanted = false;
	}

	/** How it is shown: nothing, "new" or "burnt". */
	public static String shown() {
		return shown;
	}

	/** Ticks since it came into the picture. */
	public static float age(float partial) {
		return Stage.now() - since + partial;
	}

	/** When the picture is finished and nothing lies on top of it. */
	public static void drawn() {
		if (!wanted) return;
		wanted = false;
		try {
			Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget(), Album::keep);
		} catch (RuntimeException e) {
			B2Mod.LOG.warn("The photo could not be taken", e);
		}
	}

	private static void keep(NativeImage all) {
		try (all) {
			// the middle of it, in the shape of a photo
			int w = all.getWidth(), h = all.getHeight();
			double wide = Math.min(w, h * 0.79 * WIDE / HIGH), high = wide * HIGH / WIDE, left = (w - wide) / 2, top = (h - high) / 2;
			NativeImage small = new NativeImage(WIDE, HIGH, false);
			for (int y = 0; y < HIGH; y++) for (int x = 0; x < WIDE; x++) small.setPixel(x, y, bright(all.getPixel(Mth.clamp((int) (left + (x + 0.5) * wide / WIDE), 0, w - 1), Mth.clamp((int) (top + (y + 0.5) * high / HIGH), 0, h - 1))));
			small.writeToFile(file());
			use(small);
		} catch (IOException | RuntimeException e) {
			B2Mod.LOG.warn("The photo could not be kept", e);
		}
	}

	/** What a flash does to the colours. */
	private static int bright(int colour) {
		int out = 0xFF000000;
		for (int i = 0; i < 24; i += 8) out |= (int) Math.round(255 * (1 - Math.exp(-2.3 * (colour >> i & 255) / 255.0)) / (1 - Math.exp(-2.3))) << i;
		return out;
	}

	private static void use(NativeImage image) {
		Minecraft.getInstance().getTextureManager().register(PHOTO, new DynamicTexture(() -> "b2 photo", image));
		ready = true;
	}

	/** The picture itself: the one that was taken, also on an earlier day, or one that comes with the mod. */
	public static Identifier picture() {
		if (!ready && !asked) {
			asked = true;
			load();
		}
		return ready ? PHOTO : OTHER;
	}

	private static void load() {
		@Nullable Path file = file();
		if (!Files.isRegularFile(file)) return;
		try (InputStream in = Files.newInputStream(file)) {
			NativeImage image = NativeImage.read(in);
			if (image.getWidth() == WIDE && image.getHeight() == HIGH) use(image);
			else image.close();
		} catch (IOException | RuntimeException e) {
			B2Mod.LOG.warn("The photo cannot be read", e);
		}
	}
}
