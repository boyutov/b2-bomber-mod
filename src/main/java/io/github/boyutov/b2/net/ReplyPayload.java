package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What a player does in the story: he answers, wants a scene to end, or has done something that only his own game knows about. */
public record ReplyPayload(String kind, String what, int number) implements CustomPacketPayload {
	public static final String ANSWER = "answer", SKIP = "skip", DEED = "deed", AGAIN = "again", READY = "ready";
	public static final Type<ReplyPayload> TYPE = new Type<>(B2Mod.id("reply"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ReplyPayload> CODEC = CustomPacketPayload.codec(ReplyPayload::write, ReplyPayload::new);

	private ReplyPayload(RegistryFriendlyByteBuf b) {
		this(b.readUtf(16), b.readUtf(32), b.readVarInt());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeUtf(kind, 16);
		b.writeUtf(what, 32);
		b.writeVarInt(number);
	}

	@Override
	public Type<ReplyPayload> type() {
		return TYPE;
	}
}
