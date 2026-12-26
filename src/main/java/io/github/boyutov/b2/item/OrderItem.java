package io.github.boyutov.b2.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** The order for a mission: opens like a letter. */
public class OrderItem extends Item {
	/** Shows the order on the screen; set by the client part of the mod. */
	public static Runnable reader = () -> { };

	public OrderItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide() && player.isLocalPlayer()) reader.run();
		return InteractionResult.SUCCESS;
	}
}
