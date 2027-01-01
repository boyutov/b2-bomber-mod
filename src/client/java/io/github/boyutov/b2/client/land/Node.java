package io.github.boyutov.b2.client.land;

import io.github.boyutov.b2.story.land.Patch;
import org.lwjgl.system.MemoryUtil;

/** One piece of the far land. It is drawn itself or, when it is near, by its four finer parts. */
final class Node {
	final int level, x, z;
	final Node parent;
	Node[] parts;
	/** What is drawn now; null until the first picture is ready. */
	Mesh mesh;
	/** The calculated land without what has been seen, kept because it never changes. Used by the workers only. */
	volatile Cells rough;
	/** A new picture is wanted since this time, 0 if not. */
	volatile long stale = 1;
	volatile boolean working, closed;
	/** The next picture, made by a worker. */
	volatile Mesher.Shape ready;
	float urgency;
	long used;

	Node(int level, int x, int z, Node parent) {
		this.level = level;
		this.x = x;
		this.z = z;
		this.parent = parent;
	}

	int width() { return Patch.width(level); }

	double minX() { return (double) x * width(); }

	double minZ() { return (double) z * width(); }

	/** Distance from a point to the nearest border of the piece, 0 inside. */
	double distance(double px, double pz) {
		double dx = Math.max(0, Math.max(minX() - px, px - minX() - width())), dz = Math.max(0, Math.max(minZ() - pz, pz - minZ() - width()));
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** Which groups of its faces a piece can show to an eye: walls that look away from it are left out. One bit for every group, see {@link Mesher#ORDER}. */
	int facing(double px, double pz) { return (pz < minZ() + width() ? 1 : 0) | (px < minX() + width() ? 2 : 0) | (pz > minZ() ? 4 : 0) | (px > minX() ? 8 : 0) | 16; }

	/** The part in which a point of the world lies. */
	Node part(double px, double pz) { return parts[(px - minX() >= width() / 2.0 ? 1 : 0) + (pz - minZ() >= width() / 2.0 ? 2 : 0)]; }

	/** On the main thread. A worker may be about to deliver a picture for this piece, so both have to agree who frees it. */
	synchronized void close() {
		closed = true;
		if (mesh != null) mesh.close();
		mesh = null;
		Mesher.Shape shape = ready;
		ready = null;
		if (shape != null && shape.data() != null) MemoryUtil.memFree(shape.data());
		if (parts != null) for (Node part : parts) part.close();
		parts = null;
	}
}
