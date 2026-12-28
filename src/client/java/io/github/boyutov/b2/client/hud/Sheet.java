package io.github.boyutov.b2.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;

/** A picture that is painted while the game runs and drawn smoothly. As a sheet it takes up many small ones, one beside the other. */
final class Sheet extends DynamicTexture {
	/** A place on the sheet. Its corner lies at left, top from the point where it is drawn; pixels. */
	record Spot(int x, int y, int w, int h, int left, int top) {
	}

	final int width, height;
	private int x, y, row, first = Integer.MAX_VALUE, last;
	/** There was no room for something: time to begin again. */
	boolean full;

	Sheet(String name, int width, int height) {
		super(() -> name, width, height, true);
		this.width = width;
		this.height = height;
		sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		upload();
	}

	/** Takes up a small picture. @param cover how much of every pixel is covered, 0..1, @return its place, or null when there is no room left */
	Spot put(float[] cover, int w, int h, int left, int top) {
		if (x + w + 1 > width) {
			x = 0;
			y += row;
			row = 0;
		}
		NativeImage image = getPixels();
		if (y + h + 1 > height || w + 1 > width || image == null) {
			full = true;
			return null;
		}
		// white everywhere, so that nothing dark comes in at the edges
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) image.setPixel(x + i, y + j, Math.round(Mth.clamp(cover[j * w + i], 0, 1) * 255) << 24 | 0xFFFFFF);
		}
		Spot spot = new Spot(x, y, w, h, left, top);
		first = Math.min(first, y);
		last = Math.max(last, y + h);
		x += w + 1;
		row = Math.max(row, h + 1);
		return spot;
	}

	/** Everything on it is given up. */
	void wipe() {
		x = y = row = 0;
		full = false;
	}

	/** Sends the rows that are new to the graphics card. */
	void send() {
		if (last <= first || getPixels() == null) return;
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(getTexture(), getPixels(), 0, 0, 0, first, width, last - first, 0, first);
		first = Integer.MAX_VALUE;
		last = 0;
	}
}
