package io.github.boyutov.b2.client.hud;

import com.mojang.blaze3d.platform.TextureUtil;
import io.github.boyutov.b2.B2Mod;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.io.InputStream;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.util.Mth;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FreeType;

/** Thin letters, painted at exactly the size in which they appear; the game's own way would blur or break the fine strokes. */
final class Type {
	/** A letter, its shadow and the way to the next one, pixels. Those without a picture, like the space, have no places. */
	record Letter(Sheet.Spot ink, Sheet.Spot shade, float step) {
	}

	private static final int FLAGS = FreeType.FT_LOAD_RENDER | FreeType.FT_LOAD_FORCE_AUTOHINT | 1 << 16;
	/** From this height on the strokes are taken from an even finer cut, pixels. */
	private static final int LARGE = 26;
	private static final Type SMALL = new Type("font/exo2_light.ttf"), BIG = new Type("font/exo2_fine.ttf");

	private final String file;
	private final Int2ObjectOpenHashMap<Letter> letters = new Int2ObjectOpenHashMap<>();
	/** Codes that this type has. */
	private final IntOpenHashSet known = new IntOpenHashSet();
	private FT_Face face;
	private boolean failed;

	private Type(String file) {
		this.file = file;
	}

	static Type of(int size) {
		return size < LARGE ? SMALL : BIG;
	}

	/** The sheet was wiped: everything has to be painted again. */
	static void forget() {
		SMALL.letters.clear();
		BIG.letters.clear();
	}

	private boolean ready() {
		if (face != null || failed) return !failed;
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(B2Mod.id(file)); MemoryStack stack = MemoryStack.stackPush()) {
			// the library reads from this memory for as long as the game runs
			ByteBuffer bytes = TextureUtil.readResource(in);
			synchronized (FreeTypeUtil.LIBRARY_LOCK) {
				PointerBuffer at = stack.mallocPointer(1);
				FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), bytes, 0, at), "opening " + file);
				face = FT_Face.create(at.get());
			}
		} catch (Exception | LinkageError e) {
			B2Mod.LOG.error("The letters {} are not there, the instruments use those of the game", file, e);
			failed = true;
		}
		return !failed;
	}

	/** @return whether every letter of a text can be painted */
	boolean knows(String text) {
		if (!ready()) return false;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (known.contains(c)) continue;
			if (FreeType.FT_Get_Char_Index(face, c) == 0) return false;
			known.add(c);
		}
		return true;
	}

	/** @param size height of the type, pixels, @return null when the sheet is full */
	Letter letter(Sheet sheet, int code, int size) {
		int key = size << 21 | code;
		Letter before = letters.get(key);
		if (before != null) return before;
		FreeType.FT_Set_Pixel_Sizes(face, 0, size);
		if (FreeType.FT_Load_Char(face, code, FLAGS) != 0) return new Letter(null, null, size * 0.3F);
		FT_GlyphSlot slot = face.glyph();
		FT_Bitmap bitmap = slot.bitmap();
		int w = bitmap.width(), h = bitmap.rows(), pitch = bitmap.pitch();
		float step = slot.linearHoriAdvance() / 65536F;
		Letter letter;
		if (w == 0 || h == 0) letter = new Letter(null, null, step);
		else {
			ByteBuffer pixels = bitmap.buffer(h * pitch);
			float[] cover = new float[(w + 2) * (h + 2)];
			// thin strokes lose a little against a bright sky
			for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) cover[(j + 1) * (w + 2) + i + 1] = (float) Math.pow((pixels.get(j * pitch + i) & 255) / 255.0, 0.85);
			float blur = Draw.blur(size);
			int margin = Mth.ceil(blur * 2.6F), left = slot.bitmap_left() - 1, top = -slot.bitmap_top() - 1;
			Sheet.Spot ink = sheet.put(cover, w + 2, h + 2, left, top), shade = sheet.put(Pen.soften(cover, w + 2, h + 2, blur, margin, Draw.DEPTH), w + 2 + margin * 2, h + 2 + margin * 2, left - margin, top - margin);
			if (ink == null || shade == null) return null;
			letter = new Letter(ink, shade, step);
		}
		letters.put(key, letter);
		return letter;
	}

	/** The step of a letter that may not have been painted yet. */
	float step(Sheet sheet, int code, int size) {
		Letter letter = letter(sheet, code, size);
		return letter == null ? 0 : letter.step;
	}
}
