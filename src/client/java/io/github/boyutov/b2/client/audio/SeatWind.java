package io.github.boyutov.b2.client.audio;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.ParachuteEntity;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** The wind that the pilot hears after he has left the aircraft: the faster he falls, the louder. */
final class SeatWind extends AbstractTickableSoundInstance {
	private final ParachuteEntity seat;

	SeatWind(ParachuteEntity seat) {
		super(B2Registry.sound("wind"), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.seat = seat;
		looping = true;
		delay = 0;
		volume = 0.001F;
		relative = true;
		attenuation = Attenuation.NONE;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		if (seat.isRemoved() || seat.getPassengers().isEmpty()) {
			volume -= 0.06F;
			if (volume <= 0.001F) stop();
			return;
		}
		volume += (Mth.clamp((seat.speed - 6) / 26, 0.03F, 0.8F) - volume) * 0.2F;
		pitch = 0.7F + Mth.clamp(seat.speed / 80, 0, 0.5F);
	}
}
