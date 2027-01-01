package io.github.boyutov.b2.client.land;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.nio.ByteBuffer;
import java.util.Arrays;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import org.lwjgl.system.MemoryUtil;

/**
 * Marks what the game draws itself, so that the far land leaves it out. One point of the texture is one chunk, and each of its 32 bits is a section of it:
 * while the ground of a chunk is not ready yet, but its trees are, the ground is still drawn from here.
 */
final class Mask {
	static final int SIZE = 256, BITS = 32;
	/** Chunks around the camera that are left to the game alone when somebody stands among what is in them. */
	private static final int NEAR = 2;
	/** The game draws a circle of chunks around the player, VulkanMod a square. */
	private static final boolean ROUND = !FabricLoader.getInstance().isModLoaded("vulkanmod");
	/** Lowest and highest section with something on the surface of a chunk. */
	private final Long2IntOpenHashMap surface = new Long2IntOpenHashMap();
	private final int[] cells = new int[SIZE * SIZE], next = new int[SIZE * SIZE];
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	/** The lowest section of the world, and how many sections share a bit in very high worlds. */
	final int bottom, share;
	private GpuTexture texture;
	private GpuTextureView view;
	private boolean fresh = true;

	Mask(ClientLevel level) {
		bottom = level.getMinSectionY();
		share = Math.max(1, (level.getSectionsCount() + BITS - 1) / BITS);
	}

	/** Between these heights there is something to see. */
	void surface(int chunkX, int chunkZ, int lowest, int highest) { surface.put(ChunkPos.asLong(chunkX, chunkZ), bit(lowest >> 4) << 16 | bit(highest >> 4)); }

	private int bit(int section) { return Math.max(0, Math.min(BITS - 1, (section - bottom) / share)); }

	void forget(int chunkX, int chunkZ) { surface.remove(ChunkPos.asLong(chunkX, chunkZ)); }

	/**
	 * @param section of the camera
	 * @param chunks that the player has chosen to see; the game leaves out what is further below him as well
	 */
	void update(LevelRenderer renderer, int chunkX, int section, int chunkZ, int chunks) {
		Arrays.fill(next, 0);
		for (int z = chunkZ - chunks; z <= chunkZ + chunks; z++) {
			for (int x = chunkX - chunks; x <= chunkX + chunks; x++) {
				// a chunk may still be ready and yet be too far away to be drawn
				if (ROUND && !ChunkTrackingView.isInViewDistance(chunkX, chunkZ, chunks, x, z)) continue;
				int range = surface.getOrDefault(ChunkPos.asLong(x, z), -1);
				if (range == -1) continue;
				boolean above = section >= ((range & 0xFFFF) + 1) * share + bottom, beside = Math.max(Math.abs(x - chunkX), Math.abs(z - chunkZ)) <= NEAR;
				// between walls and hills nobody wants to have a rough block right in front of his eyes: better a gap until the game is ready
				next[(z & SIZE - 1) * SIZE + (x & SIZE - 1)] = beside && !above ? -1 : drawn(renderer, x, z, range >> 16, range & 0xFFFF, section, chunks, above);
			}
		}
		if (!fresh && Arrays.equals(cells, next)) return;
		System.arraycopy(next, 0, cells, 0, cells.length);
		fresh = false;
		if (texture == null) {
			texture = RenderSystem.getDevice().createTexture("Chunks drawn by the game", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, SIZE, SIZE, 1, 1);
			view = RenderSystem.getDevice().createTextureView(texture);
		}
		ByteBuffer data = MemoryUtil.memAlloc(cells.length * 4);
		data.asIntBuffer().put(cells);
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, NativeImage.Format.RGBA, 0, 0, 0, 0, SIZE, SIZE);
		MemoryUtil.memFree(data);
	}

	/**
	 * What is not ready between the lowest and the highest point of the surface stays open. Above and below there is nothing to see. The game leaves out
	 * what is too far below the camera: seen from above, a chunk without its lower half is of no use, but not from a tower that stands in it.
	 */
	private int drawn(LevelRenderer renderer, int x, int z, int lowest, int highest, int camera, int chunks, boolean above) {
		int open = 0;
		boolean some = false;
		for (int section = lowest * share + bottom; section < (highest + 1) * share + bottom; section++) {
			if (renderer.isSectionCompiledAndVisible(at.set(x * 16 + 8, section * 16 + 8, z * 16 + 8))) some = true;
			// it will never come
			else if (above && Math.abs(section - camera) > chunks) return 0;
			else open |= 1 << (section - bottom) / share;
		}
		return some ? ~open : 0;
	}

	/** Whether the game draws the whole of a square of chunks. */
	boolean covers(int minX, int minZ, int width) {
		int count = width / 16, x0 = minX >> 4, z0 = minZ >> 4;
		for (int z = z0; z < z0 + count; z++) for (int x = x0; x < x0 + count; x++) if (cells[(z & SIZE - 1) * SIZE + (x & SIZE - 1)] != -1) return false;
		return true;
	}

	GpuTextureView view() { return view; }

	void close() {
		if (view != null) view.close();
		if (texture != null) texture.close();
		view = null;
		texture = null;
	}
}
