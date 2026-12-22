package io.github.boyutov.b2.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import org.joml.Quaternionf;

/** Hands the attitude of the aircraft to the renderer of the people inside it. */
public final class CrewTilt {
	public static final RenderStateDataKey<Quaternionf> KEY = RenderStateDataKey.create(() -> "b2 attitude");
	/** The seats are given by the eyes, so the bodies turn about them. */
	public static final float EYES = 1.62F;

	private CrewTilt() {
	}
}
