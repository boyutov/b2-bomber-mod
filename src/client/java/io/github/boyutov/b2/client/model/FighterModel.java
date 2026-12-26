package io.github.boyutov.b2.client.model;

import io.github.boyutov.b2.client.render.B2RenderState;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The BK-52, also in the hands of the enemy: legs, elevons, canopy and air brake. */
final class FighterModel extends JetModel {
	FighterModel() {
		super("fighter", new Vector3f(0, 2.66F, 10.3F), new Vector3f(-7.36F, 2.66F, 5.65F), new Vector3f(7.36F, 2.66F, 5.65F), new Vector3f(0, 2.66F, 10.4F));
	}

	@Override
	protected void scrap(Map<String, ObjMesh.Part> read) {
		ObjMesh.Part body = read.get("body");
		wreck.add(body.cut("nose", p -> p[2] < -2.6));
		wreck.add(body.cut("left", p -> p[2] >= -2.6 && p[0] < -1.7));
		wreck.add(body.cut("right", p -> p[2] >= -2.6 && p[0] > 1.7));
		wreck.add(body.cut("tail", p -> p[2] >= -2.6 && Math.abs(p[0]) <= 1.7));
		for (String name : new String[] {"gear_L", "elevon_R", "gear_nose", "elevon_L"}) wreck.add(read.get(name));
	}

	@Override
	protected Matrix4f pose(String name, B2RenderState s) {
		float fold = Mth.clamp(s.gear, 0, 1) * Mth.DEG_TO_RAD * 94;
		return switch (name) {
			case "glass", "canopy_glass", "marks" -> null;
			case "canopy" -> canopy(s);
			case "brake" -> s.brake <= 0 ? new Matrix4f() : about(0, 4.1F, -3.45F, 1, 0, 0, -48 * Mth.DEG_TO_RAD * smooth(s.brake));
			case "gear_nose" -> s.gear >= 1 ? null : about(0, 2.35F, -6.2F, 1, 0, 0, -fold);
			case "gear_L" -> s.gear >= 1 ? null : about(-1.45F, 2.4F, 1.6F, 1, 0, 0, fold);
			case "gear_R" -> s.gear >= 1 ? null : about(1.45F, 2.4F, 1.6F, 1, 0, 0, fold);
			// nose up: trailing edges up; roll right: right edge up, left edge down
			case "elevon_L" -> about(-1.75F, 2.811F, 5.96F, 5.25F, 0.147F, 0.185F, Mth.DEG_TO_RAD * (-s.pitch * 17 + s.roll * 19));
			case "elevon_R" -> about(1.75F, 2.811F, 5.96F, 5.25F, -0.147F, -0.185F, Mth.DEG_TO_RAD * (-s.pitch * 17 - s.roll * 19));
			default -> new Matrix4f();
		};
	}

	/** Hinged behind the seat. */
	@Override
	protected Matrix4f canopy(B2RenderState s) {
		return s.hatch <= 0 ? new Matrix4f() : about(0, 3.42F, -4.58F, 1, 0, 0, 40 * Mth.DEG_TO_RAD * smooth(s.hatch));
	}

	@Override
	protected Matrix4f hands(String name, B2RenderState s) {
		return switch (name) {
			case "stick" -> new Matrix4f().translate(0, 2.77F, -6.06F).rotateX(0.24F * s.pitch).rotateZ(-0.24F * s.roll).translate(0, -2.77F, 6.06F);
			case "throttle" -> about(-0.385F, 3.13F, -6.12F, 1, 0, 0, 0.42F - 0.84F * s.power);
			default -> new Matrix4f();
		};
	}

	@Override
	public void jet(int side, B2RenderState s, Vector3f at, Vector3f direction) {
		at.set(0.82F * side, 2.6F, 9.6F);
		direction.set(0, 0, 1);
	}
}
