package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.fx.Trails;
import io.github.boyutov.b2.client.model.OutpostModel;
import io.github.boyutov.b2.entity.OutpostEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The enemy base from far away, in simple boxes, wherever the game does not draw its real blocks. */
public final class OutpostRenderer extends FarRenderer<OutpostEntity, OutpostRenderer.State> {
	private static final Identifier PLAIN = B2Mod.id("textures/effect/plain.png");
	/** From the ground nobody looks over a kilometre of land: tangents of the angle from which on the base rises over the horizon, and of the one at which it stands there. */
	private static final double UNDER = 0.010, OVER = 0.024;
	/** Within these distances it is always there, blocks. */
	private static final double CLOSE = 260, WAY = 460;
	/**
	 * Another mod may draw the ground in the same place. So the base is drawn a little nearer than it is, and smaller by as much, which looks the
	 * same. It is so little that fighters on the runway still stand on it.
	 */
	private static final float NEARER = 0.994F;
	/** Share of the distance that the player has chosen for the land up to which it can be seen. */
	private static final double CLEAR = 0.92;
	/** Faces that are smaller than this share of their distance are left out. */
	private static final float LEAST = 0.0011F;

	public static final class State extends EntityRenderState {
		OutpostModel model;
		/** Which pieces are drawn. */
		boolean[] open;
		/** From the entity to the origin of the base, and from there to the eye. */
		Vector3f origin, eye;
		float rise, night, distance;
	}

	public OutpostRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected AABB getBoundingBoxForCulling(OutpostEntity e) {
		return new AABB(e.position(), e.position()).inflate(100, 4, 100).expandTowards(0, 30, 0);
	}

	@Override
	public void extractRenderState(OutpostEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		Minecraft game = Minecraft.getInstance();
		Vec3 eye = game.gameRenderer.getMainCamera().position(), origin = Vec3.atLowerCornerOf(e.origin());
		s.model = OutpostModel.of(e);
		if (s.model == null) return;
		s.origin = origin.subtract(e.position()).toVector3f();
		s.eye = eye.subtract(origin).toVector3f();
		double flat = eye.subtract(e.position()).horizontalDistance(), up = (eye.y - e.getY()) / Math.max(1, flat);
		s.distance = (float) eye.distanceTo(e.position());
		s.rise = (float) Math.max(Mth.smoothstep(Mth.clamp((up - UNDER) / (OVER - UNDER), 0, 1)), Mth.clamp((WAY - flat) / (WAY - CLOSE), 0, 1));
		s.night = Mth.clamp((0.8F - Trails.daylight(e.level())) / 0.45F, 0, 1);
		int view = game.options.getEffectiveRenderDistance();
		s.open = new boolean[s.model.pieces.size()];
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int i = 0; i < s.open.length; i++) {
			OutpostModel.Piece p = s.model.pieces.get(i);
			// the outermost chunks are hidden by the haze of the game
			boolean near = Math.hypot(p.chunkX() * 16 + 8 - eye.x, p.chunkZ() * 16 + 8 - eye.z) < view * 16 * CLEAR - 8 && e.level().getChunkSource().hasChunk(p.chunkX(), p.chunkZ());
			s.open[i] = !near || !game.levelRenderer.isSectionCompiledAndVisible(at.set(p.chunkX() * 16 + 8, e.origin().getY(), p.chunkZ() * 16 + 8));
		}
	}

	@Override
	public void submit(State s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.model == null || s.rise < 0.02F) return;
		stack.pushPose();
		stack.last().pose().mulLocal(new Matrix4f().scaling(NEARER));
		stack.translate(s.origin.x, s.origin.y + 1, s.origin.z);
		stack.scale(1, s.rise, 1);
		stack.translate(0, -1, 0);
		out.submitCustomGeometry(stack, Haze.flat(PLAIN), (pose, buffer) -> {
			for (int i = 0; i < s.open.length; i++) if (s.open[i]) draw(pose, buffer, s.model.pieces.get(i).faces(), s);
		});
		if (s.night > 0.03F && !s.model.lamps.isEmpty()) {
			Quaternionf facing = new Quaternionf(camera.orientation);
			out.order(B2Renderer.HALOS).submitCustomGeometry(stack, Haze.glow(B2Renderer.FLARE), (pose, buffer) -> {
				for (Vector3f lamp : s.model.lamps) B2Renderer.halo(pose, buffer, lamp, facing, 0.4F + s.distance * 0.0032F, 0xFFE2A8, s.night * 0.8F);
			});
		}
		stack.popPose();
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer out, int[] faces, State s) {
		float least = s.distance * LEAST;
		for (int o = 0; o < faces.length; o += OutpostModel.SIZE) {
			int x0 = faces[o], y0 = faces[o + 1], z0 = faces[o + 2], x1 = faces[o + 3], y1 = faces[o + 4], z1 = faces[o + 5];
			if (Math.max(Math.max(x1 - x0, y1 - y0), z1 - z0) < least) continue;
			int colour = faces[o + 7], light = (colour & OutpostModel.SHINES) != 0 ? LightTexture.FULL_BRIGHT : LightTexture.FULL_SKY;
			colour |= 0xFF000000;
			switch (Direction.values()[faces[o + 6]]) {
				case UP -> {
					if (s.eye.y > y1) quad(pose, out, colour, light, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
				}
				case NORTH -> {
					if (s.eye.z < z0) quad(pose, out, colour, light, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
				}
				case SOUTH -> {
					if (s.eye.z > z1) quad(pose, out, colour, light, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
				}
				case WEST -> {
					if (s.eye.x < x0) quad(pose, out, colour, light, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
				}
				case EAST -> {
					if (s.eye.x > x1) quad(pose, out, colour, light, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
				}
				default -> { }
			}
		}
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer out, int colour, int light, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
		corner(pose, out, colour, light, ax, ay, az);
		corner(pose, out, colour, light, bx, by, bz);
		corner(pose, out, colour, light, cx, cy, cz);
		corner(pose, out, colour, light, dx, dy, dz);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer out, int colour, int light, float x, float y, float z) {
		out.addVertex(pose, x, y, z).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
	}
}
