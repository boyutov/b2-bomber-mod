package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.Settings;
import io.github.boyutov.b2.client.model.Acting;
import io.github.boyutov.b2.client.model.Body;
import io.github.boyutov.b2.client.model.Face;
import io.github.boyutov.b2.client.model.Look;
import io.github.boyutov.b2.client.model.Pose;
import io.github.boyutov.b2.client.story.Director;
import io.github.boyutov.b2.client.story.Breath;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.entity.PersonEntity.Mood;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.Stand;
import io.github.boyutov.b2.story.Who;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** The people of the story: bodies that bend, faces that change, and hands that do something. */
public final class PersonRenderer extends LivingEntityRenderer<PersonEntity, PersonState, HumanoidModel<PersonState>> {
	private static final Identifier POOL = B2Mod.id("textures/effect/pool.png"), PLAIN = B2Mod.id("textures/effect/plain.png");

	/** What one of them did in the picture before. */
	private static final class Memory {
		Pose last = new Pose();
		/** What his movement began with, or null when nobody has seen it. */
		@Nullable Pose from;
		final float[] face = Face.calm();
		Vec3 at = Vec3.ZERO;
		float age = -1000, walked, pace, move, yaw, step, turned, eyeX, eyeY, voice, sway, talk;
		int gesture = -1;
	}

	public PersonRenderer(EntityRendererProvider.Context context) {
		super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.42F);
	}

	@Override
	public PersonState createRenderState() {
		return new PersonState();
	}

	@Override
	public void extractRenderState(PersonEntity e, PersonState s, float partial) {
		super.extractRenderState(e, s, partial);
		ArmedEntityRenderState.extractArmedEntityRenderState(e, s, itemModelResolver, partial);
		if (!(e.memory instanceof Memory)) e.memory = new Memory();
		Memory m = (Memory) e.memory;
		s.hurt = e.hurt() && Settings.get().blood;
		Look look = Look.of(e.who(), s.hurt);
		s.nameTag = null;
		s.id = e.getId();
		s.size = e.size();
		s.who = e.who();
		s.slim = s.who.slim;
		if (s.who == Who.YOU) {
			PlayerSkin skin = e.level().getEntity(e.stands()) instanceof AbstractClientPlayer p ? p.getSkin() : DefaultPlayerSkin.getDefaultSkin();
			s.skin = skin.body().texturePath();
			s.mask = Masks.of(s.skin);
			s.slim = skin.model() == PlayerModelType.SLIM;
		}
		// somebody in an aircraft or in a scenery is exactly where his seat is
		Stand on = e.carrier();
		s.turn = null;
		if (on != null) {
			Vec3 seat = e.pinned(on, partial);
			s.x = seat.x;
			s.y = seat.y;
			s.z = seat.z;
			s.turn = e.turned(on, partial);
			s.yRot = Mth.wrapDegrees(Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot) - Mth.rotLerp(partial, e.yRotO, e.getYRot()));
			s.nameTag = null;
			if (on instanceof B2Entity a) a.crewed = a.tickCount;
		}
		s.gesture = e.shown;
		s.rest = e.rest();
		float t = s.ageInTicks, past = t - m.age;
		boolean fresh = past < 0 || past > 30;
		m.age = t;
		// feet go as far as he does
		Vec3 at = on != null ? new Vec3(s.x, s.y, s.z) : e.getPosition(partial);
		float way = (float) at.subtract(m.at).horizontalDistance(), pace = past > 0.01F ? way / past : 0;
		if (fresh || way > 1.5F || on != null || s.base().low()) pace = way = 0;
		m.at = at;
		if (past > 0.01F || fresh) {
			float soon = fresh ? 1 : 1 - (float) Math.exp(-past * 0.35F);
			m.pace = Mth.lerp(soon, m.pace, pace);
			m.move = Mth.lerp(soon, m.move, pace > 0.012F ? 1 : 0);
			float turn = fresh ? 0 : Mth.wrapDegrees(s.bodyRot - m.yaw);
			m.turned += turn * 0.075F;
			m.step = Mth.lerp(fresh ? 1 : 1 - (float) Math.exp(-past * 0.25F), m.step, pace > 0.012F ? 0 : Math.min(1, Math.abs(turn) / Math.max(0.01F, past) * 0.22F));
			m.sway = Mth.lerp(soon * 0.5F, m.sway, Mth.clamp(pace * 1.9F - turn * 0.01F, -0.5F, 0.6F));
		}
		m.walked += way / Acting.length(Math.max(m.pace, 0.04F)) / s.size;
		m.yaw = s.bodyRot;
		s.pace = m.pace;
		s.move = m.move < 0.004F ? 0 : m.move;
		s.walked = m.walked;
		s.step = m.step;
		s.turned = m.turned;
		s.sway = m.sway + 0.05F * m.move * Mth.sin(m.walked * Mth.TWO_PI * 2);
		// voice and face
		Stage.Speech speech = Stage.speech();
		boolean speaks = speech != null && speech.person() == e.getId();
		s.mouth = Math.max(Stage.mouth(e.getId(), partial), Breath.mouth(e.getId(), partial));
		float soon = fresh ? 1 : 1 - (float) Math.exp(-past * 0.16F);
		m.voice = Mth.lerp(soon, m.voice, s.mouth);
		m.talk = Mth.lerp(fresh ? 1 : 1 - (float) Math.exp(-past * 0.09F), m.talk, speaks ? 1 : 0);
		s.voice = m.voice;
		s.talk = m.talk;
		s.brows = m.voice;
		s.lively = look.lively;
		Mood mood = speaks && speech.line().mood() != null ? speech.line().mood() : e.mood();
		Face.to(m.face, mood, fresh ? 1 : 1 - (float) Math.exp(-past * 0.20F));
		System.arraycopy(m.face, 0, s.face, 0, s.face.length);
		s.breath = mood == Mood.FEAR || mood == Mood.PAIN ? 1 : mood == Mood.CRY ? 0.7F : s.move * 0.4F;
		s.blink = Face.blink(t, s.id);
		// the eyes jump to something else now and then, and they are always there before the head
		int glance = Mth.floor(t / 47 + s.id * 0.31F);
		float ex = Mth.frac(Mth.sin(glance * 12.9898F + s.id) * 43758.5F), ey = Mth.frac(Mth.sin(glance * 78.233F + s.id) * 12543.1F), lead = Mth.wrapDegrees(e.yHeadRot - e.yHeadRotO) * 0.11F;
		float quick = fresh ? 1 : 1 - (float) Math.exp(-past * 0.9F);
		m.eyeX = Mth.lerp(quick, m.eyeX, Mth.clamp((ex - 0.5F) * 0.62F * (1 - 0.6F * s.talk) - lead, -1, 1));
		m.eyeY = Mth.lerp(quick, m.eyeY, Mth.clamp((ey - 0.5F) * 0.5F, -1, 1));
		s.eyeX = m.eyeX;
		s.eyeY = m.eyeY;
		if (s.base() == Gesture.FALLEN || s.base() == Gesture.GONE) {
			// the eyes of the dead stay half open, and see nothing
			s.blink = 0.34F;
			s.eyeX = s.eyeY = s.breath = s.mouth = 0;
		}
		// what he does
		s.gestureFor = e.shownFor + partial;
		s.busyRight = !e.getMainHandItem().isEmpty() || uses(s.gesture, true) || uses(s.base(), true);
		s.busyLeft = !e.getOffhandItem().isEmpty() || uses(s.gesture, false) || uses(s.base(), false);
		Vec3 aim = e.aim(partial);
		if (aim != null) {
			Vec3 v = aim.subtract(at).scale(Acting.PIXELS);
			s.aim = new Vector3f((float) v.x, (float) v.y, (float) v.z);
			if (s.turn != null) s.turn.conjugate(new Quaternionf()).transform(s.aim);
			else s.aim.rotateY(s.bodyRot * Mth.DEG_TO_RAD);
		} else s.aim = null;
		if (m.gesture != e.seen) {
			m.from = fresh ? null : new Pose().set(m.last);
			m.gesture = e.seen;
		}
		Pose pose = Acting.pose(s);
		float k = fresh || m.from == null ? 1 : Mth.clamp(s.gestureFor / e.shown.lead, 0, 1);
		if (k < 1) pose = new Pose().set(m.from).mix(pose, k * k * (3 - 2 * k));
		m.last = pose;
		s.pose = pose;
		s.light = Gaffer.at(at.add(0, s.base().low() && on == null ? 0.5 : 1.15, 0), s.turn != null ? s.turn.conjugate(new Quaternionf()) : new Quaternionf().rotationY(s.bodyRot * Mth.DEG_TO_RAD), partial, on);
		if (on instanceof SetEntity) s.lightCoords = LightTexture.pack(11, 4);
		s.apart = 1 + (float) Math.sqrt(s.distanceToCameraSq) * 0.10F;
	}

	@Override
	protected boolean affectedByCulling(PersonEntity e) {
		return e.carrier() == null;
	}

	private static boolean uses(Gesture g, boolean right) {
		return switch (g) {
			case NONE, NOD, SHAKE, SIT, SIT_BACK, LEAN_TABLE -> false;
			case WAVE, SALUTE, POINT, LAUGH, FACEPALM, THUMB, DRINK, GIVE, TAKE, HOLD_UP, PAT, SHY, WIPE, LOOK_OUT, BECKON, HURRY, FIST -> right;
			case RADIO, HELMET -> !right;
			default -> true;
		};
	}

	@Override
	public void submit(PersonState s, PoseStack stack, SubmitNodeCollector out, CameraRenderState camera) {
		if (Director.without(s.id)) return;
		// the camera goes into his eyes
		if (s.who == Who.YOU && camera.pos.distanceToSqr(s.x, s.y + 1.6, s.z) < 0.24) return;
		stack.pushPose();
		if (s.turn != null) stack.mulPose(s.turn);
		else stack.mulPose(Axis.YP.rotationDegrees(-s.bodyRot));
		float px = s.size / Acting.PIXELS;
		stack.scale(px, px, px);
		if (s.hurt && (s.base() == Gesture.FALLEN || s.base() == Gesture.GONE || s.base() == Gesture.PRONE || s.base() == Gesture.WOUNDED)) out.submitCustomGeometry(stack, RenderTypes.entityTranslucent(POOL), (pose, buffer) -> pool(s, pose, buffer));
		Body body = new Body(s, s.pose, s.light);
		Look look = Look.of(s.who, s.hurt);
		out.submitCustomGeometry(stack, Haze.actor(getTextureLocation(s)), (pose, buffer) -> body.draw(pose, buffer, look, s.skin == null));
		if (s.skin != null) {
			out.submitCustomGeometry(stack, Haze.actor(s.skin), body::drawSkin);
			// nobody can see lids from farther away
			if (s.mask != null && s.apart < 3.4F) out.submitCustomGeometry(stack, Haze.actor(PLAIN), (pose, buffer) -> body.drawMask(pose, buffer, s.mask));
		}
		if (s.gesture != Gesture.COVERED) item(s, s.rightHandItemState, body, 0, stack, out);
		if (s.gesture != Gesture.COVERED) item(s, s.leftHandItemState, body, 1, stack, out);
		stack.popPose();
	}

	/** What runs out on the ground below somebody who lies there; it takes its time. */
	private static void pool(PersonState s, PoseStack.Pose pose, VertexConsumer out) {
		float k = Mth.clamp(s.gestureFor / 220, 0, 1), r = (3 + 12 * (float) Math.sqrt(k)) * (s.gesture == Gesture.WOUNDED ? 0.62F : 1), x = s.id % 3 - 1, z = s.gesture == Gesture.PRONE ? 5 : -5, turn = s.id * 1.7F;
		for (int i = 0; i < 4; i++) {
			float a = turn + i * Mth.HALF_PI + Mth.PI / 4, u = i == 0 || i == 3 ? 0 : 1, v = i < 2 ? 0 : 1;
			out.addVertex(pose, x + Mth.cos(a) * r, 0.22F, z - Mth.sin(a) * r).setColor(0xF0FFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(s.lightCoords).setNormal(pose, 0, 1, 0);
		}
	}

	/** The game turns things in a hand as if the arm hung down from a body that stands on its head. */
	private static void item(PersonState s, ItemStackRenderState item, Body body, int side, PoseStack stack, SubmitNodeCollector out) {
		if (item.isEmpty()) return;
		stack.pushPose();
		stack.mulPose(body.hand(side));
		stack.scale(16, 16, 16);
		stack.mulPose(Axis.XP.rotationDegrees(180));
		stack.mulPose(Axis.XP.rotationDegrees(-90));
		stack.mulPose(Axis.YP.rotationDegrees(180));
		stack.translate(0, 0.125F, -0.625F);
		item.submit(stack, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		stack.popPose();
	}

	@Override
	public Identifier getTextureLocation(PersonState s) {
		return s.who.skin(s.hurt);
	}

	@Override
	protected boolean shouldShowName(PersonEntity e, double distance) {
		return false;
	}
}
