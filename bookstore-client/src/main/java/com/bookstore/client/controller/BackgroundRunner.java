package com.bookstore.client.controller;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.concurrent.Task;

public final class BackgroundRunner {
    private final String threadName;
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private boolean closed;

    public BackgroundRunner(String threadName) {
        this.threadName = threadName;
    }

    public <T> boolean run(Callable<T> operation, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        if (busy.get() || closed)
            return false;
        busy.set(true);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return operation.call();
            }
        };
        task.setOnSucceeded(event -> finish(() -> onSuccess.accept(task.getValue())));
        task.setOnFailed(event -> finish(() -> onFailure.accept(task.getException())));
        Thread worker = new Thread(task, threadName);
        worker.setDaemon(true);
        worker.start();
        return true;
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    public void close() {
        closed = true;
    }

    private void finish(Runnable callback) {
        busy.set(false);
        if (!closed)
            callback.run();
    }
}
