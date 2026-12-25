package io.github.boyutov.b2.flight;

/** Arithmetic with directions, stored as x, y, z. */
public final class Vectors {
	private Vectors() {
	}

	public static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	public static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	/** a + b * k */
	public static double[] plus(double[] a, double[] b, double k) {
		return new double[] {a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
	}

	public static double length(double[] a) {
		return Math.sqrt(dot(a, a));
	}

	public static double[] unit(double[] a) {
		double l = Math.max(1e-9, length(a));
		return new double[] {a[0] / l, a[1] / l, a[2] / l};
	}

	/** The part of a direction that is square to another one, as a unit vector. */
	public static double[] square(double[] a, double[] to) {
		return unit(plus(a, to, -dot(a, to)));
	}

	/** Angle between two unit vectors, 0 to pi. */
	public static double angle(double[] a, double[] b) {
		return Math.atan2(length(cross(a, b)), dot(a, b));
	}

	/** Turns a vector about a unit vector; seen along the axis a positive angle turns to the right. */
	public static double[] turned(double[] v, double[] axis, double angle) {
		double c = Math.cos(angle), s = Math.sin(angle), k = dot(v, axis) * (1 - c);
		double[] x = cross(axis, v);
		return new double[] {v[0] * c + x[0] * s + axis[0] * k, v[1] * c + x[1] * s + axis[1] * k, v[2] * c + x[2] * s + axis[2] * k};
	}

	/** Goes from one direction towards another one, but no further than the given angle. */
	public static double[] towards(double[] from, double[] to, double most) {
		double angle = angle(from, to);
		if (angle <= most) return to.clone();
		return turned(from, unit(cross(from, to)), most);
	}
}
