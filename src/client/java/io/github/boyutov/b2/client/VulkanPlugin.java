package io.github.boyutov.b2.client;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Changes to another mod are made only when this mod is there. */
public final class VulkanPlugin implements IMixinConfigPlugin {
	@Override
	public List<String> getMixins() {
		return FabricLoader.getInstance().isModLoaded("vulkanmod") ? List.of("ChunksMixin", "DepthMixin", "FormatMixin") : List.of();
	}

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		return true;
	}

	@Override
	public void onLoad(String name) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> mine, Set<String> others) {
	}

	@Override
	public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
	}

	@Override
	public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
	}
}
