package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.boyutov.b2.client.Far;
import io.github.boyutov.b2.entity.B2Entity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Draws something that may be far beyond the loaded land. */
abstract class FarRenderer<T extends Entity, S extends EntityRenderState> extends EntityRenderer<T, S> {
	FarRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	/** Only the view counts. Mods that draw the land in their own way leave out what is not in a piece of it that they see, and far away there is none. */
	@Override
	public boolean shouldRender(T e, Frustum frustum, double x, double y, double z) {
		return e.shouldRender(x, y, z) && frustum.isVisible(getBoundingBoxForCulling(e).inflate(0.5));
	}

	/**
	 * Goes to the axes of an aircraft. A distant one is drawn a little larger, and thicker where it would be too thin to be seen: most of them are
	 * seen from the side, and that is where they are flat.
	 *
	 * @param size wingspan, height of the body and length, blocks
	 */
	static void enter(B2RenderState s, PoseStack stack, CameraRenderState camera, Vector3fc size) {
		stack.translate(0, s.root, 0);
		if (s.distance > 300) {
			Quaternionf body = new Quaternionf(s.attitude).conjugate();
			float wide = Far.thicken(s.distance, s.grow * seen(body, camera, new Vector3f(1, 0, 0), size)), high = Far.thicken(s.distance, s.grow * seen(body, camera, new Vector3f(0, 1, 0), size));
			if (wide > 1 || high > 1) {
				stack.mulPose(camera.orientation);
				stack.scale(wide, high, 1);
				stack.mulPose(new Quaternionf(camera.orientation).conjugate());
			}
			stack.scale(s.grow, s.grow, s.grow);
		}
		stack.translate(0, B2Entity.CG - s.root, 0);
		stack.mulPose(s.attitude);
		stack.translate(0, -B2Entity.CG, 0);
	}

	/** Size of an aircraft along an axis of the screen. */
	private static float seen(Quaternionf body, CameraRenderState camera, Vector3f axis, Vector3fc size) {
		body.transform(camera.orientation.transform(axis));
		// the wings are thin, so a tilted aircraft is not as large as a box would be
		return Math.max(Math.abs(axis.y) * size.y(), Math.max(Math.abs(axis.x) * size.x(), Math.abs(axis.z) * size.z()) * 0.6F);
	}

	/** Light of the sky on something in the air. Above land that has not arrived yet the game knows of none, and the aircraft would be black. */
	@Override
	protected int getSkyLightLevel(T e, BlockPos at) {
		int known = super.getSkyLightLevel(e, at);
		return known < 15 && e.level().dimensionType().hasSkyLight() && at.getY() > e.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) ? 15 : known;
	}
}
