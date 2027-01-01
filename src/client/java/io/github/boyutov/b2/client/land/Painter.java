package io.github.boyutov.b2.client.land;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.boyutov.b2.B2Mod;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Draws the far land after the chunks of the game, so that everything hidden by them is not even touched. */
final class Painter {
	/** Near pieces look up in the mask which chunks to leave out; far ones do not have to. */
	private static final RenderPipeline NEAR = RenderPipelines.register(pipeline("near").withSampler("Sampler0").withShaderDefine("MASKED").build());
	private static final RenderPipeline FAR = RenderPipelines.register(pipeline("far").build());

	private Painter() {
	}

	private static RenderPipeline.Builder pipeline(String name) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(B2Mod.id("pipeline/land_" + name)).withVertexShader(B2Mod.id("core/land")).withFragmentShader(B2Mod.id("core/land"))
				.withSampler("Sampler2").withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS);
	}

	/** The pipelines have to be known before the game compiles its shaders. */
	static void prepare() {
	}

	/**
	 * @param masked how far from the player there may be chunks of the game
	 * @param sight behind this distance everything is hidden by the haze
	 */
	static void draw(Horizon horizon, Mask mask, Vec3 camera, double masked, double sight) {
		List<Node> nodes = new ArrayList<>();
		int split = 0, most = 0;
		for (Node node : horizon.drawn()) {
			double distance = node.distance(camera.x, camera.z);
			if (distance > sight) break;
			boolean close = distance < masked;
			if (close && mask.covers((int) node.minX(), (int) node.minZ(), node.width())) continue;
			nodes.add(node);
			if (close) split = nodes.size();
			most = Math.max(most, node.mesh.indices);
		}
		if (nodes.isEmpty()) return;
		DynamicUniforms.Transform[] places = new DynamicUniforms.Transform[nodes.size()];
		Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());
		Vector4f white = new Vector4f(1, 1, 1, 1);
		for (int i = 0; i < places.length; i++) {
			Node node = nodes.get(i);
			Vector3f offset = new Vector3f((float) (node.minX() - camera.x), (float) -camera.y, (float) (node.minZ() - camera.z));
			// the shader needs the place in the world as well, as far as the mask can tell places apart, and the size of a bit of the mask
			Matrix4f place = new Matrix4f().setTranslation((float) Math.floorMod((long) node.minX(), Mask.SIZE * 16L), mask.bottom * 16, (float) Math.floorMod((long) node.minZ(), Mask.SIZE * 16L)).m33(mask.share * 16);
			places[i] = new DynamicUniforms.Transform(view, white, offset, place);
		}
		GpuBufferSlice[] slices = RenderSystem.getDynamicUniforms().writeTransforms(places);
		RenderSystem.AutoStorageIndexBuffer order = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		GpuBuffer indices = order.getBuffer(most);
		Minecraft minecraft = Minecraft.getInstance();
		RenderTarget target = minecraft.getMainRenderTarget();
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Far land", target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			for (int i = 0; i < places.length; i++) {
				if (i == 0 || i == split) {
					pass.setPipeline(i < split ? NEAR : FAR);
					RenderSystem.bindDefaultUniforms(pass);
					pass.bindTexture("Sampler2", minecraft.gameRenderer.lightTexture().getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
					if (i < split) pass.bindTexture("Sampler0", mask.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
					pass.setIndexBuffer(indices, order.type());
				}
				Mesh mesh = nodes.get(i).mesh;
				pass.setUniform("DynamicTransforms", slices[i]);
				pass.setVertexBuffer(0, mesh.buffer);
				int facing = nodes.get(i).facing(camera.x, camera.z);
				for (int group = 0; group < 5; group++) {
					if ((facing >> group & 1) == 0) continue;
					int first = mesh.groups[group];
					while (group < 4 && (facing >> group + 1 & 1) != 0) group++;
					int count = mesh.groups[group + 1] - first;
					if (count > 0) pass.drawIndexed(0, first * 6, count * 6, 1);
				}
			}
		}
	}
}
