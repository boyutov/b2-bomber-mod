package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** From how far away this player wants to see aircraft, blocks; 0 for no farther than the land. */
public record ViewPayload(int blocks) implements CustomPacketPayload {
	public static final Type<ViewPayload> TYPE = new Type<>(B2Mod.id("view"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ViewPayload> CODEC = CustomPacketPayload.codec(ViewPayload::write, ViewPayload::new);

	private ViewPayload(RegistryFriendlyByteBuf b) {
		this(b.readVarInt());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeVarInt(blocks);
	}

	@Override
	public Type<ViewPayload> type() {
		return TYPE;
	}
}
