package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Everything the radar sees; the server scans, because it knows about creatures the player's game does not. */
public record RadarPayload(List<Contact> contacts) implements CustomPacketPayload {
	public static final int LIMIT = 80;
	public static final int PLAYER = 0;
	public static final int HOSTILE = 1;
	public static final int NEUTRAL = 2;
	public static final int AIRCRAFT = 3;
	/** An aircraft flown by the enemy. */
	public static final int FIGHTER = 4;
	/** The fighter of a player. */
	public static final int JET = 5;
	public static final Type<RadarPayload> TYPE = new Type<>(B2Mod.id("radar"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RadarPayload> CODEC = CustomPacketPayload.codec(RadarPayload::write, RadarPayload::new);

	public record Contact(int id, int kind, float x, float y, float z, float yaw) {
		public boolean flies() {
			return kind >= AIRCRAFT;
		}

		public double distance(Vec3 from) {
			return from.distanceTo(new Vec3(x, y, z));
		}
	}

	private RadarPayload(RegistryFriendlyByteBuf b) {
		this(readContacts(b));
	}

	private static List<Contact> readContacts(RegistryFriendlyByteBuf b) {
		int n = Math.min(b.readVarInt(), LIMIT);
		List<Contact> list = new ArrayList<>(n);
		for (int i = 0; i < n; i++) list.add(new Contact(b.readVarInt(), b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), Mth.unpackDegrees(b.readByte())));
		return list;
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeVarInt(contacts.size());
		for (Contact c : contacts) {
			b.writeVarInt(c.id);
			b.writeByte(c.kind);
			b.writeFloat(c.x);
			b.writeFloat(c.y);
			b.writeFloat(c.z);
			b.writeByte(Mth.packDegrees(c.yaw));
		}
	}

	@Override
	public Type<RadarPayload> type() {
		return TYPE;
	}
}
