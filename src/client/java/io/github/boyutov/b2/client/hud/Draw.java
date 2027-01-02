package io.github.boyutov.b2.client.hud;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What the instruments are drawn with: thin lines, symbols and letters with a soft shadow. Places are real pixels of the window, whatever size the player
 * has chosen for the menus; sizes and widths are given for a window with 1080 lines and grow with it.
 */
final class Draw {
	static final int WHITE = 0xFFF6FFFA, DIM = 0xD2EEFFF7, FAINT = 0x68EEFFF7, GREEN = 0xFF9CFFC8, AMBER = 0xFFFFC860, RED = 0xFFFF5A46, BLUE = 0xFF86D8FF;
	/** How dark the shadow under thin things is, 0..1, and how full its middle. */
	private static final float SHADE = 0.6F;
	static final float DEPTH = 2;

	/** Vertical field of view of the last frame, degrees; reported by the game renderer. */
	static float fov = 70;
	/** Size of the window, pixels, and of everything in it: 1 with 1080 lines. */
	static int w, h;
	static float s = 1;

	private static GuiGraphics graphics;
	private static Batch batch;
	private static Sheet sheet;
	private static Sheet.Spot solid;
	private static final Long2ObjectOpenHashMap<Stamp> STAMPS = new Long2ObjectOpenHashMap<>();
	private static int quads = 512;
	/** Circles with a larger radius are not painted once and kept, pixels. */
	private static final float LARGE = 60;
	/** Everything is turned around this point by an angle of which the sine and the cosine are known. */
	private static float aroundX, aroundY, turnSin, turnCos = 1;
	/** How bright everything is that follows, 0 to 1, and how far it has slipped to the side: instruments that are disturbed. */
	private static float bright = 1, slipX, slipY;

	/** Something painted, and its shadow. */
	private record Stamp(Sheet.Spot ink, Sheet.Spot shade) {
	}

	private Draw() {
	}

	// ---- beginning and end -----------------------------------------------------------------------------------------------

	static void begin(GuiGraphics g) {
		Window window = Minecraft.getInstance().getWindow();
		graphics = g;
		w = window.getWidth();
		h = window.getHeight();
		float size = Math.round(Mth.clamp(Math.min(h / 1080F, w / 1500F), 0.6F, 4) * 50) / 50F;
		if (sheet == null || sheet.full || size != s) {
			int width = size > 2.6F ? 4096 : size > 1.3F ? 2048 : 1024;
			if (sheet != null && sheet.width == width) sheet.wipe();
			else {
				if (sheet != null) sheet.close();
				sheet = new Sheet("b2 instruments", width, Math.min(width * 2, 4096));
			}
			s = size;
			STAMPS.clear();
			Type.forget();
			float[] full = new float[16];
			Arrays.fill(full, 1);
			solid = sheet.put(full, 4, 4, 0, 0);
		}
		batch = new Batch(sheet);
	}

	static void end() {
		flush();
		batch = null;
		turn(0, 0, 0);
		disturb(1, 0, 0);
	}

	/** Pixels for one unit of a window with 1080 lines. */
	static float scale() {
		return s;
	}

	/** Turns all that follows around a point, until it is called again. */
	static void turn(float x, float y, float degrees) {
		aroundX = x;
		aroundY = y;
		turnSin = Mth.sin(degrees * Mth.DEG_TO_RAD);
		turnCos = degrees == 0 ? 1 : Mth.cos(degrees * Mth.DEG_TO_RAD);
	}

	/** Everything that follows is less bright and out of its place, until this is called again. */
	static void disturb(float light, float x, float y) {
		bright = light;
		slipX = x;
		slipY = y;
	}

	/** Hands over what has been drawn so far, so that something else can come on top of it. */
	private static void flush() {
		if (batch.n == 0) return;
		sheet.send();
		quads = Math.max(quads, batch.n / 4);
		graphics.guiRenderState.submitGuiElement(batch);
		batch = new Batch(sheet);
	}

	/** Many small pictures from the same sheet, drawn in one go. */
	private static final class Batch implements GuiElementRenderState {
		private final Matrix3x2f pose;
		private final TextureSetup setup;
		private final float wide, high, scale;
		/** x, y, u and v of every corner, and its colour. */
		private float[] at = new float[quads * 16];
		private int[] tint = new int[quads * 4];
		private int n;
		private float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;

		Batch(Sheet from) {
			scale = Minecraft.getInstance().getWindow().getGuiScale();
			pose = new Matrix3x2f(graphics.pose()).scale(1 / scale);
			AbstractTexture texture = from;
			setup = TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler());
			wide = from.width;
			high = from.height;
		}

		void corner(float x, float y, float u, float v, int colour) {
			if (n == tint.length) {
				at = Arrays.copyOf(at, at.length * 2);
				tint = Arrays.copyOf(tint, tint.length * 2);
			}
			if (turnSin != 0) {
				float a = x - aroundX, b = y - aroundY;
				x = aroundX + a * turnCos - b * turnSin;
				y = aroundY + a * turnSin + b * turnCos;
			}
			if (bright < 1) {
				colour = alpha(colour, bright);
				x += slipX;
				y += slipY;
			}
			at[n * 4] = x;
			at[n * 4 + 1] = y;
			at[n * 4 + 2] = u / wide;
			at[n * 4 + 3] = v / high;
			tint[n++] = colour;
			x0 = Math.min(x0, x);
			y0 = Math.min(y0, y);
			x1 = Math.max(x1, x);
			y1 = Math.max(y1, y);
		}

		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < n; i++) out.addVertexWith2DPose(pose, at[i * 4], at[i * 4 + 1]).setUv(at[i * 4 + 2], at[i * 4 + 3]).setColor(tint[i]);
		}

		@Override
		public RenderPipeline pipeline() {
			return RenderPipelines.GUI_TEXTURED;
		}

		@Override
		public TextureSetup textureSetup() {
			return setup;
		}

		@Override
		public ScreenRectangle scissorArea() {
			return null;
		}

		@Override
		public ScreenRectangle bounds() {
			int left = Mth.floor(x0 / scale), top = Mth.floor(y0 / scale);
			return new ScreenRectangle(left, top, Math.max(1, Mth.ceil(x1 / scale) - left), Math.max(1, Mth.ceil(y1 / scale) - top));
		}
	}

	private static void spot(Sheet.Spot p, float x, float y, int colour) {
		if (p == null || colour >>> 24 == 0) return;
		x += p.left();
		y += p.top();
		batch.corner(x, y, p.x(), p.y(), colour);
		batch.corner(x, y + p.h(), p.x(), p.y() + p.h(), colour);
		batch.corner(x + p.w(), y + p.h(), p.x() + p.w(), p.y() + p.h(), colour);
		batch.corner(x + p.w(), y, p.x() + p.w(), p.y(), colour);
	}

	/** The colour of the shadow under something. Dark ink on paper has none. */
	private static int dark(int colour) {
		return (colour >> 16 & 255) + (colour >> 8 & 255) + (colour & 255) < 330 ? 0 : (int) (Math.min(255, (colour >>> 24) * 1.3F) * SHADE) << 24;
	}

	// ---- where things are ------------------------------------------------------------------------------------------------

	/** Position of a point of the world in the window, or null when it is behind the camera. */
	static float[] project(Vec3 point) {
		return direction(point.subtract(Minecraft.getInstance().gameRenderer.getMainCamera().position()));
	}

	/** The same for something infinitely far away. */
	static float[] direction(Vec3 d) {
		Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		Vector3f v = new Quaternionf(camera.rotation()).conjugate().transform(d.toVector3f());
		if (v.z > -0.02F * v.length()) return null;
		float k = h / 2F / (float) Math.tan(fov * Mth.DEG_TO_RAD / 2) / -v.z;
		return new float[] {w / 2F + v.x * k, h / 2F - v.y * k};
	}

	/** @return whether a place is in the window and not too near to its edge */
	static boolean visible(float[] p, float margin) {
		float m = margin * s;
		return p != null && p[0] > m && p[0] < w - m && p[1] > m && p[1] < h - m;
	}

	// ---- lines and areas -------------------------------------------------------------------------------------------------

	static void rect(float x, float y, float width, float height, int colour) {
		shaded(x, y, width, height, colour, colour, colour, colour);
	}

	/** An area that changes from corner to corner: left and right above, left and right below. */
	static void shaded(float x, float y, float width, float height, int a, int b, int c, int d) {
		float u = solid.x() + 2, v = solid.y() + 2;
		batch.corner(x, y, u, v, a);
		batch.corner(x, y + height, u, v, c);
		batch.corner(x + width, y + height, u, v, d);
		batch.corner(x + width, y, u, v, b);
	}

	/** A part of a disc around a point; degrees, 0 is up, clockwise. The colour changes from one side to the other. */
	static void sector(float cx, float cy, float r, float from, float to, int first, int last) {
		int n = Math.max(1, Mth.ceil(Math.abs(to - from) / 6));
		float u = solid.x() + 2, v = solid.y() + 2;
		for (int i = 0; i < n; i++) {
			float a = i / (float) n, b = (i + 1) / (float) n, p = (from + (to - from) * a) * Mth.DEG_TO_RAD, q = (from + (to - from) * b) * Mth.DEG_TO_RAD;
			int c = between(first, last, a), d = between(first, last, b);
			// against the clock: the back of a face is not drawn
			batch.corner(cx, cy, u, v, d);
			batch.corner(cx + Mth.sin(q) * r, cy - Mth.cos(q) * r, u, v, d);
			batch.corner(cx + Mth.sin(p) * r, cy - Mth.cos(p) * r, u, v, c);
			batch.corner(cx, cy, u, v, c);
		}
	}

	/** The part of a disc that lies under a line. @param low how far the line is below the middle, pixels, @param turn of the whole, degrees */
	static void segment(float cx, float cy, float r, float low, float turn, int colour) {
		if (low >= r) return;
		double from = low <= -r ? -Math.PI / 2 : Math.asin(low / r), to = Math.PI - from;
		float u = solid.x() + 2, v = solid.y() + 2, sin = Mth.sin(turn * Mth.DEG_TO_RAD), cos = Mth.cos(turn * Mth.DEG_TO_RAD), middle = Math.max(low, -r);
		int n = 24;
		for (int i = 0; i < n; i++) {
			double p = from + (to - from) * i / n, q = from + (to - from) * (i + 1) / n;
			float[] c = {0, middle, r * (float) Math.cos(p), r * (float) Math.sin(p), r * (float) Math.cos(q), r * (float) Math.sin(q), 0, middle};
			for (int j = 0; j < 8; j += 2) batch.corner(cx + c[j] * cos - c[j + 1] * sin, cy + c[j] * sin + c[j + 1] * cos, u, v, colour);
		}
	}

	private static int between(int a, int b, float k) {
		int out = 0;
		for (int i = 0; i < 32; i += 8) out |= Math.round(Mth.lerp(k, a >>> i & 255, b >>> i & 255)) << i;
		return out;
	}

	static void line(float x0, float y0, float x1, float y1, int colour) {
		line(x0, y0, x1, y1, 1.4F, colour);
	}

	/** A thin line in any direction. @param width as in a window with 1080 lines */
	static void line(float x0, float y0, float x1, float y1, float width, int colour) {
		float dx = x1 - x0, dy = y1 - y0, l = Mth.sqrt(dx * dx + dy * dy), t = Math.max(1, Math.round(width * s * 5) / 5F);
		if (l < 0.5F || l > 8000 || colour >>> 24 < 4) return;
		Stamp p = stamp(1L << 40 | Math.round(t * 5), 0, 0, null, t);
		if (p == null) return;
		strip(p.shade, x0, y0, x1, y1, dx / l, dy / l, dark(colour));
		if (Math.abs(dx) > 0.01F && Math.abs(dy) > 0.01F) strip(p.ink, x0, y0, x1, y1, dx / l, dy / l, colour);
		else {
			// upright and level ones lie exactly on the pixels
			int n = Math.max(1, Math.round(t));
			if (dx != 0) rect(Math.round(Math.min(x0, x1)), Math.round(y0 - n / 2F), Math.round(l), n, colour);
			else rect(Math.round(x0 - n / 2F), Math.round(Math.min(y0, y1)), n, Math.round(l), colour);
		}
	}

	private static void strip(Sheet.Spot p, float x0, float y0, float x1, float y1, float dx, float dy, int colour) {
		float k = p.w() / 2F, v = p.y() + p.h() / 2F, nx = -dy * k, ny = dx * k;
		batch.corner(x0 + nx, y0 + ny, p.x(), v, colour);
		batch.corner(x1 + nx, y1 + ny, p.x(), v, colour);
		batch.corner(x1 - nx, y1 - ny, p.x() + p.w(), v, colour);
		batch.corner(x0 - nx, y0 - ny, p.x() + p.w(), v, colour);
	}

	/** Four corners of a square around a point. @param size from side to side, pixels, @param arm share of a side that is drawn from each corner */
	static void corners(float x, float y, float size, float arm, float width, int colour) {
		float half = Math.round(size / 2), l = Math.max(3, half * arm * 2);
		x = Math.round(x);
		y = Math.round(y);
		for (int i = -1; i <= 1; i += 2) {
			for (int j = -1; j <= 1; j += 2) {
				line(x + i * half, y + j * half, x + i * (half - l), y + j * half, width, colour);
				line(x + i * half, y + j * half, x + i * half, y + j * (half - l), width, colour);
			}
		}
	}

	// ---- symbols ---------------------------------------------------------------------------------------------------------

	/** How soft the shadow of something is, pixels. */
	static float blur(float size) {
		return Mth.clamp(size / 13, 1.1F, 3);
	}

	/** Paints something for the first time, or finds it again. @param drawing null for the cross-section of a line */
	private static Stamp stamp(long key, int size, float scale, Consumer<Pen> drawing, float line) {
		Stamp known = STAMPS.get(key);
		if (known != null) return known;
		float blur = 1.3F * Math.max(1, s);
		int margin = Mth.ceil(blur * 2.6F);
		Sheet.Spot ink, shade;
		if (drawing == null) {
			int n = 2 * Mth.ceil(line / 2 + 1), wide = n + margin * 2;
			float[] cover = new float[n * 3], longer = new float[n * (margin * 2 + 3)];
			for (int i = 0; i < n; i++) {
				float k = Mth.clamp(line / 2 + 0.5F - Math.abs(i + 0.5F - n / 2F), 0, 1);
				for (int j = 0; j < 3; j++) cover[j * n + i] = k;
				for (int j = 0; j < margin * 2 + 3; j++) longer[j * n + i] = k;
			}
			ink = sheet.put(cover, n, 3, 0, 0);
			float[] soft = Pen.soften(longer, n, margin * 2 + 3, blur, margin, DEPTH);
			shade = sheet.put(Arrays.copyOfRange(soft, wide * margin * 2, wide * (margin * 2 + 3)), wide, 3, 0, 0);
		} else {
			Pen pen = new Pen(size + 4, scale, line);
			drawing.accept(pen);
			int left = -pen.size / 2;
			ink = sheet.put(pen.cover, pen.size, pen.size, left, left);
			shade = sheet.put(Pen.soften(pen.cover, pen.size, pen.size, blur, margin, DEPTH), pen.size + margin * 2, pen.size + margin * 2, left - margin, left - margin);
		}
		if (ink == null || shade == null) return null;
		Stamp stamp = new Stamp(ink, shade);
		STAMPS.put(key, stamp);
		return stamp;
	}

	static void symbol(Mark mark, float x, float y, float size, float degrees, int colour) {
		symbol(mark, x, y, size, degrees, 1.6F, colour);
	}

	/** @param size width of the whole drawing and @param line that of its lines, both as in a window with 1080 lines */
	static void symbol(Mark mark, float x, float y, float size, float degrees, float line, int colour) {
		draw(painted(mark, size, line), x, y, degrees, 1, colour);
	}

	/** One that grows or shrinks for a moment and is not painted anew for every size. @param zoom how much larger than its size it is drawn */
	static void swelling(Mark mark, float x, float y, float size, float zoom, float line, int colour) {
		draw(painted(mark, size, line), x, y, 0, zoom, colour);
	}

	private static Stamp painted(Mark mark, float size, float line) {
		int n = Math.max(6, Math.round(size * s / 2) * 2);
		float t = Math.max(1, line * s);
		return stamp(2L << 40 | (long) mark.ordinal() << 32 | Math.round(t * 8) << 16 | n, n, n / 64F, mark.drawing, t);
	}

	/** One part of the picture of an aircraft. @param size from the middle to the farthest point, as in a window with 1080 lines */
	static void outline(Outline aircraft, int part, int side, float x, float y, float size, int colour) {
		int r = Math.round(size * s);
		float t = Math.max(1, 1.5F * s);
		draw(stamp(3L << 40 | (long) aircraft.ordinal() << 36 | (long) part << 34 | (long) (side + 1) << 32 | r, r * 2 + 4, 1, aircraft.part(part, side, r), t), Math.round(x), Math.round(y), 0, 1, colour);
	}

	/** A thin circle. @param r pixels, @param line as in a window with 1080 lines */
	static void ring(float x, float y, float r, float line, int colour) {
		if (r > LARGE * Math.max(1, s)) {
			hoop(x, y, r, Math.max(1, line * s), colour);
			return;
		}
		int radius = Math.round(r);
		float t = Math.max(1, line * s);
		draw(stamp(4L << 40 | (long) Math.round(t * 8) << 16 | radius, radius * 2 + 4, 1, p -> p.circle(0, 0, radius), t), Math.round(x), Math.round(y), 0, 1, colour);
	}

	/** A large circle would not fit on the sheet: it is put together from narrow pieces, first its shadow and then the line with soft edges. */
	private static void hoop(float x, float y, float r, float t, int colour) {
		if (colour >>> 24 < 4) return;
		float u = solid.x() + 2, v = solid.y() + 2, blur = 2.6F * Math.max(1, s);
		int n = Mth.clamp(Math.round(r * 0.4F), 48, 180), dark = dark(colour) >>> 25 << 24;
		float[] from = {-t / 2 - blur, 0, -t / 2 - 0.5F, 0.5F - t / 2, t / 2 - 0.5F}, to = {0, t / 2 + blur, 0.5F - t / 2, t / 2 - 0.5F, t / 2 + 0.5F};
		int[] in = {0, dark, colour & 0xFFFFFF, colour, colour}, out = {dark, 0, colour, colour, colour & 0xFFFFFF};
		for (int band = 0; band < 5; band++) {
			float a = r + from[band], b = r + to[band];
			if (b - a < 0.01F) continue;
			float sin = 0, cos = 1;
			for (int i = 1; i <= n; i++) {
				float q = Mth.TWO_PI * i / n, nextSin = Mth.sin(q), nextCos = Mth.cos(q);
				batch.corner(x + sin * b, y - cos * b, u, v, out[band]);
				batch.corner(x + sin * a, y - cos * a, u, v, in[band]);
				batch.corner(x + nextSin * a, y - nextCos * a, u, v, in[band]);
				batch.corner(x + nextSin * b, y - nextCos * b, u, v, out[band]);
				sin = nextSin;
				cos = nextCos;
			}
		}
	}

	private static void draw(Stamp p, float x, float y, float degrees, float zoom, int colour) {
		if (p == null || colour >>> 24 < 4) return;
		if (degrees == 0 && zoom == 1) {
			spot(p.shade, x, y, dark(colour));
			spot(p.ink, x, y, colour);
		} else {
			float cos = Mth.cos(degrees * Mth.DEG_TO_RAD) * zoom, sin = Mth.sin(degrees * Mth.DEG_TO_RAD) * zoom;
			turned(p.shade, x, y, cos, sin, dark(colour));
			turned(p.ink, x, y, cos, sin, colour);
		}
	}

	private static void turned(Sheet.Spot p, float x, float y, float cos, float sin, int colour) {
		for (int i = 0; i < 4; i++) {
			int right = i > 1 ? p.w() : 0, down = i == 1 || i == 2 ? p.h() : 0;
			float a = p.left() + right, b = p.top() + down;
			batch.corner(x + a * cos - b * sin, y + a * sin + b * cos, p.x() + right, p.y() + down, colour);
		}
	}

	/** A soft round spot that makes what lies on it easier to read. */
	static void haze(float x, float y, float r, int colour) {
		int radius = Math.round(r);
		Stamp p = stamp(5L << 40 | radius, radius * 2 + 4, 1, pen -> {
			pen.disc(0, 0, radius);
			pen.fade(k -> 1 - 0.35 * k * k);
		}, 1);
		if (p != null) spot(p.ink, Math.round(x), Math.round(y), colour);
	}

	/** Another picture, turned around its middle. @param size from side to side, pixels */
	static void picture(Sheet texture, float x, float y, float size, float degrees, int colour) {
		flush();
		texture.send();
		batch = new Batch(texture);
		float cos = Mth.cos(degrees * Mth.DEG_TO_RAD) * size / 2, sin = Mth.sin(degrees * Mth.DEG_TO_RAD) * size / 2;
		batch.corner(x - cos + sin, y - sin - cos, 0, 0, colour);
		batch.corner(x - cos - sin, y - sin + cos, 0, texture.height, colour);
		batch.corner(x + cos - sin, y + sin + cos, texture.width, texture.height, colour);
		batch.corner(x + cos + sin, y + sin - cos, texture.width, 0, colour);
		graphics.guiRenderState.submitGuiElement(batch);
		batch = new Batch(sheet);
	}

	// ---- letters ---------------------------------------------------------------------------------------------------------

	private static int pixels(float size) {
		return Math.max(10, Math.round(size * s));
	}

	/** Width of a text, pixels. */
	static float width(String text, float size, float spacing) {
		int px = pixels(size);
		Type type = Type.of(px);
		if (!type.knows(text)) return Minecraft.getInstance().font.width(text) * px * 0.1F;
		float x = 0;
		for (int i = 0; i < text.length(); i++) x += type.step(sheet, text.charAt(i), px) + spacing * s;
		return x - spacing * s;
	}

	/**
	 * @param y     the line on which the letters stand
	 * @param size  height of the type, as in a window with 1080 lines
	 * @param align 0 left, 1 centred, 2 right
	 * @return its width, pixels
	 */
	static float text(String text, float x, float y, float size, int align, int colour) {
		return text(text, x, y, size, align, 0, colour);
	}

	static float text(Component text, float x, float y, float size, int align, int colour) {
		return text(text.getString(), x, y, size, align, 0, colour);
	}

	/** Small capitals with some room between them, for names. */
	static float label(Component text, float x, float y, float size, int align, int colour) {
		return text(text.getString().toUpperCase(Locale.ROOT), x, y, size, align, size * 0.06F, colour);
	}

	static float text(String text, float x, float y, float size, int align, float spacing, int colour) {
		int px = pixels(size);
		Type type = Type.of(px);
		float width = width(text, size, spacing);
		if (colour >>> 24 < 4) return width;
		x = Math.round(x - (align == 0 ? 0 : align == 1 ? width / 2 : width));
		y = Math.round(y);
		if (!type.knows(text)) {
			plain(text, x, y, px, colour);
			return width;
		}
		for (int pass = 0; pass < 2; pass++) {
			float at = x;
			for (int i = 0; i < text.length(); i++) {
				Type.Letter letter = type.letter(sheet, text.charAt(i), px);
				if (letter == null) return width;
				if (pass == 0) spot(letter.shade(), Math.round(at), y, dark(colour));
				else spot(letter.ink(), Math.round(at), y, colour);
				at += letter.step() + spacing * s;
			}
		}
		return width;
	}

	/** Breaks a text into lines between its words, or in the middle of a word that is too long. @param wide room for a line, pixels */
	static List<String> wrap(String text, float size, float wide) {
		List<String> lines = new ArrayList<>();
		for (String paragraph : text.split("\n")) {
			String line = "";
			for (String word : paragraph.split(" ")) {
				String longer = line.isEmpty() ? word : line + " " + word;
				if (width(longer, size, 0) <= wide) {
					line = longer;
					continue;
				}
				if (!line.isEmpty()) lines.add(line);
				line = word;
				while (width(line, size, 0) > wide) {
					int n = Math.max(1, line.length() - 1);
					while (n > 1 && width(line.substring(0, n), size, 0) > wide) n--;
					lines.add(line.substring(0, n));
					line = line.substring(n);
				}
			}
			if (!line.isEmpty()) lines.add(line);
		}
		return lines;
	}

	/** Letters that the thin type does not have come from the game. */
	private static void plain(String text, float x, float y, int px, int colour) {
		Font font = Minecraft.getInstance().font;
		float k = px * 0.1F / Minecraft.getInstance().getWindow().getGuiScale();
		graphics.pose().pushMatrix();
		graphics.pose().scale(1F / Minecraft.getInstance().getWindow().getGuiScale());
		graphics.pose().translate(x, y - px * 0.7F);
		graphics.pose().scale(px * 0.1F);
		graphics.drawString(font, text, 0, 0, colour, true);
		graphics.pose().popMatrix();
	}

	/** Metres when it is near, kilometres when it is far. */
	static Component distance(double blocks) {
		return blocks < 1000 ? Component.translatable("b2.hud.metres", (int) blocks) : Component.translatable("b2.hud.kilometres", String.format(Locale.ROOT, blocks < 9950 && Math.round(blocks / 100) % 10 != 0 ? "%.1f" : "%.0f", blocks / 1000));
	}

	static int alpha(int colour, float k) {
		return colour & 0xFFFFFF | Mth.clamp((int) ((colour >>> 24) * k), 0, 255) << 24;
	}
}
