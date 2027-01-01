package io.github.boyutov.b2.story;

import io.github.boyutov.b2.B2Mod;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A piece of the story that is written down like a play: one line after the other, with pauses in between. It has a thread of its own, but never
 * runs at the same time as the game: the game stands still while it goes on, and it stands still while the game goes on. What touches the world
 * has to be done by the game itself, see {@link #game}.
 */
final class Fibre {
	/** Ends a script wherever it is. */
	static final class Stop extends Error {
		private Stop() {
			super(null, null, false, false);
		}
	}

	/** Seconds after which a script that does not come to its next pause counts as stuck. */
	private static final int PATIENCE = 20;
	private static final ThreadLocal<Fibre> MINE = new ThreadLocal<>();

	private final Thread thread;
	private final Semaphore go = new Semaphore(0), back = new Semaphore(0);
	private BooleanSupplier until = () -> true;
	private Runnable chore;
	private Throwable failure;
	private volatile boolean done, stopped;

	/** The script that has started this one, or null. */
	private final Fibre parent = MINE.get();

	Fibre(String name, Runnable script) {
		thread = new Thread(() -> {
			go.acquireUninterruptibly();
			MINE.set(this);
			try {
				if (!stopped) script.run();
			} catch (Stop e) {
				// asked to
			} catch (Throwable e) {
				failure = e;
			} finally {
				done = true;
				back.release();
			}
		}, "Strike Wing story: " + name);
		thread.setDaemon(true);
		thread.start();
	}

	/** The script that is asking, or null when it is the game. */
	static Fibre mine() {
		return MINE.get();
	}

	boolean done() {
		return done;
	}

	/** Whether another one has started it, or has started the one that did. */
	boolean under(Fibre other) {
		for (Fibre f = this; f != null; f = f.parent) if (f == other) return true;
		return false;
	}

	/** Called by the game once a tick: goes on as soon as the script has what it waits for. */
	void tick() throws Throwable {
		while (!done && until.getAsBoolean()) resume();
		if (failure != null) {
			Throwable e = failure;
			failure = null;
			throw e;
		}
	}

	private void resume() {
		hand();
		while (chore != null) {
			Runnable now = chore;
			chore = null;
			now.run();
			// what it has asked for may have been the end of everything, and so of itself
			if (done) return;
			hand();
		}
	}

	private void hand() {
		go.release();
		try {
			if (back.tryAcquire(PATIENCE, TimeUnit.SECONDS)) return;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		if (done) return;
		IllegalStateException stuck = new IllegalStateException("The story is stuck");
		stuck.setStackTrace(thread.getStackTrace());
		B2Mod.LOG.error("The story is stuck", stuck);
		stopped = done = true;
		failure = stuck;
		chore = null;
	}

	/** Ends the script. Called by the game. */
	void stop() {
		if (done) return;
		stopped = true;
		chore = null;
		go.release();
		try {
			back.tryAcquire(2, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		done = true;
	}

	// ---- called by the script ----------------------------------------------------------------------------------------------

	/** Lets the game go on until something is true; the game asks once a tick. */
	void pause(BooleanSupplier until) {
		this.until = until;
		step();
	}

	/** Lets the game do something with the world, at once. */
	<T> T game(Supplier<T> work) {
		Object[] result = new Object[1];
		RuntimeException[] wrong = new RuntimeException[1];
		chore = () -> {
			try {
				result[0] = work.get();
			} catch (RuntimeException e) {
				wrong[0] = e;
			}
		};
		step();
		if (wrong[0] != null) throw wrong[0];
		@SuppressWarnings("unchecked")
		T value = (T) result[0];
		return value;
	}

	/** Gives the word back to the game, and waits for it. */
	private void step() {
		back.release();
		go.acquireUninterruptibly();
		if (stopped) throw new Stop();
	}
}
