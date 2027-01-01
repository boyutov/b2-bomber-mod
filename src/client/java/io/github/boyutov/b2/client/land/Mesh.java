package io.github.boyutov.b2.client.land;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.system.MemoryUtil;

/** The faces of a piece in the memory of the graphics card. */
final class Mesh {
	final GpuBuffer buffer;
	final int indices;
	/** See {@link Mesher.Shape}. */
	final int[] groups;
	final boolean edged;
	/** Lowest and highest point, and the share of the piece about which something is known. */
	final float lowest, highest, filled;

	private Mesh(GpuBuffer buffer, Mesher.Shape shape) {
		this.buffer = buffer;
		groups = shape.groups();
		indices = groups[5] * 6;
		edged = shape.edged();
		lowest = shape.lowest();
		highest = shape.highest();
		filled = shape.filled();
	}

	/** Takes the shape over and frees it. */
	static Mesh of(Mesher.Shape shape) {
		if (shape.data() == null) return new Mesh(null, shape);
		GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "Far land", GpuBuffer.USAGE_VERTEX, shape.data());
		MemoryUtil.memFree(shape.data());
		return new Mesh(buffer, shape);
	}

	void close() {
		if (buffer != null) buffer.close();
	}
}
