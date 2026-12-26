package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** The picture and the sound of an explosion; the damage is done by the server. */
public record BlastPayload(int kind, double x, double y, double z, float scale, float vx, float vy, float vz) implements CustomPacketPayload {
	public static final int BOMB = 0;
	public static final int CRASH = 1;
	public static final int SECONDARY = 2;
	/** A small burst in the air: an engine or a part of the wing gives way. */
	public static final int BURST = 3;
	public static final int EJECT = 4;
	/** A rocket hits an aircraft. */
	public static final int ROCKET = 5;
	/** A shot from the ground bursts here after {@code scale} seconds; the velocity is the way back to the gun. */
	public static final int FLAK = 6;
	/** A column of smoke that stands for a minute or two. */
	public static final int PLUME = 7;
	/** A round of a cannon hits an aircraft. */
	public static final int STRIKE = 8;
	public static final Type<BlastPayload> TYPE = new Type<>(B2Mod.id("blast"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BlastPayload> CODEC = CustomPacketPayload.codec(BlastPayload::write, BlastPayload::new);

	public BlastPayload(int kind, Vec3 pos, float scale, Vec3 velocity) {
		this(kind, pos.x, pos.y, pos.z, scale, (float) velocity.x, (float) velocity.y, (float) velocity.z);
	}

	private BlastPayload(RegistryFriendlyByteBuf b) {
		this(b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeByte(kind);
		b.writeDouble(x);
		b.writeDouble(y);
		b.writeDouble(z);
		b.writeFloat(scale);
		b.writeFloat(vx);
		b.writeFloat(vy);
		b.writeFloat(vz);
	}

	@Override
	public Type<BlastPayload> type() {
		return TYPE;
	}
}
