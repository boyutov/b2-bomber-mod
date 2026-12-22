package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the pilot's game computed for this tick: the aircraft is flown by the client of its pilot, like a boat. */
public record ControlPayload(int entity, double x, double y, double z, float vx, float vy, float vz, float qx, float qy, float qz, float qw,
		float power, float load, int flags, int sticks, float wheelImpact, float hullImpact, int hullPoint, int moves) implements CustomPacketPayload {
	public static final Type<ControlPayload> TYPE = new Type<>(B2Mod.id("control"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CODEC = CustomPacketPayload.codec(ControlPayload::write, ControlPayload::new);

	private ControlPayload(RegistryFriendlyByteBuf b) {
		this(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
				b.readFloat(), b.readFloat(), b.readInt(), b.readInt(), b.readFloat(), b.readFloat(), b.readByte(), b.readVarInt());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeVarInt(entity);
		b.writeDouble(x);
		b.writeDouble(y);
		b.writeDouble(z);
		b.writeFloat(vx);
		b.writeFloat(vy);
		b.writeFloat(vz);
		b.writeFloat(qx);
		b.writeFloat(qy);
		b.writeFloat(qz);
		b.writeFloat(qw);
		b.writeFloat(power);
		b.writeFloat(load);
		b.writeInt(flags);
		b.writeInt(sticks);
		b.writeFloat(wheelImpact);
		b.writeFloat(hullImpact);
		b.writeByte(hullPoint);
		b.writeVarInt(moves);
	}

	public boolean valid() {
		return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) && Float.isFinite(vx) && Float.isFinite(vy) && Float.isFinite(vz)
				&& Float.isFinite(power) && Float.isFinite(load) && Float.isFinite(wheelImpact) && Float.isFinite(hullImpact)
				&& Math.abs(qx * qx + qy * qy + qz * qz + qw * qw - 1) < 0.05F && vx * vx + vy * vy + vz * vz < 200 * 200;
	}

	@Override
	public Type<ControlPayload> type() {
		return TYPE;
	}
}
