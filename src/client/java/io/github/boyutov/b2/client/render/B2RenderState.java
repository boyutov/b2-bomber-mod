package io.github.boyutov.b2.client.render;

import io.github.boyutov.b2.client.model.JetModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;

/** Everything one frame needs to know about an aircraft. */
public final class B2RenderState extends EntityRenderState {
	public Quaternionf attitude = new Quaternionf();
	/** The model of a fighter; the bomber has its own renderer. */
	public JetModel model;
	public float gear, bay, aft, flank, alpha, hatch, aux, brake, pitch, roll, yaw, steering, wheels, launcherLeft, launcherRight, power, beacon, scorch, distance, chute;
	public int stores, rockets;
	/** Where rockets and bombs hang, and whether that is inside. */
	public double[][] rails, pylons;
	public boolean manned, hidden, inside, landingLight, enemy, internal;
	public GroundShadow shadow;
}
