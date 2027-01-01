package io.github.boyutov.b2.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.boyutov.b2.client.Keys;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The game gives a key to everything that is bound to it. In an aircraft a key that raises the wheels must not do something else as well. */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
	@Unique
	private static final String B2_EVERYBODY = "Lnet/minecraft/client/KeyMapping;forAllKeyMappings(Lcom/mojang/blaze3d/platform/InputConstants$Key;Ljava/util/function/Consumer;)V";

	@WrapOperation(method = "click", at = @At(value = "INVOKE", target = B2_EVERYBODY))
	private static void b2$click(InputConstants.Key key, Consumer<KeyMapping> act, Operation<Void> all) {
		all.call(key, b2$choose(key, act));
	}

	/** A key that is let go is let go for everybody. */
	@WrapOperation(method = "set", at = @At(value = "INVOKE", target = B2_EVERYBODY))
	private static void b2$press(InputConstants.Key key, Consumer<KeyMapping> act, Operation<Void> all, @Local(argsOnly = true) boolean down) {
		all.call(key, down ? b2$choose(key, act) : act);
	}

	@Unique
	private static Consumer<KeyMapping> b2$choose(InputConstants.Key key, Consumer<KeyMapping> act) {
		if (!Keys.first(key)) return act;
		return k -> {
			if (Keys.flies(k)) act.accept(k);
		};
	}
}
