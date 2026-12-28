package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Mod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** One-off actions of a player: climb aboard, drop a bomb at a locked entity, at a locked place or without guidance, and the moves of the air combat. */
public record ActionPayload(int action, int target, double x, double y, double z) implements CustomPacketPayload {
	public static final int BOARD = 0;
	public static final int DROP = 1;
	public static final int DROP_AT_ENTITY = 2;
	public static final int DROP_AT_POINT = 3;
	/** A rocket after an entity, or straight on when {@code target} is -1; and one at a place on the ground. */
	public static final int ROCKET = 4, ROCKET_AT_POINT = 11;
	public static final int DECOYS = 5;
	/** The player has another aircraft in his sight: its pilot gets a warning. */
	public static final int AIMED = 6;
	/** The order in the hand of the player is signed ({@code target}: difficulty), torn up, or handed in before everything is destroyed. */
	public static final int ORDER = 7;
	public static final int CANCEL_ORDER = 8;
	public static final int HAND_IN = 9;
	/** A sign for the pilots nearby ({@code target}: which one). */
	public static final int SIGN = 10;
	public static final int WINGS = 0, NOSE = 1, WHEELS = 2;
	public static final Type<ActionPayload> TYPE = new Type<>(B2Mod.id("action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = CustomPacketPayload.codec(ActionPayload::write, ActionPayload::new);

	private ActionPayload(RegistryFriendlyByteBuf b) {
		this(b.readByte(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble());
	}

	private void write(RegistryFriendlyByteBuf b) {
		b.writeByte(action);
		b.writeVarInt(target);
		b.writeDouble(x);
		b.writeDouble(y);
		b.writeDouble(z);
	}

	@Override
	public Type<ActionPayload> type() {
		return TYPE;
	}
}
