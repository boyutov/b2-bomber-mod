package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** A round has left a cannon: where, and how far it flies in a tick. For everybody but the pilot who fired it. */
public record ShotPayload(double x, double y, double z, float dx, float dy, float dz) implements CustomPacketPayload {
	public static final Type<ShotPayload> TYPE = new Type<>(B2Mod.id("shot"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ShotPayload> CODEC = CustomPacketPayload.codec(ShotPayload::write, ShotPayload::new);

	public ShotPayload(Vec3 at, Vec3 step) {
		this(at.x, at.y, at.z, (float) step.x, (float) step.y, (float) step.z);
	}

	private ShotPayload(RegistryFriendlyByteBuf b) {
		this(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeDouble(x);
		b.writeDouble(y);
		b.writeDouble(z);
		b.writeFloat(dx);
		b.writeFloat(dy);
		b.writeFloat(dz);
	}

	@Override
	public Type<ShotPayload> type() {
		return TYPE;
	}
}
