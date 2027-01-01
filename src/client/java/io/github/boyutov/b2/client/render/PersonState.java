package io.github.boyutov.b2.client.render;

import io.github.boyutov.b2.client.model.Mask;
import io.github.boyutov.b2.client.model.Pose;
import io.github.boyutov.b2.entity.PersonEntity.Gesture;
import io.github.boyutov.b2.story.Who;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** One frame of somebody from the story. It must not be the state of a player: the game gives those to its own renderer. */
public final class PersonState extends HumanoidRenderState {
	public int id;
	public Who who = Who.TECH;
	public Gesture gesture = Gesture.NONE;
	/** What he does all the time, also while a short gesture lies on top of it. */
	public Gesture rest = Gesture.NONE;
	/** Ticks since the gesture began; how much somebody speaks with his hands; how far his mouth is open now, and how loud he is. */
	public float gestureFor, talk, mouth, voice;
	/** How much he walks, 0 to 1, how many pairs of steps he has made, and blocks per tick. */
	public float move, walked, pace;
	/** He turns on the spot: how much, 0 to 1, and how far. */
	public float step, turned;
	/** Lids closed by blinking, where the eyes look beside the direction of the head, brows that go up with the voice, how hard he breathes, hair that swings. */
	public float blink, eyeX, eyeY, brows, breath, sway, lively;
	/** Planes of the face need more room between them when they are far away. */
	public float apart = 1, size = 1;
	public boolean slim, busyRight, busyLeft, hurt;
	/** All his turns when something carries him, or null. */
	public @Nullable Quaternionf turn;
	public float[] face = new float[10];
	/** What his hand reaches for, as he sees it from his soles, pixels. */
	public @Nullable Vector3f aim;
	/** The picture of a player whom he stands for. */
	public @Nullable Identifier skin;
	/** Where the eyes are in that picture, or null when nobody can tell. */
	public @Nullable Mask mask;
	public Gaffer.Light light = new Gaffer.Light();
	public Pose pose = new Pose();

	/** What the whole body does: a short gesture needs only a hand or the head. */
	public Gesture base() {
		return gesture.ticks > 0 ? rest : gesture;
	}
}
