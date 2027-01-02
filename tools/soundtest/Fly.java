package io.github.boyutov.b2.client.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.DoubleFunction;

/**
 * Listens to the sound of aircraft without the game: one flies past somebody in every case, and what he hears is written to a file.
 *
 * <pre>
 * python3 tools/make_air.py raw loops
 * javac -d out src/client/java/io/github/boyutov/b2/client/audio/AirSynth.java tools/soundtest/Fly.java
 * java -cp out io.github.boyutov.b2.client.audio.Fly loops .
 * </pre>
 */
public final class Fly {
	private static final double TICK = 0.05, STEP = (double) AirSynth.BLOCK / AirSynth.RATE;

	private Fly() {
	}

	private static float[] load(Path folder, String name) throws IOException {
		byte[] raw = Files.readAllBytes(folder.resolve(name + ".f32"));
		float[] loop = new float[raw.length / 4];
		ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(loop);
		return AirSynth.even(loop);
	}

	/** @param way where it is at a time, @param gun seconds in which its cannon fires, @param ear height of the one who listens, @param speed with which he flies himself */
	private static void past(AirSynth.Loops loops, Path to, double seconds, AirSynth.Kind kind, DoubleFunction<double[]> way, double thrust, double burner, double[] gun, double ear, double speed) throws IOException {
		AirSynth synth = new AirSynth(loops, 0);
		AirSynth.Body body = new AirSynth.Body(kind, 1, 0);
		synth.add(body);
		int blocks = (int) (seconds / STEP);
		ByteBuffer pcm = ByteBuffer.allocate(44 + blocks * AirSynth.BLOCK * 4).order(ByteOrder.LITTLE_ENDIAN);
		pcm.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(pcm.capacity() - 8).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 2);
		pcm.putInt(AirSynth.RATE).putInt(AirSynth.RATE * 4).putShort((short) 4).putShort((short) 16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(blocks * AirSynth.BLOCK * 4);
		// ten seconds are long enough for the sound of everything that happened before
		long tick = 0;
		double begin = 10;
		for (int i = 0; i < blocks; i++) {
			double now = begin + i * STEP;
			for (; tick * TICK <= now + 0.3; tick++) {
				double t = tick * TICK - begin;
				double[] a = way.apply(t), b = way.apply(t + 0.01);
				double x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2], far = Math.sqrt(x * x + y * y + z * z);
				body.add(tick, a[0], a[1], a[2], x / far, y / far, z / far, 0.45 + 0.55 * thrust, thrust, burner, t > gun[0] && t < gun[1] ? 1 : 0, 0.66 + 0.46 * thrust, 0.92 + 0.12 * thrust);
			}
			synth.test(new AirSynth.Ear(0, now, 0, speed * (now - begin), ear, 0, speed, 0, 0, 0, 0, 1, 0, 1, speed > 0), now, now + STEP, i == 0, pcm);
		}
		Files.write(to, pcm.array());
		System.out.println(to);
	}

	private static DoubleFunction<double[]> line(double height, double beside, double speed, double when) {
		return t -> new double[] {speed * (t - when), height, beside};
	}

	public static void main(String[] args) throws IOException {
		Path in = Path.of(args[0]), to = Path.of(args[1]);
		AirSynth.Loops loops = new AirSynth.Loops(32000, load(in, "whine"), load(in, "roar"), load(in, "crackle"), load(in, "whine_big"), load(in, "roar_big"), load(in, "rocket"), load(in, "gun"), load(in, "gun_far"));
		double[] never = {1e9, 1e9};
		past(loops, to.resolve("fighter.wav"), 9, AirSynth.Kind.FIGHTER, line(32, 14, 115, 4), 1, 0.9, never, 1.7, 0);
		past(loops, to.resolve("fighter_calm.wav"), 9, AirSynth.Kind.FIGHTER, line(46, 30, 88, 4), 0.5, 0, never, 1.7, 0);
		past(loops, to.resolve("bomber.wav"), 12, AirSynth.Kind.BIG, line(80, 30, 85, 5), 0.7, 0, never, 1.7, 0);
		past(loops, to.resolve("rocket.wav"), 5, AirSynth.Kind.ROCKET, line(9, 7, 150, 2), 1, 0, never, 1.7, 0);
		past(loops, to.resolve("cannon.wav"), 9, AirSynth.Kind.FIGHTER, line(60, 60, 110, 6), 0.8, 0.3, new double[] {2, 3.1}, 1.7, 0);
		past(loops, to.resolve("cockpit.wav"), 9, AirSynth.Kind.FIGHTER, t -> new double[] {420 - 110 * (t - 4), 312, 18}, 1, 0.8, never, 300, 105);
	}
}
