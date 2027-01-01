package me.whzmsa.mc.wizz.auth;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Executable concurrency checks, run by Gradle's check task. */
public final class PasswordWorkerTest {
	private static final long WAIT_SECONDS = 10;

	public static void main(String[] args) throws Exception {
		checksHashingAndDispatch();
		checksFailures();
		checksQueueAndShutdown();
		System.out.println("Password worker checks passed");
	}

	private static void checksHashingAndDispatch() throws Exception {
		BlockingQueue<Runnable> completions = new LinkedBlockingQueue<>();
		Thread owner = Thread.currentThread();
		AtomicReference<String> hash = new AtomicReference<>();
		try (PasswordWorker worker = new PasswordWorker(completions::add, 1, 1)) {
			check(worker.submit(() -> {
				check(Thread.currentThread() != owner, "bcrypt must run on worker");
				return PasswordHasher.hash("correct horse");
			}, (value, error) -> {
				check(Thread.currentThread() == owner, "completion must run on dispatcher thread");
				check(error == null, "hash must succeed");
				hash.set(value);
			}), "hash accepted");
			runCompletion(completions);
			check(hash.get() != null, "hash returned");
			AtomicBoolean valid = new AtomicBoolean();
			check(worker.submit(() -> PasswordHasher.verify("correct horse", hash.get()),
				(value, error) -> valid.set(error == null && value)), "verification accepted");
			runCompletion(completions);
			check(valid.get(), "valid password verified");
			AtomicBoolean wrongAccepted = new AtomicBoolean(true);
			check(worker.submit(() -> PasswordHasher.verify("wrong password", hash.get()),
				(value, error) -> wrongAccepted.set(error != null || value)), "wrong password check accepted");
			runCompletion(completions);
			check(!wrongAccepted.get(), "wrong password rejected");
		}
	}

	private static void checksFailures() throws Exception {
		BlockingQueue<Runnable> completions = new LinkedBlockingQueue<>();
		AtomicBoolean received = new AtomicBoolean();
		try (PasswordWorker worker = new PasswordWorker(completions::add, 1, 1)) {
			check(worker.submit(() -> { throw new IllegalStateException("test failure"); },
				(value, error) -> received.set(error instanceof IllegalStateException)), "failure accepted");
			runCompletion(completions);
			check(received.get(), "failure delivered");
		}
	}

	private static void checksQueueAndShutdown() throws Exception {
		BlockingQueue<Runnable> completions = new LinkedBlockingQueue<>();
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicBoolean queuedRan = new AtomicBoolean();
		PasswordWorker worker = new PasswordWorker(completions::add, 1, 1);
		try {
			check(worker.submit(() -> {
				started.countDown();
				try { release.await(); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
				return true;
			}, (value, error) -> {}), "first accepted");
			check(started.await(WAIT_SECONDS, TimeUnit.SECONDS), "worker started");
			check(worker.submit(() -> { queuedRan.set(true); return true; }, (value, error) -> {}), "second queued");
			check(!worker.submit(() -> true, (value, error) -> {}), "full queue rejected");
			worker.close();
			check(!worker.submit(() -> true, (value, error) -> {}), "closed worker rejected");
		} finally {
			worker.close();
			release.countDown();
		}
		check(!queuedRan.get(), "queued work discarded at shutdown");
	}

	private static void runCompletion(BlockingQueue<Runnable> completions) throws Exception {
		Runnable completion = completions.poll(WAIT_SECONDS, TimeUnit.SECONDS);
		check(completion != null, "completion arrived");
		completion.run();
	}

	private static void check(boolean condition, String description) {
		if (!condition) throw new AssertionError(description);
	}
}
