package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the story wants a player to see and hear: a spoken line, a question, a goal, a move of the camera. What belongs to it depends on the kind. */
public record CuePayload(String kind, CompoundTag data) implements CustomPacketPayload {
	public static final Type<CuePayload> TYPE = new Type<>(B2Mod.id("cue"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CuePayload> CODEC = CustomPacketPayload.codec(CuePayload::write, CuePayload::read);

	private static CuePayload read(RegistryFriendlyByteBuf b) {
		String kind = b.readUtf(32);
		CompoundTag data = b.readNbt();
		return new CuePayload(kind, data == null ? new CompoundTag() : data);
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeUtf(kind, 32);
		b.writeNbt(data);
	}

	@Override
	public Type<CuePayload> type() {
		return TYPE;
	}
}
