package io.github.boyutov.b2.client.hud;

import io.github.boyutov.b2.B2Mod;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Small drawing helpers for the head-up display. */
final class Draw {
	static final int GREEN = 0xFF7CFFB2, DIM = 0xA07CFFB2, AMBER = 0xFFFFC24A, RED = 0xFFFF5142, WHITE = 0xFFF2FFF6, SHADE = 0x90000000;
	private static final Identifier SYMBOLS = B2Mod.id("textures/gui/symbols.png");

	/** Cells of the symbol sheet. */
	static final int PATH = 0, AIM = 1, BOX = 2, DIAMOND = 3, PIP = 4, PLANE = 5, TRIANGLE = 6, DOT = 7, SQUARE = 8, RUNWAY = 9, ARROW = 10, BANK = 11, NOSE = 12, EJECT = 13, CROSS = 14, STAR = 15, NO_STAR = 16, CHECK = 17, HOME = 18, GUN = 19, LEAD = 20, HIT = 21, JET = 22;

	/** Vertical field of view of the last frame, degrees; reported by the game renderer. */
	static float fov = 70;

	private Draw() {
	}

	/** Position of a point of the world on the screen, or null when it is behind the camera. */
	static float[] project(GuiGraphics g, Vec3 point) {
		Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		return direction(g, camera, point.subtract(camera.position()));
	}

	/** The same for something infinitely far away. */
	static float[] direction(GuiGraphics g, Vec3 direction) {
		return direction(g, Minecraft.getInstance().gameRenderer.getMainCamera(), direction);
	}

	private static float[] direction(GuiGraphics g, Camera camera, Vec3 d) {
		Vector3f v = new Quaternionf(camera.rotation()).conjugate().transform(d.toVector3f());
		if (v.z > -0.02F * v.length()) return null;
		float k = g.guiHeight() / 2F / (float) Math.tan(fov * Mth.DEG_TO_RAD / 2) / -v.z;
		return new float[] {g.guiWidth() / 2F + v.x * k, g.guiHeight() / 2F - v.y * k};
	}

	static void symbol(GuiGraphics g, int cell, float x, float y, float size, float degrees, int colour) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		if (degrees != 0) g.pose().rotate(degrees * Mth.DEG_TO_RAD);
		g.pose().scale(size / 64F, size / 64F);
		g.blit(RenderPipelines.GUI_TEXTURED, SYMBOLS, -32, -32, cell % 8 * 64, cell / 8 * 64, 64, 64, 64, 64, 512, 256, colour);
		g.pose().popMatrix();
	}

	static void picture(GuiGraphics g, Identifier texture, float x, float y, float size, float degrees, int pixels, int colour) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		if (degrees != 0) g.pose().rotate(degrees * Mth.DEG_TO_RAD);
		g.pose().scale(size / pixels, size / pixels);
		g.blit(RenderPipelines.GUI_TEXTURED, texture, -pixels / 2, -pixels / 2, 0, 0, pixels, pixels, pixels, pixels, pixels, pixels, colour);
		g.pose().popMatrix();
	}

	/** A thin line with a dark edge, so that it stays visible against the sky. */
	static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int colour) {
		float dx = x1 - x0, dy = y1 - y0, l = Mth.sqrt(dx * dx + dy * dy);
		if (l < 0.5F || l > 4000) return;
		g.pose().pushMatrix();
		g.pose().translate(x0, y0);
		g.pose().rotate((float) Mth.atan2(dy, dx));
		g.pose().scale(0.5F, 0.5F);
		int n = Math.round(l * 2);
		g.fill(0, -1, n, 2, SHADE & 0xFFFFFF | (colour >>> 24) / 2 << 24);
		g.fill(0, 0, n, 1, colour);
		g.pose().popMatrix();
	}

	/** Metres when it is near, kilometres when it is far. */
	static Component distance(double blocks) {
		return blocks < 1000 ? Component.translatable("b2.hud.metres", (int) blocks) : Component.translatable("b2.hud.kilometres", String.format(Locale.ROOT, blocks < 9950 && Math.round(blocks / 100) % 10 != 0 ? "%.1f" : "%.0f", blocks / 1000));
	}

	/** @param align 0 left, 1 centred, 2 right */
	static void text(GuiGraphics g, Component text, float x, float y, float scale, int align, int colour) {
		var font = Minecraft.getInstance().font;
		float w = font.width(text) * scale;
		g.pose().pushMatrix();
		g.pose().translate(x - (align == 0 ? 0 : align == 1 ? w / 2 : w), y);
		g.pose().scale(scale, scale);
		g.drawString(font, text, 0, 0, colour, true);
		g.pose().popMatrix();
	}

	static void text(GuiGraphics g, String text, float x, float y, float scale, int align, int colour) {
		text(g, Component.literal(text), x, y, scale, align, colour);
	}

	static int alpha(int colour, float k) {
		return colour & 0xFFFFFF | Mth.clamp((int) ((colour >>> 24) * k), 0, 255) << 24;
	}
}
