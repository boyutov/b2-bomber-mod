package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Something only the server knows and the cockpit voice should report, such as a hit. */
public record VoicePayload(String line, int count) implements CustomPacketPayload {
	public static final Type<VoicePayload> TYPE = new Type<>(B2Mod.id("voice"));
	public static final StreamCodec<RegistryFriendlyByteBuf, VoicePayload> CODEC = CustomPacketPayload.codec(VoicePayload::write, VoicePayload::new);

	/** Not a line of the voice but the mark of a hit: 0 for a hit, 1 for the last one. */
	public static final String STRIKE = "strike";

	private VoicePayload(RegistryFriendlyByteBuf b) {
		this(b.readUtf(64), b.readVarInt());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeUtf(line, 64);
		b.writeVarInt(count);
	}

	@Override
	public Type<VoicePayload> type() {
		return TYPE;
	}
}
