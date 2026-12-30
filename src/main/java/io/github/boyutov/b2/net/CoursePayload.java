package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** How high the land on the course of an aircraft is, for its pilot: chunks and the height of the ground in each of them. */
public record CoursePayload(long[] chunks, int[] heights) implements CustomPacketPayload {
	/** Chunks in one message at most. */
	public static final int LIMIT = 64;
	public static final Type<CoursePayload> TYPE = new Type<>(B2Mod.id("course"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CoursePayload> CODEC = CustomPacketPayload.codec(CoursePayload::write, CoursePayload::read);

	private static CoursePayload read(RegistryFriendlyByteBuf b) {
		int n = Math.min(b.readVarInt(), LIMIT);
		long[] chunks = new long[n];
		int[] heights = new int[n];
		for (int i = 0; i < n; i++) {
			chunks[i] = b.readLong();
			heights[i] = b.readShort();
		}
		return new CoursePayload(chunks, heights);
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeVarInt(chunks.length);
		for (int i = 0; i < chunks.length; i++) {
			b.writeLong(chunks[i]);
			b.writeShort(heights[i]);
		}
	}

	@Override
	public Type<CoursePayload> type() {
		return TYPE;
	}
}
