package io.github.boyutov.b2.client.story;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import io.github.boyutov.b2.story.land.Nine;
import io.github.boyutov.b2.story.land.Port;
import io.github.boyutov.b2.story.land.Skala;
import io.github.boyutov.b2.story.land.Strait;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a place sounds like when nobody speaks: a bed that goes on all the time, and now and then something somewhere around. The camera decides where that is, so
 * that a cut in the picture is a cut in the sound as well. tools/story/make_places.py makes the sounds.
 */
final class Ambience extends AbstractTickableSoundInstance {
	/** @see #Ambience */
	private enum Place {
		HANGAR(0.34F, "place.tool", 5, 13, 0.20F),
		CANTEEN(0.46F, "place.mess", 7, 16, 0.16F),
		KITCHEN(0.26F, "", 0, 0, 0),
		SHORE(0.32F, "gulls", 16, 40, 0.16F),
		TOWN(0.36F, "place.harbour", 18, 45, 0.16F),
		RADAR(0.26F, "place.desk", 4, 11, 0.12F),
		CABIN(0.36F, "place.creak", 7, 18, 0.10F),
		BOMBER(0.34F, "place.creak", 2, 6, 0.24F),
		OFFICE(0.28F, "", 0, 0, 0),
		WAR(0.46F, "place.guns", 5, 13, 0.55F),
		EMBERS(0.36F, "place.creak", 9, 24, 0.10F),
		STORM(0.44F, "place.drip", 3, 9, 0.13F);

		/** How loud its bed is, what is heard now and then, how many seconds lie between, and how loud that is. */
		final float loud, strong;
		final String now;
		final int least, most;

		Place(float loud, String now, int least, int most, float strong) {
			this.loud = loud;
			this.now = now;
			this.least = least;
			this.most = most;
			this.strong = strong;
		}
	}

	private static final List<Ambience> PLAYING = new ArrayList<>();
	private static @Nullable Place place;
	/** How much of it gets through to where the camera is, 0 to 1. */
	private static float open;
	private static long next;

	private final Place bed;
	private float step = 0.04F;

	private Ambience(Place bed) {
		super(B2Registry.sound("place." + bed.name().toLowerCase(java.util.Locale.ROOT)), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
		this.bed = bed;
		volume = 0.001F;
		looping = true;
		delay = 0;
		relative = true;
		attenuation = Attenuation.NONE;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		float wanted = bed == place ? bed.loud * open * (1 - Stage.veil(1)) : 0;
		volume = Mth.approach(volume, wanted, bed.loud * step);
		if (bed != place && volume <= 0.001F) stop();
	}

	static void tick(Minecraft game) {
		PLAYING.removeIf(Ambience::isStopped);
		if (game.level == null || game.isPaused()) return;
		Place before = place;
		open = 1;
		place = Stage.here() && game.player != null ? where(game, game.level) : null;
		if (place != before) {
			// a cut in the picture is a cut in the sound; whoever walks through a door hears it slowly
			for (Ambience a : PLAYING) a.step = Director.active() ? 0.2F : 0.045F;
			next = Stage.now() + 30 + game.level.random.nextInt(70);
		}
		if (place == null) return;
		Place here = place;
		if (PLAYING.stream().noneMatch(a -> a.bed == here)) {
			Ambience a = new Ambience(here);
			a.step = Director.active() ? 0.2F : 0.045F;
			PLAYING.add(a);
			game.getSoundManager().play(a);
		}
		if (here.now.isEmpty() || Stage.now() < next) return;
		next = Stage.now() + 20L * here.least + game.level.random.nextInt(20 * (here.most - here.least));
		// nobody is interrupted
		if (Stage.speech() != null || Stage.veil(1) > 0.5F || open < 0.5F || here == Place.SHORE && !day(game.level)) return;
		RandomSource r = game.level.random;
		double a = r.nextDouble() * Math.PI * 2, far = 9 + 9 * r.nextDouble();
		Vec3 at = game.gameRenderer.getMainCamera().position().add(Math.cos(a) * far, r.nextDouble() * 3, Math.sin(a) * far);
		game.getSoundManager().play(new SimpleSoundInstance(B2Registry.sound(here.now), SoundSource.AMBIENT, here.strong * (0.6F + 0.6F * r.nextFloat()), 0.93F + 0.14F * r.nextFloat(), SoundInstance.createUnseededRandom(), at.x, at.y, at.z));
	}

	private static boolean day(ClientLevel level) {
		return level.getRainLevel(1) < 0.3F && level.getSkyDarken() < 4;
	}

	/** Where the camera is, or null where there is nothing but the wind of the flight. */
	private static @Nullable Place where(Minecraft game, ClientLevel level) {
		if (Director.room() != null) return switch (Director.room()) {
			case CABIN -> Place.CABIN;
			case RADAR -> Place.RADAR;
			case BOMBER -> Place.BOMBER;
		};
		// whoever flies hears his own engines
		Entity on = game.player.getVehicle();
		if (Director.active() ? Director.ride() != null : on instanceof B2Entity b && !b.has(B2Entity.GROUND) || on instanceof ParachuteEntity) return null;
		if (on instanceof B2Entity && !Director.active()) open = 0.3F;
		Vec3 eye = game.gameRenderer.getMainCamera().position();
		if (Math.abs(eye.x - Port.TOWER_X) < 30 && Math.abs(eye.z - Port.TOWER_Z) < 30 && Math.abs(eye.y - Port.OFFICE_Y) < 12) return Place.OFFICE;
		boolean rain = level.getRainLevel(1) > 0.3F, war = Stage.around().equals("war"), ash = Stage.around().equals("ash");
		Skala.Room room = Skala.room(eye);
		if ((war || ash) && Skala.near(eye)) {
			if (room != null || !level.canSeeSky(BlockPos.containing(eye))) open = war ? 0.7F : 0.5F;
			return war ? Place.WAR : Place.EMBERS;
		}
		if (room != null) return rain ? Place.STORM : switch (room) {
			case HANGAR -> Place.HANGAR;
			case CANTEEN -> Stage.around().equals("crowd") ? Place.CANTEEN : Place.KITCHEN;
			case STAFF -> Place.OFFICE;
			case TOWER -> Place.RADAR;
		};
		if (!level.canSeeSky(BlockPos.containing(eye))) {
			if (rain) return Place.STORM;
			open *= porch(level, BlockPos.containing(eye)) ? 0.9F : 0.35F;
		}
		if (Math.abs(eye.x - Port.X) < 320 && Math.abs(eye.z - Port.Z) < 270 && eye.y < Port.Y + 90) return Place.TOWN;
		if (Skala.near(eye) || eye.x > Nine.WEST - 60 && eye.x < Nine.EAST + 60 && Math.abs(eye.z - Nine.Z) < 160 && eye.y < Nine.F + 60) return Place.SHORE;
		// right above the waves
		return eye.y < Strait.SEA + 40 ? Place.SHORE : null;
	}

	/** Under a roof, but without a wall on at least one side. */
	private static boolean porch(ClientLevel level, BlockPos at) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos.MutableBlockPos p = at.mutable();
			for (int i = 0; i < 7 && level.getBlockState(p.move(d)).getCollisionShape(level, p).isEmpty(); i++) if (level.canSeeSky(p)) return true;
		}
		return false;
	}

	static void clear() {
		for (Ambience a : PLAYING) a.stop();
		PLAYING.clear();
		place = null;
	}

	/** For the test: what the camera hears now. */
	static String heard() {
		return place == null ? "" : place.name() + " " + open;
	}
}
