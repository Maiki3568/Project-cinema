package com.cinema.util;

import javafx.application.Platform;
import javafx.concurrent.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Executes database/IO work on a daemon background thread pool so JavaFX UI never freezes. */
public final class AsyncTask {
    private static final Logger log = LoggerFactory.getLogger(AsyncTask.class);
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "cinema-bg-worker");
        t.setDaemon(true);
        return t;
    });

    private AsyncTask() {}

    public static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(e -> {
            if (onSuccess != null) {
                onSuccess.accept(task.getValue());
            }
        });
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            log.error("Lỗi tác vụ nền", ex);
            if (onError != null) {
                onError.accept(ex);
            }
        });
        EXECUTOR.submit(task);
    }

    public static void runVoid(Runnable work, Runnable onSuccess, Consumer<Throwable> onError) {
        run(() -> {
            work.run();
            return null;
        }, v -> {
            if (onSuccess != null) onSuccess.run();
        }, onError);
    }

    public static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    public static void shutdown() {
        EXECUTOR.shutdownNow();
    }
}
