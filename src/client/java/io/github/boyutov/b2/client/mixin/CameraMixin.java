package io.github.boyutov.b2.client.mixin;

import io.github.boyutov.b2.client.CameraRig;
import io.github.boyutov.b2.client.Sight;
import net.minecraft.client.Camera;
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
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "setup", at = @At("TAIL"))
	private void b2$fly(Level level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo info) {
		CameraRig.Shot shot = CameraRig.shot(entity, detached, mirrored, partial);
		float yaw = CameraRig.tremble(0), pitch = CameraRig.tremble(1);
		if (shot == null) {
			// an explosion nearby shakes everyone, not only the crew
			if (yaw != 0) setRotation(((Camera) (Object) this).yRot() + yaw * 0.6F, ((Camera) (Object) this).xRot() + pitch * 0.6F);
			return;
		}
		float calm = Sight.active() ? 0.12F : 1;
		setRotation(shot.yaw() + yaw * calm, shot.pitch() + pitch * calm);
		if (shot.roll() != 0) {
			rotation.rotateZ(shot.roll());
			rotation.transform(forwards.set(0, 0, -1));
			rotation.transform(up.set(0, 1, 0));
			rotation.transform(left.set(-1, 0, 0));
		}
		setPosition(shot.at());
	}
}
