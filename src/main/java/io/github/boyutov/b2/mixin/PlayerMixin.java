package io.github.boyutov.b2.mixin;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** On the ground the sneak key opens the hatch at once; in the air it has to be held to eject. */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Unique
	private int b2$held;

	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void b2$holdToEject(CallbackInfoReturnable<Boolean> info) {
		Player self = (Player) (Object) this;
		if (self.getVehicle() instanceof B2Entity aircraft) {
			b2$held = self.isShiftKeyDown() ? b2$held + 1 : 0;
			info.setReturnValue(b2$held > 0 && aircraft.mayLeave(b2$held));
		} else if (self.getVehicle() instanceof ParachuteEntity) {
			info.setReturnValue(false);
		}
	}
}
