package io.github.boyutov.b2.client.story;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.render.Haze;
import io.github.boyutov.b2.story.land.Skala;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The television on the wall of the canteen. */
public final class Television {
	private static final Identifier PICTURES = B2Mod.id("textures/story/tv.png");
	/** Half the width and height of the screen, blocks, and where the band with the headline lies, as a share of the height. */
	private static final float WIDE = 2.85F, HIGH = 1.35F, BAND = 0.87F;
	/** Four pictures: the first one stays longer, because somebody speaks. */
	private static final int[] TICKS = {190, 130, 130, 130};

	private Television() {
	}

	public static void render(WorldRenderContext context) {
		if (Stage.tv().isEmpty() || !Stage.here()) return;
		Vec3 camera = context.worldState().cameraRenderState.pos, at = new Vec3(Skala.TV_X, Skala.TV_Y, Skala.TV_Z);
		if (camera.distanceToSqr(at) > 90 * 90 || camera.z < at.z) return;
		long t = Stage.tvFor() % (TICKS[0] + TICKS[1] + TICKS[2] + TICKS[3]);
		int n = 0;
		while (t >= TICKS[n]) t -= TICKS[n++];
		float u = n % 2 * 0.5F, v = n / 2 * 0.5F, bright = 0.93F + 0.07F * Mth.sin(Stage.now() * 1.7F) * Mth.sin(Stage.now() * 0.61F);
		int grey = (int) (255 * bright), colour = 0xFF000000 | grey << 16 | grey << 8 | grey;
		PoseStack stack = context.matrices();
		stack.pushPose();
		stack.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		context.commandQueue().submitCustomGeometry(stack, Haze.flat(PICTURES), (pose, out) -> {
			for (int k = 0; k < 4; k++) {
				float x = k == 0 || k == 1 ? -1 : 1, y = k == 0 || k == 3 ? 1 : -1;
				out.addVertex(pose, x * WIDE, y * HIGH, 0).setColor(colour).setUv(u + (x + 1) * 0.2495F + 0.0005F, v + (1 - y) * 0.249F + 0.001F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 0, 1);
			}
		});
		FormattedCharSequence headline = Component.translatable("b2.tv." + Stage.tv() + "." + (Stage.tvFor() / 170 % 3 + 1)).getVisualOrderText();
		Font font = Minecraft.getInstance().font;
		float size = Math.min(0.021F, WIDE * 1.9F / Math.max(1, font.width(headline)));
		stack.translate(-WIDE * 0.94F, HIGH - BAND * HIGH * 2 + size * 4, 0.012F);
		stack.scale(size, -size, size);
		context.commandQueue().submitText(stack, 0, 0, headline, false, Font.DisplayMode.POLYGON_OFFSET, 0xF000F0, 0xFFFFFFFF, 0, 0);
		stack.popPose();
	}
}
