package io.github.boyutov.b2.client.audio;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import io.github.boyutov.b2.net.BlastPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Explosions that arrive with the speed of sound, engine loops and the noises of the mechanisms. */
public final class Audio {
	private static final double SPEED_OF_SOUND = 340;

	/** What is sounding on one aircraft. */
	private static final class Set {
		final Map<LoopSound.Kind, LoopSound> loops = new HashMap<>();
		boolean gear, bay, cannon, known;
	}

	/** Nothing at all is heard from farther away, and no engine; blocks. */
	private static final double SILENT = 1000;
	static final double ENGINES = 520;
	private static final Map<Integer, Set> SETS = new HashMap<>();
	/** The air around a pilot under his parachute. */
	private static SeatWind wind;

	private Audio() {
	}

	public static void play(String name, Vec3 at, float volume, float pitch, int delay) {
		if (Far.from(at) > SILENT) return;
		SimpleSoundInstance sound = new SimpleSoundInstance(B2Registry.sound(name), SoundSource.NEUTRAL, volume, pitch, SoundInstance.createUnseededRandom(), at.x, at.y, at.z);
		if (delay <= 0) Minecraft.getInstance().getSoundManager().play(sound);
		else Minecraft.getInstance().getSoundManager().playDelayed(sound, delay);
	}

	/** Right in the ears of the player. */
	public static void ui(String name, float volume, float pitch) {
		// whoever laughs or cries has the same slider as his words
		Minecraft.getInstance().getSoundManager().play(!name.startsWith("story.") ? SimpleSoundInstance.forUI(B2Registry.sound(name), pitch, volume)
				: new SimpleSoundInstance(B2Registry.sound(name).location(), SoundSource.VOICE, volume, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
	}

	/** Near explosions crack, distant ones roll; both are heard after they are seen. */
	public static void blast(int kind, Vec3 at, double distance, float scale) {
		int delay = (int) (distance / SPEED_OF_SOUND * 20);
		float pitch = 0.92F + (float) Math.random() * 0.16F;
		if (kind == BlastPayload.EJECT) {
			play("eject", at, 1.5F, 1, delay);
			return;
		}
		boolean huge = kind == BlastPayload.CRASH;
		float volume = kind == BlastPayload.BURST ? 0.7F : kind == BlastPayload.SECONDARY ? 0.9F : 1;
		if (distance < 220) play(huge ? "explosion_huge" : "explosion_near", at, volume, kind == BlastPayload.BURST ? pitch * 1.25F : pitch, delay);
		if (distance > 70 && kind != BlastPayload.BURST) play("explosion_far", at, volume, pitch, delay);
	}

	/** Where a round of a cannon has gone: what it sounds like there, and a dull blow when it is the aircraft in which the player sits. */
	public static void struck(Vec3 at, double distance) {
		Minecraft game = Minecraft.getInstance();
		float any = 0.9F + (float) Math.random() * 0.2F;
		if (game.player != null && game.player.getVehicle() instanceof B2Entity a && a.position().distanceToSqr(at) < 20 * 20) play("shot_hull", at, 1, any, 0);
		else if (distance < 300) play("strike", at, 0.8F, distance > 120 ? any * 0.8F : any, (int) (distance / SPEED_OF_SOUND * 20));
	}

	public static void clear() {
		Air.clear();
		SETS.clear();
		wind = null;
	}

	public static void tick(ClientLevel level) {
		Air.tick(level);
		if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() instanceof ParachuteEntity seat && (wind == null || wind.isStopped())) {
			wind = new SeatWind(seat);
			Minecraft.getInstance().getSoundManager().play(wind);
		}
		SETS.keySet().removeIf(id -> !(level.getEntity(id) instanceof B2Entity));
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof B2Entity a) || Far.from(a.position()) > ENGINES) continue;
			Set set = SETS.computeIfAbsent(a.getId(), id -> new Set());
			for (LoopSound.Kind kind : LoopSound.Kind.values()) {
				LoopSound loop = set.loops.get(kind);
				if ((loop == null || loop.isStopped() || !Minecraft.getInstance().getSoundManager().isActive(loop) && loop.age() > 40) && LoopSound.volume(kind, a) > 0.01F) {
					loop = new LoopSound(kind, a);
					set.loops.put(kind, loop);
					Minecraft.getInstance().getSoundManager().play(loop);
				}
			}
			boolean gear = a.has(B2Entity.GEAR), bay = a.has(B2Entity.BAY), cannon = a.has(B2Entity.FIRE) && a.rounds() > 0;
			if (set.known) {
				// the short legs of a fighter are quicker
				if (gear != set.gear) play("gear_move", a.toWorld(0, 2, -3), a.hasBay() ? 1 : 0.7F, a.hasBay() ? 1 : 1.7F, 0);
				if (a.internal() && (bay != set.bay || a.has(B2Entity.AFT) && a.aft == 0 || a.has(B2Entity.FLANK) && a.flank == 0)) play("bay_move", a.toWorld(0, 2, -1), 0.7F, 1.8F, 0);
				if (bay != set.bay) play(a.hasBay() ? "bay_move" : "switch", a.toWorld(0, 2, a.hasBay() ? -1 : -5), 1, 1, 0);
				if (!cannon && set.cannon && (Air.inside(a) || !Air.works())) play("cannon_end", a.muzzle(1), 1, 1, 0);
			}
			set.gear = gear;
			set.bay = bay;
			set.cannon = cannon;
			set.known = true;
		}
	}
}
