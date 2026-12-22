package io.github.boyutov.b2.item;

import io.github.boyutov.b2.world.RunwayBuilder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** First click: survey the ground ahead and show the outline. Second click at the same place: build. */
public class RunwayKitItem extends Item {
	public RunwayKitItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level && context.getPlayer() instanceof ServerPlayer player) {
			if (RunwayBuilder.use(level, player, context.getClickedPos()) && !player.getAbilities().instabuild) context.getItemInHand().shrink(1);
		}
		return InteractionResult.SUCCESS;
	}
}
