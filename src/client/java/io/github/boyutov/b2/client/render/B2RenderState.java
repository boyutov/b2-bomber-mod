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
	/** By how much it is drawn larger than it is because it is so far away, and how strongly its lamps shine compared with the night. */
	public float grow = 1, glare = 1;
	/** Height above its lowest point from which it grows. */
	public float root;
	public int stores, rockets;
	/** Where rockets and bombs hang, and whether that is inside. */
	public double[][] rails, pylons;
	public boolean manned, hidden, inside, landingLight, enemy, internal;
	public GroundShadow shadow;
}
