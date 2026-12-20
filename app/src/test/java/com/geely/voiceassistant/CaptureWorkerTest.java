package com.geely.voiceassistant;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class CaptureWorkerTest {
    @Test public void replacementWaitsForCleanupAndCancelledStartsNeverRun() throws Exception {
        CaptureWorker worker = new CaptureWorker();
        CountDownLatch opened = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger state = new AtomicInteger();
        Future<?> first = worker.start(() -> {
            opened.countDown();
            while (release.getCount() != 0) {
                try { release.await(); } catch (InterruptedException ignored) { }
            }
            state.incrementAndGet();
        });
        try {
            assertTrue(opened.await(2, TimeUnit.SECONDS));
            first.cancel(true);
            for (int i = 0; i < 100; i++) worker.start(() -> state.addAndGet(100)).cancel(true);
            assertEquals(0, state.get());
        } finally { release.countDown(); }
        worker.start(() -> assertEquals(1, state.get())).get(2, TimeUnit.SECONDS);
    }
}
