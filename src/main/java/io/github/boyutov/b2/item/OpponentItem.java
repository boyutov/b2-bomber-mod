package io.github.boyutov.b2.item;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.world.Land;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Puts a training opponent into the air in front of the player: a fighter for the pilot of a fighter, or when he crouches, otherwise a bomber. */
public class OpponentItem extends Item {
	public OpponentItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level world, Player player, InteractionHand hand) {
		if (!(world instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		double r = Math.toRadians(player.getYRot());
		boolean fighter = player.isSecondaryUseActive() || besideFighter(level, player);
		for (int distance = 130; distance >= 40; distance -= 30) {
			double x = player.getX() - Math.sin(r) * distance, z = player.getZ() + Math.cos(r) * distance;
			if (!LevelTerrain.loaded(level, Mth.floor(x), Mth.floor(z))) continue;
			double top = Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)), level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ()));
			B2Entity aircraft;
			if (fighter) {
				FighterEntity f = new FighterEntity(B2Registry.FIGHTER, level);
				f.instruct(1, p -> true);
				f.practise(new Vec3(player.getX(), top, player.getZ()), x, top + 100, z, player.getYRot() + 90);
				aircraft = f;
			} else {
				aircraft = new B2Entity(B2Registry.AIRCRAFT, level);
				aircraft.sendOff(x, top + 85, z, player.getYRot() + 90);
			}
			level.addFreshEntity(aircraft);
			Land.keepGoing(level, aircraft);
			player.displayClientMessage(Component.translatable("b2.message.opponent"), true);
			if (!player.getAbilities().instabuild) player.getItemInHand(hand).shrink(1);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.FAIL;
	}

	/** Sitting in a fighter, or standing nearer to one than to a bomber. */
	private static boolean besideFighter(ServerLevel level, Player player) {
		B2Entity best = player.getVehicle() instanceof B2Entity a ? a : null;
		if (best == null) for (B2Entity a : level.getEntitiesOfClass(B2Entity.class, player.getBoundingBox().inflate(70), a -> !a.has(B2Entity.OPPONENT))) if (best == null || a.distanceToSqr(player) < best.distanceToSqr(player)) best = a;
		return best instanceof JetEntity;
	}
}
