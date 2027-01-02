package io.github.boyutov.b2.client.land;

import io.github.boyutov.b2.story.land.Patch;
import io.github.boyutov.b2.B2Mod;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import io.github.boyutov.b2.story.land.Strait;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * The land of the story beyond the chunks of the game. It keeps pieces of different fineness around the player, near ones fine and far ones
 * coarse, has them made by its workers and knows which of them are to be drawn.
 */
final class Horizon {
	static final int COARSEST = Patch.COARSEST;
	private static final int PER_FRAME = 6;
	private static final long KEEP = 200;
	/** How far to see, a cell may be this many times narrower than its distance, and the finest level that is used. */
	static final int REACH = 5632;
	private static final int SHARP = 72, FINEST = 1;
	/** So far around the chunks of the game the pieces get walls at the borders of all chunks, in blocks. */
	private static final int NEAR = 256;

	/** Where the player is, and so far the game draws its chunks: for the workers. */
	private record Place(double x, double z, int border) {
	}

	private final Function<Strait.Kind, Biome> climate;
	private final Map<Long, Node> roots = new HashMap<>();
	private final List<Node> near = new ArrayList<>(), drawn = new ArrayList<>();
	private final List<Node> asked = new ArrayList<>();
	private final Queue<Node> finished = new ConcurrentLinkedQueue<>();
	private final ArrayDeque<Node> queue = new ArrayDeque<>();
	private final List<Thread> workers = new ArrayList<>();
	private final Vector4f[] planes = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
	private volatile boolean closed;
	private volatile Place place = new Place(0, 0, 0);
	private volatile int[] numbers = new int[4];
	private final AtomicInteger busy = new AtomicInteger();
	private long turn;
	private int waiting;
	/** Pieces in the view that are still missing, and those near ones that are too coarse; and so far this is looked at, blocks. */
	private int lacking = 1;
	private static final int CLOSE = 900;
	/** So far the game draws its chunks, in blocks. */
	private int border;
	private double px, py, pz, lastX = Double.NaN, lastZ;
	private float lookX, lookZ, zoom = 1, clear, known;
	private long lastFrame = System.nanoTime();

	Horizon(Function<Strait.Kind, Biome> climate) {
		this.climate = climate;
		int count = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 3));
		for (int i = 0; i < count; i++) {
			Thread worker = new Thread(this::work, "Strike Wing land " + (i + 1));
			worker.setDaemon(true);
			worker.setPriority(Thread.MIN_PRIORITY);
			worker.start();
			workers.add(worker);
		}
	}

	/** Lets go of all pieces, because they are not wanted at the moment. What has been seen stays known. */
	void rest() {
		if (roots.isEmpty()) return;
		synchronized (queue) { queue.clear(); }
		roots.values().forEach(Node::close);
		roots.clear();
		near.clear();
		drawn.clear();
		clear = known = waiting = 0;
		lacking = 1;
		numbers = new int[4];
	}

	/** All pieces get a new picture. */
	void renew() { roots.values().forEach(Horizon::renew); }

	private static void renew(Node node) {
		node.stale = 1;
		if (node.parts != null) for (Node part : node.parts) renew(part);
	}

	/** Once a frame, before anything is drawn. A look through a glass needs a finer picture of what is in it. */
	void update(Vec3 camera, Matrix4fc view, Matrix4fc projection, float zoom, int chunks) {
		px = camera.x;
		py = camera.y;
		pz = camera.z;
		this.zoom = Math.max(1, Math.min(4, zoom));
		Vector4f ahead = new Vector4f(0, 0, -1, 0).mul(new Matrix4f(view).invert());
		lookX = ahead.x;
		lookZ = ahead.z;
		upload();
		planes(view, projection);
		if (turn++ % 4 == 0 || lacking > 0 || Math.abs(px - lastX) > 16 || Math.abs(pz - lastZ) > 16) {
			border = (chunks + 3) * 16;
			place = new Place(px, pz, border);
			plan();
			known = known(chunks * 16);
		}
		cull();
		// the haze goes back slowly when the land behind it is ready
		long now = System.nanoTime();
		float step = Math.min(0.1F, (now - lastFrame) / 1.5e9F);
		lastFrame = now;
		clear = Math.max(0, Math.min(1, known > 0.55F ? clear + step : clear - step));
	}

	/** 0 while there is nothing to see behind the chunks of the game, 1 when there is. */
	float clear() { return clear; }

	/** Asked while the picture is black: whether everything in the view can be seen, near things as fine as they are going to be. Then there is no haze any more either. */
	boolean there() {
		if (lacking > 0 || known < 0.55F) return false;
		clear = 1;
		return true;
	}

	/** How much of the land around the chunks of the game is known. */
	private float known(int radius) {
		float sum = 0;
		for (int i = 0; i < 32; i++) {
			double angle = i * Math.PI / 8, far = radius * (i < 16 ? 1.25 : 2);
			double x = px + Math.cos(angle) * far, z = pz + Math.sin(angle) * far;
			int width = Patch.width(COARSEST);
			Node node = roots.get(key((int) Math.floor(x / width), (int) Math.floor(z / width)));
			float found = 0;
			while (node != null) {
				if (node.mesh != null) found = node.mesh.filled;
				node = node.parts == null ? null : node.part(x, z);
			}
			sum += found;
		}
		return sum / 32;
	}

	List<Node> drawn() { return drawn; }

	private void upload() {
		for (int i = 0; i < PER_FRAME; i++) {
			Node node = finished.poll();
			if (node == null) return;
			Mesher.Shape shape;
			synchronized (node) {
				shape = node.ready;
				node.ready = null;
				if (shape == null || node.closed) continue;
			}
			Mesh old = node.mesh;
			node.mesh = Mesh.of(shape);
			if (old != null) old.close();
		}
	}

	private void plan() {
		lastX = px;
		lastZ = pz;
		near.clear();
		asked.clear();
		lacking = 0;
		int width = Patch.width(COARSEST), reach = REACH;
		for (int x = (int) Math.floor((px - reach) / width); x <= (int) Math.floor((px + reach) / width); x++) {
			for (int z = (int) Math.floor((pz - reach) / width); z <= (int) Math.floor((pz + reach) / width); z++) {
				Node node = roots.get(key(x, z));
				if (node == null) {
					node = new Node(COARSEST, x, z, null);
					if (node.distance(px, pz) > reach) continue;
					roots.put(key(x, z), node);
				}
				if (node.distance(px, pz) <= reach) visit(node, reach, false);
			}
		}
		roots.values().removeIf(node -> {
			if (turn - node.used < KEEP) return false;
			node.close();
			return true;
		});
		asked.sort(Comparator.comparingDouble(node -> node.urgency));
		waiting = asked.size();
		synchronized (queue) {
			queue.clear();
			queue.addAll(asked);
			queue.notifyAll();
		}
	}

	private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

	/** Chooses for a piece whether it is drawn itself or by its parts. */
	private void visit(Node node, int reach, boolean covered) {
		node.used = turn;
		double distance = node.distance(px, pz);
		if (distance > reach) return;
		int cell = Patch.cell(node.level);
		double wanted = (double) cell * SHARP * (zoom > 1.2F && inside(node, 0, 400) ? zoom : 1);
		// only small cells fit to the borders of the chunks beside them
		if (node.level > FINEST && distance < (node.level > 2 ? Math.max(wanted, border) : wanted)) {
			if (node.mesh != null || node.parts != null) {
				if (node.parts == null) {
					node.parts = new Node[4];
					for (int i = 0; i < 4; i++) node.parts[i] = new Node(node.level - 1, node.x * 2 + (i & 1), node.z * 2 + (i >> 1), node);
				}
				boolean ready = true;
				for (Node part : node.parts) {
					part.used = turn;
					if (part.mesh != null || part.distance(px, pz) > reach) continue;
					ready = false;
					ask(part, part.distance(px, pz), covered || node.mesh != null);
				}
				if (ready) {
					for (Node part : node.parts) visit(part, reach, true);
					return;
				}
			}
		} else if (node.parts != null && turn - node.parts[0].used > KEEP) {
			for (Node part : node.parts) part.close();
			node.parts = null;
		}
		if (node.mesh == null) ask(node, distance, covered);
		else {
			near.add(node);
			if (!node.mesh.edged && node.level <= 2 && distance < border + NEAR / 2 && node.stale == 0) node.stale = 1;
			if (node.stale != 0) ask(node, distance, true);
		}
	}

	private void ask(Node node, double distance, boolean covered) {
		if (node.mesh == null && (!covered || distance < CLOSE) && inside(node, 0, 400)) lacking++;
		if (node.working || node.ready != null || node.stale == 0 || node.stale > System.currentTimeMillis()) return;
		double toX = node.minX() + node.width() / 2.0 - px, toZ = node.minZ() + node.width() / 2.0 - pz;
		boolean behind = toX * lookX + toZ * lookZ < 0 && distance > 0;
		node.urgency = (float) (distance / Patch.cell(node.level) * (behind ? 2.5 : 1)) + (covered ? node.mesh != null ? 200 : 0 : -100000);
		asked.add(node);
	}

	private void planes(Matrix4fc view, Matrix4fc projection) {
		Matrix4f m = new Matrix4f(projection).mul(view);
		planes[0].set(m.m03() + m.m00(), m.m13() + m.m10(), m.m23() + m.m20(), m.m33() + m.m30());
		planes[1].set(m.m03() - m.m00(), m.m13() - m.m10(), m.m23() - m.m20(), m.m33() - m.m30());
		planes[2].set(m.m03() + m.m01(), m.m13() + m.m11(), m.m23() + m.m21(), m.m33() + m.m31());
		planes[3].set(m.m03() - m.m01(), m.m13() - m.m11(), m.m23() - m.m21(), m.m33() - m.m31());
	}

	/** Whether a piece between two heights is in the view at least in part. */
	private boolean inside(Node node, double lowest, double highest) {
		float x0 = (float) (node.minX() - px), z0 = (float) (node.minZ() - pz), y0 = (float) (lowest - py), y1 = (float) (highest - py);
		float x1 = x0 + node.width(), z1 = z0 + node.width();
		for (Vector4f p : planes) if (p.x * (p.x > 0 ? x1 : x0) + p.y * (p.y > 0 ? y1 : y0) + p.z * (p.z > 0 ? z1 : z0) + p.w < 0) return false;
		return true;
	}

	/** Leaves out what lies outside of the view. The pieces near the eye come first, so that they hide the others. */
	private void cull() {
		drawn.clear();
		for (Node node : near) if (node.mesh != null && node.mesh.indices > 0 && inside(node, node.mesh.lowest, node.mesh.highest)) drawn.add(node);
		drawn.sort(Comparator.comparingDouble(node -> node.distance(px, pz)));
		int faces = 0;
		for (Node node : drawn) {
			int facing = node.facing(px, pz);
			for (int group = 0; group < 5; group++) if ((facing >> group & 1) != 0) faces += node.mesh.groups[group + 1] - node.mesh.groups[group];
		}
		numbers = new int[] {drawn.size(), faces, waiting + busy.get() + finished.size(), near.size()};
	}

	private void work() {
		Palette palette = new Palette();
		Mesher mesher = new Mesher();
		try {
			while (!closed) {
				Node node = next();
				if (node == null) continue;
				busy.incrementAndGet();
				try {
					make(node, palette, mesher);
				} catch (RuntimeException e) {
					B2Mod.LOG.error("A piece of the far land cannot be made", e);
				} finally {
					node.working = false;
					busy.decrementAndGet();
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} finally {
			mesher.close();
		}
	}

	private Node next() throws InterruptedException {
		synchronized (queue) {
			while (!closed) {
				Node node = queue.poll();
				if (node == null) queue.wait(500);
				else if (!node.closed && !node.working) {
					node.working = true;
					return node;
				}
			}
			return null;
		}
	}

	private void make(Node node, Palette palette, Mesher mesher) {
		// first, because what changes from now on needs another picture
		node.stale = 0;
		Cells cells = node.rough;
		// painted with textures that are no longer in use
		if (cells == null || cells.paint != Palette.paint()) {
			Patch patch = new Patch(node.level, node.x, node.z);
			patch.fill();
			node.rough = cells = Cells.of(patch, palette, climate);
		}
		Place here = place;
		Mesher.Shape shape = mesher.build(cells, palette.rock(), node.level <= 2 && node.distance(here.x, here.z) < here.border + NEAR);
		synchronized (node) {
			if (node.ready != null && node.ready.data() != null) MemoryUtil.memFree(node.ready.data());
			node.ready = shape;
			if (node.closed) {
				if (shape.data() != null) MemoryUtil.memFree(shape.data());
				node.ready = null;
				return;
			}
		}
		finished.add(node);
	}

	/** Pieces drawn, faces drawn, pieces still to be made, pieces around the player. */
	int[] numbers() { return numbers; }

	void close() {
		closed = true;
		synchronized (queue) {
			queue.clear();
			queue.notifyAll();
		}
		roots.values().forEach(Node::close);
		roots.clear();
		near.clear();
		drawn.clear();
		finished.clear();
	}
}
