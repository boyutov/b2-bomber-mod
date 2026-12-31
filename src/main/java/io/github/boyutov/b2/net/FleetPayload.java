package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The aircraft that this player has left standing somewhere in the world in which he is. */
public record FleetPayload(List<Craft> crafts) implements CustomPacketPayload {
	public static final int LIMIT = 32;
	public static final Type<FleetPayload> TYPE = new Type<>(B2Mod.id("fleet"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FleetPayload> CODEC = CustomPacketPayload.codec(FleetPayload::write, FleetPayload::new);

	/** @param kind as in {@link io.github.boyutov.b2.world.Parked#kind} */
	public record Craft(int kind, BlockPos at) {
	}

	private FleetPayload(RegistryFriendlyByteBuf b) {
		this(read(b));
	}

	private static List<Craft> read(RegistryFriendlyByteBuf b) {
		int n = Math.min(b.readVarInt(), LIMIT);
		List<Craft> list = new ArrayList<>(n);
		for (int i = 0; i < n; i++) list.add(new Craft(b.readByte(), b.readBlockPos()));
		return list;
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeVarInt(crafts.size());
		for (Craft c : crafts) {
			b.writeByte(c.kind);
			b.writeBlockPos(c.at);
		}
	}

	@Override
	public Type<FleetPayload> type() {
		return TYPE;
	}
}
