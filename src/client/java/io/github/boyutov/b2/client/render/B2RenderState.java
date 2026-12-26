package io.github.boyutov.b2.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;

/** Everything one frame needs to know about an aircraft. */
public final class B2RenderState extends EntityRenderState {
	public Quaternionf attitude = new Quaternionf();
	public float gear, bay, hatch, aux, brake, pitch, roll, yaw, steering, wheels, launcherLeft, launcherRight, power, beacon, scorch, distance, chute;
	public int stores, rockets;
	public boolean manned, hidden, inside, landingLight, enemy;
	public GroundShadow shadow;
}
