package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What the pilot's game computed for this tick: the aircraft is flown by the client of its pilot, like a boat.
 *
 * @param gun where the cannon points: to the right (low 16 bits) and up (high 16 bits) of the nose, as slopes in 1/10000
 */
public record ControlPayload(int entity, double x, double y, double z, float vx, float vy, float vz, float qx, float qy, float qz, float qw,
		float power, float load, int flags, int sticks, float wheelImpact, float hullImpact, int hullPoint, int moves, int gun) implements CustomPacketPayload {
	public static final Type<ControlPayload> TYPE = new Type<>(B2Mod.id("control"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CODEC = CustomPacketPayload.codec(ControlPayload::write, ControlPayload::new);

	private ControlPayload(RegistryFriendlyByteBuf b) {
		this(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
				b.readFloat(), b.readFloat(), b.readInt(), b.readInt(), b.readFloat(), b.readFloat(), b.readByte(), b.readVarInt(), b.readInt());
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
		b.writeInt(gun);
	}

	/** The barrel moves no further than this from the nose, as a slope. */
	public static final double GUN_REACH = 0.09;

	/** Packs the direction of the cannon. */
	public static int gun(double right, double up) {
		return (int) Math.round(Math.clamp(right, -GUN_REACH, GUN_REACH) * 10000) & 0xFFFF | (int) Math.round(Math.clamp(up, -GUN_REACH, GUN_REACH) * 10000) << 16;
	}

	public boolean valid() {
		return Math.abs((short) gun) <= GUN_REACH * 10000 + 1 && Math.abs((short) (gun >> 16)) <= GUN_REACH * 10000 + 1 && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) && Float.isFinite(vx) && Float.isFinite(vy) && Float.isFinite(vz)
				&& Float.isFinite(power) && Float.isFinite(load) && Float.isFinite(wheelImpact) && Float.isFinite(hullImpact)
				&& Math.abs(qx * qx + qy * qy + qz * qz + qw * qw - 1) < 0.05F && vx * vx + vy * vy + vz * vz < 200 * 200;
	}

	@Override
	public Type<ControlPayload> type() {
		return TYPE;
	}
}
