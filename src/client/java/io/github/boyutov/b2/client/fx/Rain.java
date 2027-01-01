package io.github.boyutov.b2.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.client.render.Haze;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Rain and snow for somebody who flies: they come from ahead, and not out of the roof of the cockpit. */
public final class Rain {
	private static final Identifier DROP = B2Mod.id("textures/effect/plain.png");
	/** Half the size of the box around the eye that is full of drops, blocks, and how many there are. */
	private static final double BOX = 17;
	private static final int DROPS = 620;
	/** From this speed on the rain of the game gives way, m/s. */
	private static final double FAST = 17;
	private static final float[] PLACES = new float[DROPS * 4];

	static {
		Random random = new Random(11);
		for (int i = 0; i < PLACES.length; i++) PLACES[i] = random.nextFloat();
	}

	private Rain() {
	}

	/** Whether the eye moves too fast for rain that falls straight down. */
	public static boolean instead() {
		B2Entity a = carrier();
		return a != null && a.velocity().lengthSqr() > FAST * FAST;
	}

	/** The aircraft that carries the eye. */
	private static @Nullable B2Entity carrier() {
		return Director.active() ? Director.ride() : Hud.aircraft();
	}

	/** Whether the canopy keeps a column of rain away from somebody who sits below it. */
	public static boolean roofed(BlockPos at) {
		if (Director.indoors()) return true;
		Minecraft game = Minecraft.getInstance();
		if (Hud.aircraft() == null || Director.active() || !game.options.getCameraType().isFirstPerson()) return false;
		Vec3 eye = game.gameRenderer.getMainCamera().position();
		return Math.abs(at.getX() + 0.5 - eye.x) < 1.8 && Math.abs(at.getZ() + 0.5 - eye.z) < 1.8;
	}

	/** What falls here. High above the sea of the story it would always snow, but there the storm is one of rain. */
	public static Biome.Precipitation kind(Biome.Precipitation usual) {
		return usual == Biome.Precipitation.SNOW && Stage.here() ? Biome.Precipitation.RAIN : usual;
	}

	public static void render(WorldRenderContext context) {
		Minecraft game = Minecraft.getInstance();
		ClientLevel level = game.level;
		if (level == null || !instead()) return;
		float partial = game.getDeltaTracker().getGameTimeDeltaPartialTick(false), strong = level.getRainLevel(partial);
		if (strong <= 0.02F) return;
		Vec3 eye = context.worldState().cameraRenderState.pos;
		BlockPos at = BlockPos.containing(eye);
		Biome.Precipitation kind = kind(level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()));
		if (kind == Biome.Precipitation.NONE) return;
		boolean snow = kind == Biome.Precipitation.SNOW, inside = !Director.active() && game.options.getCameraType().isFirstPerson();
		B2Entity a = carrier();
		if (a == null) return;
		Vec3 fall = new Vec3(0.6, snow ? -1.4 : -10, 0.2), wind = fall.subtract(a.velocity());
		double time = (level.getGameTime() % 100000L + partial) / 20;
		Vec3 streak = wind.scale(snow ? 0.007 : 0.017);
		Quaternionf body = a.attitude(partial).conjugate();
		float light = 0.5F + 0.5F * (Trails.daylight(level) - 0.2F) / 0.8F;
		int grey = (int) (255 * light), rgb = snow ? grey << 16 | grey << 8 | grey : (int) (grey * 0.66F) << 16 | (int) (grey * 0.78F) << 8 | grey;
		context.commandQueue().order(B2Renderer.FLASHES).submitCustomGeometry(context.matrices(), Haze.glow(DROP), (pose, out) -> {
			Vector3f own = new Vector3f();
			for (int i = 0; i < DROPS * strong; i++) {
				double x = Mth.positiveModulo(PLACES[i * 4] * BOX * 2 + fall.x * time - eye.x, BOX * 2) - BOX, y = Mth.positiveModulo(PLACES[i * 4 + 1] * BOX * 2 + fall.y * time * (0.9 + 0.2 * PLACES[i * 4 + 3]) - eye.y, BOX * 2) - BOX, z = Mth.positiveModulo(PLACES[i * 4 + 2] * BOX * 2 + fall.z * time - eye.z, BOX * 2) - BOX;
				double far = Math.sqrt(x * x + y * y + z * z);
				if (far > BOX || far < 0.8) continue;
				if (inside) {
					// nothing falls into the cockpit
					body.transform(own.set(x, y, z));
					if (Math.abs(own.x) < 1.1 && own.y > -2 && own.y < 1.25 && own.z > -3.4 && own.z < 3) continue;
				}
				float k = (float) (Math.min(1, (BOX - far) / 5) * (snow ? 0.6 : 0.5));
				drop(pose, out, new Vec3(x, y, z), streak, snow ? 0.022 : 0.008 + far * 0.0007, (int) (k * 255) << 24 | rgb);
			}
		});
	}

	private static void drop(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Vec3 along, double wide, int colour) {
		Vec3 across = along.cross(at);
		if (across.lengthSqr() < 1e-6) return;
		across = across.normalize().scale(wide);
		Vec3 end = at.add(along);
		corner(pose, out, at.subtract(across), colour & 0xFFFFFF);
		corner(pose, out, at.add(across), colour & 0xFFFFFF);
		corner(pose, out, end.add(across), colour);
		corner(pose, out, end.subtract(across), colour);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer out, Vec3 p, int colour) {
		out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
	}
}
