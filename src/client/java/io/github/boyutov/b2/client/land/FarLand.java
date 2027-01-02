package io.github.boyutov.b2.client.land;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.story.land.Strait;
import io.github.boyutov.b2.story.land.StraitGenerator;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * In the world of the story the other shore can be seen, however few chunks the game has loaded: both know the map. In all other worlds there is
 * nothing of this. The mod Backdrop does the same for any world, but it knows nothing of the towns, so it is asked to keep out of this one.
 */
public final class FarLand {
	/** Backdrop leaves out the worlds for which the test under this key in the object share of the loader says yes, from this version on. */
	private static final String DRAWN = "backdrop:drawn", SINCE = "1.1.1";
	private static final boolean OTHER = FabricLoader.getInstance().getModContainer("backdrop").filter(FarLand::older).isPresent();
	private static final int PER_TICK = 24;
	private static final ArrayDeque<LevelChunk> WAITING = new ArrayDeque<>();
	private static ClientLevel level;
	private static Horizon horizon;
	private static Mask mask;
	private static Vec3 camera = Vec3.ZERO;
	/** Width of the view from the bottom to the top in degrees, and how far one can see through the haze in blocks. */
	private static float view = 70, sight = Float.MAX_VALUE;

	private FarLand() {
	}

	private static boolean older(ModContainer backdrop) {
		try {
			return backdrop.getMetadata().getVersion().compareTo(Version.parse(SINCE)) < 0;
		} catch (VersionParsingException e) {
			return true;
		}
	}

	public static void init() {
		// an older one draws this world as well, and two pictures of the same land would be one too many
		if (OTHER) return;
		FabricLoader.getInstance().getObjectShare().put(DRAWN, (Predicate<Object>) world -> world instanceof ClientLevel l && StraitGenerator.of(l));
		Painter.prepare();
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloader(B2Mod.id("land_colors"), (ResourceManagerReloadListener) resources -> {
			Palette.forget();
			if (horizon != null) horizon.renew();
		});
		ClientTickEvents.START_CLIENT_TICK.register(game -> {
			follow(game.level);
			for (int i = 0; horizon != null && i < PER_TICK && !WAITING.isEmpty(); i++) {
				LevelChunk chunk = WAITING.poll();
				if (chunk.getLevel() == level) look(chunk);
			}
		});
		ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
			follow(world);
			if (horizon != null) WAITING.add(chunk);
		});
		ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
			if (horizon != null && world == level) mask.forget(chunk.getPos().x, chunk.getPos().z);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> leave());
		WorldRenderEvents.END_EXTRACTION.register(FarLand::prepare);
		WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
			if (horizon != null && mask.view() != null) Painter.draw(horizon, mask, camera, (Minecraft.getInstance().options.getEffectiveRenderDistance() + 3) * 16 * 1.5, sight);
		});
	}

	/** Whether there is far land in this world. */
	public static boolean visible() {
		return horizon != null;
	}

	/** Whether the land in the view is there, drawn by the mod itself: from high above nobody sees the difference. */
	public static boolean there() {
		return horizon != null && horizon.there();
	}

	/** How far one can see, blocks. */
	public static float reach() {
		return Horizon.REACH;
	}

	/** The end of the haze: near when nothing is known about the land behind the chunks, otherwise at the end of the far land. */
	public static float haze(float usual, float far) {
		return far <= usual || usual <= 0 ? usual : usual * (float) Math.pow(far / usual, horizon.clear());
	}

	/** Called by the game before every picture. */
	public static void view(float degrees) {
		view = degrees;
	}

	public static void sight(float blocks) {
		sight = blocks;
	}

	/** Pieces that are still to be made. */
	public static int waiting() {
		return horizon == null ? 0 : horizon.numbers()[2];
	}

	/** Remembers between which heights a chunk has something to see. */
	private static void look(LevelChunk chunk) {
		Heightmap map = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
		int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int i = 0; i < 256; i++) {
			int y = map.getFirstAvailable(i & 15, i >> 4) - 1;
			if (y <= chunk.getMinY()) continue;
			highest = Math.max(highest, y);
			// the ground that one sees through the water belongs to it
			if ((i & 5) == 5 && y < Strait.SEA) {
				at.set(chunk.getPos().getBlockX(i & 15), y, chunk.getPos().getBlockZ(i >> 4));
				while (y > chunk.getMinY() && chunk.getFluidState(at).is(FluidTags.WATER)) at.setY(--y);
			}
			lowest = Math.min(lowest, y);
		}
		if (lowest <= highest) mask.surface(chunk.getPos().x, chunk.getPos().z, lowest, highest);
	}

	private static void follow(ClientLevel now) {
		if (now == level) return;
		leave();
		level = now;
		if (now == null || !StraitGenerator.of(now)) return;
		var biomes = now.registryAccess().lookupOrThrow(Registries.BIOME);
		Map<Strait.Kind, Biome> climates = new EnumMap<>(Strait.Kind.class);
		for (Strait.Kind kind : Strait.Kind.values()) climates.put(kind, biomes.getOrThrow(StraitGenerator.climate(kind)).value());
		horizon = new Horizon(climates::get);
		mask = new Mask(now);
	}

	private static void leave() {
		WAITING.clear();
		if (horizon != null) horizon.close();
		if (mask != null) mask.close();
		horizon = null;
		mask = null;
		level = null;
	}

	private static void prepare(WorldExtractionContext context) {
		if (horizon == null) return;
		camera = context.camera().position();
		int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
		// the view of the game stays wide when a glass makes it narrow
		float narrow = 1 / (float) Math.tan(Math.toRadians(view) / 2);
		Matrix4f projection = new Matrix4f(context.cullProjectionMatrix());
		if (narrow > projection.m11()) projection.m00(projection.m00() * narrow / projection.m11()).m11(narrow);
		horizon.update(camera, context.viewMatrix(), projection, narrow * 0.7F, chunks);
		mask.update(context.worldRenderer(), (int) Math.floor(camera.x) >> 4, (int) Math.floor(camera.y) >> 4, (int) Math.floor(camera.z) >> 4, chunks);
	}
}
