package com.geely.voiceassistant;

import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** A replacement service cannot open a recorder before its predecessor has closed it. */
final class CaptureWorker {
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(0, 1, 1, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> new Thread(task, "gva-mic"));

    Future<?> start(Runnable loop) {
        FutureTask<Void> task = new FutureTask<>(loop, null) {
            @Override protected void done() {
                if (isCancelled()) executor.remove(this);
            }
        };
        executor.execute(task);
        return task;
    }
}
