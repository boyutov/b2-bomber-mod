package io.github.boyutov.b2.entity;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Something that carries people along with all its turns: an aircraft, or the scenery of a scene. Its axes: x to the right, y up, z to the back. */
public interface Stand {
	Vec3 toWorld(double x, double y, double z, float partial);

	Quaternionf attitude(float partial);
}
