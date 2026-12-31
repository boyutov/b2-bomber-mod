package io.github.boyutov.b2.item;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.flight.LevelTerrain;
import io.github.boyutov.b2.world.Runway;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Puts an aircraft on the ground, if there is room for its wings. On a runway it lines up by itself. */
public class B2Item extends Item {
	private final Function<Level, B2Entity> factory;
	private final String noRoom;

	/** @param noRoom text for a place that is too small */
	public B2Item(Properties properties, Function<Level, B2Entity> factory, String noRoom) {
		super(properties);
		this.factory = factory;
		this.noRoom = noRoom;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		if (level.isClientSide() || player == null) return InteractionResult.SUCCESS;
		BlockPos at = context.getClickedPos().relative(context.getClickedFace());
		double x = at.getX() + 0.5, z = at.getZ() + 0.5, y = context.getClickedPos().getY() + 1;
		float yaw = Math.round(player.getYRot() / 5F) * 5F;
		for (Runway runway : level.getAttachedOrElse(B2Registry.RUNWAYS, List.of())) {
			double dx = x - runway.thresholdX(false), dz = z - runway.thresholdZ(false);
			double along = dx * runway.stepX(false) + dz * runway.stepZ(false), across = Math.abs(dx * runway.stepZ(false)) + Math.abs(dz * runway.stepX(false));
			if (along < -2 || along > runway.length() + 2 || across > runway.width() / 2.0 + 1 || Math.abs(y - runway.start().getY()) > 2) continue;
			// line up with the runway in the direction the player looks, nose behind the threshold
			boolean far = -Math.sin(Math.toRadians(yaw)) * runway.stepX(false) + Math.cos(Math.toRadians(yaw)) * runway.stepZ(false) < 0;
			double run = Math.max(14, Math.min(runway.length() - 14, far ? runway.length() - along : along));
			x = runway.thresholdX(far) + runway.stepX(far) * run;
			z = runway.thresholdZ(far) + runway.stepZ(far) * run;
			y = runway.start().getY();
			yaw = (float) Math.toDegrees(Math.atan2(-runway.stepX(far), runway.stepZ(far)));
			break;
		}
		B2Entity aircraft = factory.apply(level);
		aircraft.place(x, y, z, yaw);
		LevelTerrain terrain = new LevelTerrain(level);
		for (double[] h : aircraft.flight.frame.hull) {
			var p = aircraft.toWorld(h[0], h[1] - 0.3, h[2]);
			if (terrain.solid(p.x, p.y, p.z)) {
				player.displayClientMessage(Component.translatable(noRoom), true);
				return InteractionResult.FAIL;
			}
		}
		aircraft.belongTo(player);
		level.addFreshEntity(aircraft);
		level.playSound(null, x, y, z, SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.7F, 0.6F);
		if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
		return InteractionResult.SUCCESS;
	}
}
