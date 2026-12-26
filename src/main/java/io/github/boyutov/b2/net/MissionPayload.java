package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * How the mission stands, for everybody who takes part in it.
 *
 * @param stage   number of the {@link io.github.boyutov.b2.world.Mission.Stage}, or -1 when there is no mission any more
 * @param hunters fighters in the air that are after somebody
 * @param guards  fighters that wait at the base
 * @param down    fighters shot down, of {@code fighters} in all
 * @param hull    how much of the aircraft came home, percent; only at the end, like the stars
 */
public record MissionPayload(int stage, int difficulty, boolean alarm, BlockPos base, BlockPos home, List<Target> targets, int fighters, int hunters, int guards, int down, int stars, int hull, int seconds) implements CustomPacketPayload {
	public static final MissionPayload NONE = new MissionPayload(-1, 0, false, BlockPos.ZERO, BlockPos.ZERO, List.of(), 0, 0, 0, 0, 0, 0, 0);
	public static final Type<MissionPayload> TYPE = new Type<>(B2Mod.id("mission"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MissionPayload> CODEC = CustomPacketPayload.codec(MissionPayload::write, MissionPayload::new);

	/** A building that has to be destroyed; its middle, near the roof. */
	public record Target(int kind, float x, float y, float z, boolean standing) {
	}

	private MissionPayload(RegistryFriendlyByteBuf b) {
		this(b.readByte(), b.readByte(), b.readBoolean(), b.readBlockPos(), b.readBlockPos(), readTargets(b), b.readByte(), b.readByte(), b.readByte(), b.readByte(), b.readByte(), b.readByte(), b.readVarInt());
	}

	private static List<Target> readTargets(RegistryFriendlyByteBuf b) {
		int n = Math.min(b.readVarInt(), 32);
		List<Target> list = new ArrayList<>(n);
		for (int i = 0; i < n; i++) list.add(new Target(b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readBoolean()));
		return list;
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeByte(stage);
		b.writeByte(difficulty);
		b.writeBoolean(alarm);
		b.writeBlockPos(base);
		b.writeBlockPos(home);
		b.writeVarInt(targets.size());
		for (Target t : targets) {
			b.writeByte(t.kind);
			b.writeFloat(t.x);
			b.writeFloat(t.y);
			b.writeFloat(t.z);
			b.writeBoolean(t.standing);
		}
		b.writeByte(fighters);
		b.writeByte(hunters);
		b.writeByte(guards);
		b.writeByte(down);
		b.writeByte(stars);
		b.writeByte(hull);
		b.writeVarInt(seconds);
	}

	@Override
	public Type<MissionPayload> type() {
		return TYPE;
	}
}
