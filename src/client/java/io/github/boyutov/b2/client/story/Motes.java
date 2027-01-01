package io.github.boyutov.b2.client.story;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** What hangs in the air around the camera: ash and sparks after the bombs, dust in the light of a hangar. */
final class Motes {
	private static final ParticleOptions EMBER = new DustParticleOptions(0xFF8A2E, 0.45F), DUST = new DustParticleOptions(0xE8D8B8, 0.28F);

	private Motes() {
	}

	static void tick(Minecraft game) {
		ClientLevel level = game.level;
		String air = Stage.air();
		if (level == null || air.isEmpty() || Stage.veil(1) > 0.98F || game.isPaused()) return;
		Vec3 eye = game.gameRenderer.getMainCamera().position();
		RandomSource r = level.random;
		boolean ash = air.equals("ash");
		for (int i = 0; i < (ash ? 14 : 5); i++) {
			double x = eye.x + (r.nextDouble() - 0.5) * 18, y = eye.y + (r.nextDouble() - 0.35) * 9, z = eye.z + (r.nextDouble() - 0.5) * 18;
			if (!level.getBlockState(BlockPos.containing(x, y, z)).isAir()) continue;
			if (!ash) level.addParticle(DUST, x, y, z, 0, 0, 0);
			else if (i < 11) level.addParticle(i % 2 == 0 ? ParticleTypes.ASH : ParticleTypes.WHITE_ASH, x, y + 2, z, 0, 0, 0);
			else level.addParticle(EMBER, x, y - 1, z, 0.02, 0.06, 0.01);
		}
	}
}
