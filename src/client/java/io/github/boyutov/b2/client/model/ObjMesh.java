package io.github.boyutov.b2.client.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringTokenizer;
import java.util.function.Predicate;

/**
 * A Wavefront OBJ file: named parts made of triangles and quads. Export from Blender and replace the file to change the model.
 * A fourth number after the position of a point says how much light reaches it, 0 to 1.
 */
public final class ObjMesh {
	/** One named object of the file. Every vertex carries its own position, normal and texture position. */
	public static final class Part {
		public final String name;
		public final float[] position, normal, uv;
		/** How much light reaches each vertex, or null when all of them stand free. */
		public final float[] shade;
		/** Four vertex numbers per face; triangles repeat the last one. */
		public final int[] quads;
		/** The same for the faces with light-emitting pixels, or an empty array. */
		public int[] glow = {};

		Part(String name, float[] position, float[] normal, float[] uv, float[] shade, int[] quads) {
			this.name = name;
			this.position = position;
			this.normal = normal;
			this.uv = uv;
			this.shade = shade;
			this.quads = quads;
		}

		public int vertices() {
			return position.length / 3;
		}

		/** Average of all vertices. */
		public float[] centre() {
			float[] c = new float[3];
			for (int i = 0; i < position.length; i++) c[i % 3] += position[i] / vertices();
			return c;
		}

		/** The faces whose middle satisfies a condition, as a part of their own. */
		public Part cut(String as, Predicate<float[]> keep) {
			Builder b = new Builder(as);
			for (int q = 0; q < quads.length; q += 4) {
				float[] m = new float[3];
				for (int k = 0; k < 4; k++) for (int a = 0; a < 3; a++) m[a] += position[quads[q + k] * 3 + a] / 4;
				if (keep.test(m)) for (int k = 0; k < 4; k++) b.copy(this, quads[q + k]);
			}
			return b.build();
		}

		/** The same part with its middle at the origin. */
		public Part centred() {
			float[] c = centre(), p = position.clone();
			for (int i = 0; i < p.length; i++) p[i] -= c[i % 3];
			return new Part(name, p, normal, uv, shade, quads);
		}
	}

	private static final class Builder {
		final String name;
		final Map<Long, Integer> known = new HashMap<>();
		float[] data = new float[1024];
		int count;
		int[] quads = new int[1024];
		int corners;
		boolean dark;

		Builder(String name) {
			this.name = name;
		}

		int vertex(long key, float x, float y, float z, float nx, float ny, float nz, float u, float v, float shade) {
			Integer old = known.get(key);
			if (old != null) return old;
			if (count * 9 + 9 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
			int o = count * 9;
			data[o] = x;
			data[o + 1] = y;
			data[o + 2] = z;
			data[o + 3] = nx;
			data[o + 4] = ny;
			data[o + 5] = nz;
			data[o + 6] = u;
			data[o + 7] = v;
			data[o + 8] = shade;
			dark |= shade < 1;
			known.put(key, count);
			return count++;
		}

		void corner(int vertex) {
			if (corners == quads.length) quads = java.util.Arrays.copyOf(quads, corners * 2);
			quads[corners++] = vertex;
		}

		void copy(Part p, int i) {
			corner(vertex(i, p.position[i * 3], p.position[i * 3 + 1], p.position[i * 3 + 2], p.normal[i * 3], p.normal[i * 3 + 1], p.normal[i * 3 + 2], p.uv[i * 2], p.uv[i * 2 + 1], p.shade == null ? 1 : p.shade[i]));
		}

		Part build() {
			float[] p = new float[count * 3], n = new float[count * 3], t = new float[count * 2], s = dark ? new float[count] : null;
			for (int i = 0; i < count; i++) {
				System.arraycopy(data, i * 9, p, i * 3, 3);
				System.arraycopy(data, i * 9 + 3, n, i * 3, 3);
				System.arraycopy(data, i * 9 + 6, t, i * 2, 2);
				if (dark) s[i] = data[i * 9 + 8];
			}
			return new Part(name, p, n, t, s, java.util.Arrays.copyOf(quads, corners));
		}
	}

	public final Map<String, Part> parts = new LinkedHashMap<>();

	public static ObjMesh read(BufferedReader reader) throws IOException {
		ObjMesh mesh = new ObjMesh();
		List<float[]> v = new ArrayList<>(), vt = new ArrayList<>(), vn = new ArrayList<>();
		Builder part = null;
		for (String line; (line = reader.readLine()) != null; ) {
			StringTokenizer t = new StringTokenizer(line);
			if (!t.hasMoreTokens()) continue;
			switch (t.nextToken()) {
				case "v" -> v.add(floats(t, t.countTokens() == 4 ? 4 : 3));
				case "vt" -> vt.add(floats(t, 2));
				case "vn" -> vn.add(floats(t, 3));
				case "o", "g" -> {
					if (part != null && part.corners > 0) mesh.parts.put(part.name, part.build());
					part = new Builder(t.nextToken());
				}
				case "f" -> {
					if (part == null) part = new Builder("mesh");
					int[] c = new int[t.countTokens()];
					for (int i = 0; i < c.length; i++) c[i] = corner(part, t.nextToken(), v, vt, vn);
					for (int i = 1; i + 1 < c.length; i += 2) {
						part.corner(c[0]);
						part.corner(c[i]);
						part.corner(c[i + 1]);
						part.corner(c[Math.min(i + 2, c.length - 1)]);
					}
				}
				default -> { }
			}
		}
		if (part != null && part.corners > 0) mesh.parts.put(part.name, part.build());
		return mesh;
	}

	private static float[] floats(StringTokenizer t, int n) {
		float[] f = new float[n];
		for (int i = 0; i < n; i++) f[i] = Float.parseFloat(t.nextToken());
		return f;
	}

	private static int corner(Builder part, String token, List<float[]> v, List<float[]> vt, List<float[]> vn) {
		String[] s = token.split("/", -1);
		int a = index(s[0], v.size()), b = s.length > 1 && !s[1].isEmpty() ? index(s[1], vt.size()) : -1, c = s.length > 2 && !s[2].isEmpty() ? index(s[2], vn.size()) : -1;
		float[] p = v.get(a), n = c < 0 ? new float[] {0, 1, 0} : vn.get(c), u = b < 0 ? new float[] {0, 0} : vt.get(b);
		// OBJ counts the texture's V from the bottom, the game from the top
		return part.vertex((long) a << 42 | (long) (b + 1) << 21 | c + 1, p[0], p[1], p[2], n[0], n[1], n[2], u[0], 1 - u[1], p.length > 3 ? p[3] : 1);
	}

	private static int index(String s, int size) {
		int i = Integer.parseInt(s);
		return i < 0 ? size + i : i - 1;
	}
}
