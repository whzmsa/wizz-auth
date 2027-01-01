package me.whzmsa.mc.wizz.auth;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Runs expensive password operations away from the server thread. */
final class PasswordWorker implements AutoCloseable {
	private static final int QUEUE_CAPACITY = 64;
	private final ThreadPoolExecutor workers;
	private final Executor completionExecutor;

	PasswordWorker(Executor completionExecutor) {
		this(completionExecutor, Math.min(2, Math.max(1, Runtime.getRuntime().availableProcessors())), QUEUE_CAPACITY);
	}

	PasswordWorker(Executor completionExecutor, int threads, int queueCapacity) {
		this.completionExecutor = completionExecutor;
		workers = new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS,
			new ArrayBlockingQueue<>(queueCapacity), task -> {
				Thread thread = new Thread(task, "wizz-auth-password");
				thread.setDaemon(true);
				return thread;
			});
	}

	<T> boolean submit(Supplier<T> operation, BiConsumer<T, RuntimeException> completion) {
		try {
			workers.execute(() -> {
				T result;
				try {
					result = operation.get();
				} catch (RuntimeException error) {
					dispatch(() -> completion.accept(null, error));
					return;
				}
				dispatch(() -> completion.accept(result, null));
			});
			return true;
		} catch (RejectedExecutionException error) {
			return false;
		}
	}

	private void dispatch(Runnable task) {
		if (!workers.isShutdown()) {
			try {
				completionExecutor.execute(task);
			} catch (RejectedExecutionException ignored) {
				// The server may be stopping while an operation finishes.
			}
		}
	}

	@Override
	public void close() {
		workers.shutdownNow();
	}
}
