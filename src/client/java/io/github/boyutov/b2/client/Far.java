package io.github.boyutov.b2.client;

import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.Distant;
import io.github.boyutov.b2.entity.ParachuteEntity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.net.ViewPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Everything about aircraft that are farther away than the loaded land: up to which distance they are shown, and how. */
public final class Far {
	/** An aircraft does not get smaller and not thinner than this on the screen, in lines of a picture that has 1080 of them. A single pixel would be lost. */
	private static final double LEAST = 8, THIN = 2.4;
	/** Whoever hangs under a parachute is made out up to here, blocks. */
	private static final double PERSON = 500;
	private static int told = -1;

	private Far() {
	}

	/** How far aircraft are shown, blocks; 0 where there is no open sky and they go no farther than the land. */
	public static int reach() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null || !level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling() ? 0 : Settings.get().distance;
	}

	/** Tells the server when that has changed. */
	static void tick() {
		int now = reach();
		if (now == told || !ClientPlayNetworking.canSend(ViewPayload.TYPE)) return;
		told = now;
		ClientPlayNetworking.send(new ViewPayload(now));
	}

	static void reset() {
		told = -1;
	}

	/** How far the radar sees aircraft, blocks. */
	public static int radar() {
		return Math.max(B2Entity.FAR, reach());
	}

	/** The picture must not end before them. */
	public static float plane(float usual) {
		int reach = reach();
		return reach == 0 ? usual : Math.max(usual, reach * 1.1F + 512);
	}

	/** How much larger than it is something has to be drawn, so that it does not get lost between the pixels. @param width of it, blocks */
	public static float grow(double distance, double width) {
		return (float) Mth.clamp(LEAST * line(distance) / width, 1, 4);
	}

	/** The same for the side from which it is thin. @param size of it in this direction, blocks */
	public static float thicken(double distance, double size) {
		return (float) Mth.clamp(THIN * line(distance) / size, 1, 4);
	}

	/** How many blocks are as large as such a line at a distance. */
	private static double line(double distance) {
		return Math.tan(Math.toRadians(Hud.fov()) / 2) * distance / 540;
	}

	/** Aircraft and rockets in the air that this game knows of, for the settings. */
	static int count() {
		int n = 0;
		for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) if (e instanceof RocketEntity || e instanceof B2Entity a && !a.has(B2Entity.GROUND)) n++;
		return n;
	}

	/** Ours, or somebody who sits in something of ours. */
	public static boolean ours(Entity entity) {
		return entity instanceof Distant it && it.farthest() > 0 || entity.getVehicle() instanceof Distant;
	}

	/** Somebody under a parachute, whom the game would leave out long before the canopy. */
	public static boolean hanging(Entity entity, Frustum frustum, double x, double y, double z) {
		return entity.getVehicle() instanceof ParachuteEntity && entity.distanceToSqr(x, y, z) < PERSON * PERSON && frustum.isVisible(entity.getBoundingBox().inflate(0.5));
	}

	/** Distance of a place from the camera, blocks. */
	public static double from(Vec3 place) {
		return Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceTo(place);
	}
}
