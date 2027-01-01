package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.CameraRig;
import io.github.boyutov.b2.client.Sight;
import io.github.boyutov.b2.client.story.Director;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the camera into the cockpit, behind the aircraft or into the targeting pod. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	@Final
	private Quaternionf rotation;
	@Shadow
	@Final
	private Vector3f forwards;
	@Shadow
	@Final
	private Vector3f up;
	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	private boolean detached;
	@Shadow
	private float yRot;
	@Shadow
	private float xRot;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "setup", at = @At("TAIL"))
	private void b2$fly(Level level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo info) {
		CameraRig.Shot scene = Director.now(partial), shot = scene != null ? scene : CameraRig.shot(entity, detached, mirrored, yRot, xRot, partial, false);
		// in a scene the player sees himself as well
		if (scene != null) this.detached = true;
		float yaw = CameraRig.tremble(0), pitch = CameraRig.tremble(1);
		if (shot == null) {
			// an explosion nearby shakes everyone, not only the crew
			if (yaw != 0) setRotation(yRot + yaw * 0.6F, xRot + pitch * 0.6F);
			return;
		}
		float calm = (scene != null ? 0.3F : Sight.active() ? 0.12F : 1) * Mth.DEG_TO_RAD;
		Quaternionf turn = shot.turn().rotateY(-yaw * calm).rotateX(-pitch * calm);
		turn.transform(forwards.set(0, 0, -1));
		// the two angles are only an approximation: they know nothing of bank
		setRotation((float) Mth.atan2(-forwards.x, forwards.z) * Mth.RAD_TO_DEG, (float) -Math.asin(Mth.clamp(forwards.y, -1, 1)) * Mth.RAD_TO_DEG);
		rotation.set(turn);
		turn.transform(forwards.set(0, 0, -1));
		turn.transform(up.set(0, 1, 0));
		turn.transform(left.set(-1, 0, 0));
		setPosition(shot.at());
	}
}
