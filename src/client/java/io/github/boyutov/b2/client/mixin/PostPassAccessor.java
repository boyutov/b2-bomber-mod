package io.github.boyutov.b2.client.mixin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.PostPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PostPass.class)
public interface PostPassAccessor {
	@Accessor("customUniforms")
	Map<String, GpuBuffer> b2$uniforms();

	@Accessor("inputs")
	List<PostPass.Input> b2$inputs();

	@Mutable
	@Accessor("inputs")
	void b2$inputs(List<PostPass.Input> inputs);
}
