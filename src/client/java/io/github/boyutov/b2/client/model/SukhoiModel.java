package io.github.boyutov.b2.client.model;

import io.github.boyutov.b2.client.render.B2RenderState;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The Su-57: all-moving tail, turning nozzles, root extensions that bend down, doors of the weapon bays, and a canopy that slides back. */
final class SukhoiModel extends JetModel {
	private static final float R = Mth.DEG_TO_RAD, CANT = 26 * R;

	SukhoiModel() {
		super("su57", new Vector3f(0, 2.6F, 7.9F), new Vector3f(-7.06F, 2.30F, 3.6F), new Vector3f(7.06F, 2.30F, 3.6F), new Vector3f(0, 2.37F, 8.68F));
	}

	@Override
	protected void scrap(Map<String, ObjMesh.Part> read) {
		ObjMesh.Part body = read.get("body");
		wreck.add(body.cut("nose", p -> p[2] < -3.4));
		wreck.add(body.cut("left", p -> p[2] >= -3.4 && p[0] < -2.2));
		wreck.add(body.cut("right", p -> p[2] >= -3.4 && p[0] > 2.2));
		wreck.add(body.cut("tail", p -> p[2] >= -3.4 && Math.abs(p[0]) <= 2.2));
		for (String name : new String[] {"gear_L", "fin_R", "stab_L", "nozzle_R", "stab_R"}) wreck.add(read.get(name));
	}

	@Override
	protected Matrix4f pose(String name, B2RenderState s) {
		int side = name.endsWith("_L") ? -1 : 1;
		float fold = Mth.clamp(s.gear, 0, 1) * R * 92, wheels = 1 - Mth.clamp(s.gear, 0, 1), brake = smooth(s.brake);
		return switch (name) {
			case "glass", "canopy_glass", "marks" -> null;
			case "canopy" -> canopy(s);
			case "gear_nose" -> s.gear >= 1 ? null : about(0, 1.95F, -5.16F, 1, 0, 0, -fold);
			case "gear_L", "gear_R" -> s.gear >= 1 ? null : about(side * 2.22F, 2.12F, 0.62F, 1, 0, 0, fold);
			case "pit" -> s.gear >= 1 ? null : new Matrix4f();
			case "hatch_L", "hatch_R" -> s.gear >= 1 ? null : about(side * 0.284F, 1.70F, -4.7F, 0, 0.0224F, 1, side * R * 88 * Math.min(1, wheels * 2.5F));
			case "well_L", "well_R" -> s.gear >= 1 ? null : about(side * 2.86F, 2.17F, 0, 0, 0, 1, -side * fold);
			// edges up are negative angles about the wing
			case "flap_L", "flap_R" -> about(side * 3.16F, 2.30F, 4.235F, 1.795F, 0, -0.324F * side, R * (22 * wheels + 24 * brake - 12 * s.pitch - side * 14 * s.roll));
			case "aileron_L", "aileron_R" -> about(side * 4.967F, 2.30F, 3.911F, 1.393F, 0, 0.223F * side, R * (-28 * brake - side * 20 * s.roll));
			case "stab_L", "stab_R" -> about(side * 2.6F, 2.285F, 6.2F, 1, 0, 0, R * (-s.pitch * 20 - side * s.roll * 11));
			case "fin_L", "fin_R" -> fin(side, s);
			case "levcon_L", "levcon_R" -> about(side * 1.163F, 2.40F, -3.996F, 1.499F, -0.05F * side, 0.883F * side, -R * (s.manned ? Mth.clamp(s.alpha * Mth.RAD_TO_DEG * 0.9F, 0, 30) : 22));
			case "nozzle_L", "nozzle_R" -> nozzle(side, s);
			case "bay0_L", "bay0_R" -> about(side * 0.47F, 1.745F, 0, 0, 0, 1, side * R * 88 * smooth(s.bay));
			case "bay1_L", "bay1_R" -> about(side * 0.47F, 1.80F, 0, 0, 0, 1, side * R * 88 * smooth(s.aft));
			case "side_L", "side_R" -> about(side * 3, 2.27F, 0, 0, 0, 1, side * R * 74 * smooth(s.flank));
			default -> new Matrix4f();
		};
	}

	/** The whole fin turns; with the brake both leading edges turn in. */
	private static Matrix4f fin(int side, B2RenderState s) {
		return about(side * 2.48F, 2.74F, 4.95F, side * Mth.sin(CANT), Mth.cos(CANT), 0, R * (s.yaw * 16 + side * 14 * smooth(s.brake)));
	}

	/** The nozzles move in planes that lean outwards, so that together they lift the nose and one against the other roll the aircraft. At rest they hang. */
	private static Matrix4f nozzle(int side, B2RenderState s) {
		float hang = s.manned || s.power > 0.02F ? 0 : 7;
		return about(side * 1.444F, 2.267F, 6.24F, Mth.cos(0.4F), side * Mth.sin(0.4F), 0, R * (Mth.clamp(-s.pitch * 15 - side * s.roll * 9, -16, 16) + hang));
	}

	/** Slides back and a little up. */
	@Override
	protected Matrix4f canopy(B2RenderState s) {
		float k = smooth(s.hatch), up = Math.min(1, s.hatch * 3);
		return k <= 0 ? new Matrix4f() : new Matrix4f().translate(0, 0.17F * smooth(up), 1.02F * k).mul(about(0, 3.4F, -5.7F, 1, 0, 0, 0.05F * k));
	}

	@Override
	protected Matrix4f hands(String name, B2RenderState s) {
		return switch (name) {
			case "stick" -> new Matrix4f().translate(0, 1.99F, -7.32F).rotateX(0.24F * s.pitch).rotateZ(-0.24F * s.roll).translate(0, -1.99F, 7.32F);
			case "throttle" -> about(-0.38F, 2.35F, -7.38F, 1, 0, 0, 0.42F - 0.84F * s.power);
			default -> new Matrix4f();
		};
	}

	@Override
	public void jet(int side, B2RenderState s, Vector3f at, Vector3f direction) {
		Matrix4f turn = nozzle(side, s);
		turn.transformPosition(at.set(1.444F * side, 2.267F, 7.05F));
		turn.transformDirection(direction.set(0, 0, 1));
	}
}
