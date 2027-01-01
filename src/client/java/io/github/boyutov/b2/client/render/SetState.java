package io.github.boyutov.b2.client.render;

import io.github.boyutov.b2.entity.SetEntity;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;

/** One frame of a scenery. */
public final class SetState extends EntityRenderState {
	public SetEntity.Kind kind = SetEntity.Kind.CABIN;
	public int state;
	/** Ticks since the state has changed, how bright the lamps burn, how much rain runs over the windows. */
	public float since, current = 1, rain;
	public Quaternionf turn = new Quaternionf();
}
