package io.github.boyutov.b2.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/**
 * A finished runway.
 *
 * @param start     middle of the near end, one block above the surface
 * @param direction direction in which the runway runs from {@code start}
 */
public record Runway(BlockPos start, Direction direction, int length, int width) {
	public static final Codec<Runway> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			BlockPos.CODEC.fieldOf("start").forGetter(Runway::start),
			Direction.CODEC.fieldOf("direction").forGetter(Runway::direction),
			Codec.INT.fieldOf("length").forGetter(Runway::length),
			Codec.INT.fieldOf("width").forGetter(Runway::width)).apply(instance, Runway::new));
	public static final StreamCodec<ByteBuf, Runway> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, Runway::start, Direction.STREAM_CODEC, Runway::direction,
			ByteBufCodecs.VAR_INT, Runway::length, ByteBufCodecs.VAR_INT, Runway::width, Runway::new);

	/** Threshold used when landing in the runway's own direction ({@code far = false}) or against it. */
	public double thresholdX(boolean far) {
		return start.getX() + 0.5 + (far ? direction.getStepX() * (length - 1) : 0);
	}

	public double thresholdZ(boolean far) {
		return start.getZ() + 0.5 + (far ? direction.getStepZ() * (length - 1) : 0);
	}

	public int stepX(boolean far) {
		return far ? -direction.getStepX() : direction.getStepX();
	}

	public int stepZ(boolean far) {
		return far ? -direction.getStepZ() : direction.getStepZ();
	}

	/** The painted number: the compass heading in tens of degrees, north is 36. */
	public static int number(int stepX, int stepZ) {
		return stepZ < 0 ? 36 : stepX > 0 ? 9 : stepZ > 0 ? 18 : 27;
	}

	/** Whether a point lies on the strip. */
	public boolean contains(Vec3 p) {
		double dx = p.x - thresholdX(false), dz = p.z - thresholdZ(false), along = dx * stepX(false) + dz * stepZ(false), across = Math.abs(dx * stepZ(false)) + Math.abs(dz * stepX(false));
		return along > -2 && along < length + 2 && across < width / 2.0 + 1 && Math.abs(p.y - start.getY()) < 2;
	}
}
