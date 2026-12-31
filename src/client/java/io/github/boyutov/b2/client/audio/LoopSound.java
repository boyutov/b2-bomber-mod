package io.github.boyutov.b2.client.audio;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.entity.B2Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A continuous sound of an aircraft that follows it, its thrust and its speed. */
public final class LoopSound extends AbstractTickableSoundInstance {
	public enum Kind {
		NEAR("engine_near"), FAR("engine_far"), CABIN("engine_cabin"), WIND("wind"), FIRE("fire"), BURNER("burner"), CANNON("cannon");

		final String sound;

		Kind(String sound) {
			this.sound = sound;
		}
	}

	private final Kind kind;
	private final B2Entity aircraft;
	private int age;

	public LoopSound(Kind kind, B2Entity aircraft) {
		super(B2Registry.sound(kind.sound), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.kind = kind;
		this.aircraft = aircraft;
		this.looping = true;
		this.delay = 0;
		this.volume = 0.001F;
		follow();
	}

	public int age() {
		return age;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	/** Sitting in the cockpit with the camera inside. */
	private static boolean inside(B2Entity a) {
		Minecraft game = Minecraft.getInstance();
		return game.player != null && game.player.getVehicle() == a && (game.options.getCameraType().isFirstPerson() || Sight.active());
	}

	static float volume(Kind kind, B2Entity a) {
		boolean dying = a.has(B2Entity.DYING), inside = inside(a);
		float p = a.power() * (0.5F * a.engine(true) + 0.5F * a.engine(false));
		float speed = (float) a.velocity().length();
		return switch (kind) {
			case NEAR -> inside ? 0.16F * p : p < 0.01F ? 0 : 0.25F + 0.75F * p;
			case FAR -> p < 0.01F ? 0 : inside ? 0.25F * p : 0.3F + 0.7F * p;
			case CABIN -> inside ? 0.25F + 0.55F * p : 0;
			case WIND -> Mth.clamp((speed - 14) / 60, 0, 1) * (inside ? 0.55F : 0.8F) * (dying ? 1.5F : 1);
			// the afterburners of a fighter
			case BURNER -> a.hasBay() ? 0 : Mth.clamp((p - 0.62F) / 0.3F, 0, 1) * (inside ? 0.45F : 1);
			case CANNON -> a.has(B2Entity.FIRE) && a.rounds() > 0 && !dying ? inside ? 0.75F : 1 : 0;
			case FIRE -> dying ? 1 : a.has(B2Entity.FIRE_LEFT) || a.has(B2Entity.FIRE_RIGHT) ? 0.7F : 0;
		};
	}

	@Override
	public void tick() {
		age++;
		if (aircraft.isRemoved() || Far.from(aircraft.position()) > Audio.ENGINES + 40) {
			stop();
			return;
		}
		float wanted = volume(kind, aircraft);
		volume += (wanted - volume) * (kind == Kind.CANNON ? 0.85F : 0.18F);
		if (age > 60 && wanted <= 0 && volume < 0.004F) {
			stop();
			return;
		}
		float p = aircraft.power();
		// smaller engines sing higher
		float key = aircraft.size() < 0.5 ? 1.24F : 1;
		float base = switch (kind) {
			case NEAR -> (0.62F + 0.5F * p) * key;
			case FAR -> (0.75F + 0.35F * p) * key;
			case CABIN -> 0.8F + 0.3F * p;
			case WIND -> 0.75F + (float) aircraft.velocity().length() / 110;
			case FIRE, CANNON -> 1;
			case BURNER -> 0.9F + 0.15F * p;
		};
		if (kind != Kind.CABIN) {
			// passing by changes the pitch
			Vec3 to = Minecraft.getInstance().gameRenderer.getMainCamera().position().subtract(aircraft.position());
			double closing = to.lengthSqr() < 100 || inside(aircraft) ? 0 : aircraft.velocity().dot(to.normalize());
			base *= (float) (340 / (340 - Mth.clamp(closing, -120, 120)));
		}
		pitch += (Mth.clamp(base, 0.5F, 2) - pitch) * 0.25F;
		follow();
	}

	private void follow() {
		x = aircraft.getX();
		y = aircraft.getY() + 3;
		z = aircraft.getZ();
		if (kind == Kind.CABIN) {
			relative = true;
			attenuation = SoundInstance.Attenuation.NONE;
			x = y = z = 0;
		}
	}
}
