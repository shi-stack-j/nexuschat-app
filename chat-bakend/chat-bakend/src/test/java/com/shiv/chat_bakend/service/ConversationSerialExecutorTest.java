package com.shiv.chat_bakend.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ConversationSerialExecutorTest {

    @Test
    void preservesStrictFifoOrderWithinConversation() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(4, 100, 200, 100, 2, 10);
        try {
            int taskCount = 50;
            List<Integer> executedOrder = Collections.synchronizedList(new ArrayList<>());
            CountDownLatch done = new CountDownLatch(taskCount);
            AtomicInteger inFlight = new AtomicInteger(0);
            AtomicInteger maxConcurrent = new AtomicInteger(0);

            for (int i = 0; i < taskCount; i++) {
                final int index = i;
                executor.submit(42L, () -> {
                    int current = inFlight.incrementAndGet();
                    maxConcurrent.accumulateAndGet(current, Math::max);
                    try {
                        if (index % 5 == 0) {
                            Thread.sleep(2);
                        }
                        executedOrder.add(index);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        inFlight.decrementAndGet();
                        done.countDown();
                    }
                });
            }

            assertTrue(done.await(10, TimeUnit.SECONDS), "All tasks should complete");
            assertEquals(1, maxConcurrent.get(), "Tasks for the same conversation must never overlap");
            assertEquals(taskCount, executedOrder.size());
            for (int i = 0; i < taskCount; i++) {
                assertEquals(i, executedOrder.get(i), "FIFO order violated at index " + i);
            }

            ConversationSerialExecutor.ExecutorMetrics metrics = executor.getMetrics();
            assertEquals(taskCount, metrics.submitted());
            assertEquals(taskCount, metrics.completed());
            assertEquals(0, metrics.totalQueuedTasks());
            assertEquals(0, metrics.activeConversations());
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void allowsCrossConversationConcurrency() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(4, 100, 200, 50, 2, 10);
        try {
            CountDownLatch bothStarted = new CountDownLatch(2);
            CountDownLatch release = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(2);

            executor.submit(1L, () -> {
                bothStarted.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
            executor.submit(2L, () -> {
                bothStarted.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });

            assertTrue(bothStarted.await(5, TimeUnit.SECONDS), "Different conversations should run concurrently");
            release.countDown();
            assertTrue(done.await(5, TimeUnit.SECONDS));
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void rejectsOverflowWithoutDroppingOldestTaskPerConversation() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(1, 10, 100, 2, 0, 10);
        try {
            CountDownLatch blockerStarted = new CountDownLatch(1);
            CountDownLatch releaseBlocker = new CountDownLatch(1);
            CountDownLatch allAcceptedDone = new CountDownLatch(3);
            List<String> executed = Collections.synchronizedList(new ArrayList<>());

            // Occupies the single worker thread so subsequent tasks remain queued for conv 10
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(10L, () -> {
                        blockerStarted.countDown();
                        try {
                            releaseBlocker.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        executed.add("first");
                        allAcceptedDone.countDown();
                    }));

            assertTrue(blockerStarted.await(5, TimeUnit.SECONDS));

            // Fill per-conversation pending queue (capacity 2)
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(10L, () -> {
                        executed.add("second");
                        allAcceptedDone.countDown();
                    }));
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(10L, () -> {
                        executed.add("third");
                        allAcceptedDone.countDown();
                    }));

            // 4th task MUST be rejected explicitly, NOT drop "second"
            ConversationSerialExecutor.SubmissionResult overflow = executor.trySubmit(10L, () -> executed.add("dropped"));
            assertEquals(ConversationSerialExecutor.SubmissionResult.REJECTED_PER_CONVERSATION_LIMIT, overflow);
            assertThrows(RejectedExecutionException.class, () -> executor.submit(10L, () -> executed.add("dropped2")));

            releaseBlocker.countDown();
            assertTrue(allAcceptedDone.await(5, TimeUnit.SECONDS));
            assertEquals(List.of("first", "second", "third"), executed, "Oldest queued tasks must never be dropped");

            ConversationSerialExecutor.ExecutorMetrics metrics = executor.getMetrics();
            assertEquals(2, metrics.rejectedPerConversationLimit());
            assertEquals(3, metrics.completed());
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void enforcesGlobalPendingLimitExplicitly() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(1, 10, 2, 10, 0, 10);
        try {
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(2);

            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(1L, () -> {
                        started.countDown();
                        try {
                            release.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } finally {
                            done.countDown();
                        }
                    }));
            assertTrue(started.await(5, TimeUnit.SECONDS));

            // Global limit is 2: 2nd and 3rd queued tasks fill the global limit (1st already polled & executing)
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(2L, done::countDown));
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(3L, () -> {}));

            ConversationSerialExecutor.SubmissionResult result = executor.trySubmit(4L, () -> {});
            assertEquals(ConversationSerialExecutor.SubmissionResult.REJECTED_GLOBAL_LIMIT, result);
            assertEquals(1, executor.getMetrics().rejectedGlobalLimit());

            release.countDown();
            assertTrue(done.await(5, TimeUnit.SECONDS));
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void rejectsExplicitlyWhenSharedPoolIsSaturated() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(1, 1, 100, 10, 0, 10);
        try {
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);

            // Occupy the single worker thread
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(1L, () -> {
                        started.countDown();
                        try {
                            release.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }));
            assertTrue(started.await(5, TimeUnit.SECONDS));

            // Occupy the single pool queue slot
            assertEquals(ConversationSerialExecutor.SubmissionResult.SCHEDULED,
                    executor.trySubmit(2L, () -> {}));

            // 3rd distinct conversation overflows the shared pool queue (AbortPolicy)
            ConversationSerialExecutor.SubmissionResult rejected = executor.trySubmit(3L, () -> {});
            assertEquals(ConversationSerialExecutor.SubmissionResult.REJECTED_POOL_SATURATED, rejected);
            assertEquals(1, executor.getMetrics().rejectedPoolSaturated());

            release.countDown();
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void rejectsTasksAfterShutdown() {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(2, 10, 10, 10, 0, 10);
        executor.shutdown();
        assertEquals(ConversationSerialExecutor.SubmissionResult.REJECTED_SHUTDOWN,
                executor.trySubmit(1L, () -> {}));
        assertThrows(RejectedExecutionException.class, () -> executor.submit(1L, () -> {}));
        assertEquals(2, executor.getMetrics().rejectedShutdown());
    }

    @Test
    void retriesIdempotentTaskAtHeadWithoutBreakingOrder() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(2, 50, 100, 50, 1, 10);
        try {
            AtomicInteger attempts = new AtomicInteger(0);
            List<String> events = Collections.synchronizedList(new ArrayList<>());
            CountDownLatch done = new CountDownLatch(2);

            executor.submitWithRetry(99L, () -> {
                int attempt = attempts.incrementAndGet();
                events.add("task1-attempt-" + attempt);
                if (attempt < 3) {
                    throw new IllegalStateException("Transient failure");
                }
                done.countDown();
            }, 2);

            executor.submit(99L, () -> {
                events.add("task2");
                done.countDown();
            });

            assertTrue(done.await(5, TimeUnit.SECONDS));
            assertEquals(List.of("task1-attempt-1", "task1-attempt-2", "task1-attempt-3", "task2"), events);
            assertEquals(2, executor.getMetrics().taskRetries());
            assertEquals(0, executor.getMetrics().failed());
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void handlesConcurrentSubmitAndCleanupWithoutRaces() throws Exception {
        ConversationSerialExecutor executor = new ConversationSerialExecutor(8, 2000, 5000, 500, 2, 10);
        int conversations = 6;
        int producers = 4;
        int tasksPerProducer = 40;
        ExecutorService producerPool = Executors.newFixedThreadPool(producers);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch allDone = new CountDownLatch(producers * tasksPerProducer);
        AtomicInteger[] perConvInFlight = new AtomicInteger[conversations];
        AtomicInteger[] perConvMaxOverlap = new AtomicInteger[conversations];
        for (int i = 0; i < conversations; i++) {
            perConvInFlight[i] = new AtomicInteger(0);
            perConvMaxOverlap[i] = new AtomicInteger(0);
        }

        try {
            for (int p = 0; p < producers; p++) {
                final int producerId = p;
                producerPool.submit(() -> {
                    try {
                        startGate.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    for (int t = 0; t < tasksPerProducer; t++) {
                        int convIdx = (producerId + t) % conversations;
                        long convId = convIdx + 1L;
                        executor.submit(convId, () -> {
                            int active = perConvInFlight[convIdx].incrementAndGet();
                            perConvMaxOverlap[convIdx].accumulateAndGet(active, Math::max);
                            try {
                                Thread.yield();
                            } finally {
                                perConvInFlight[convIdx].decrementAndGet();
                                allDone.countDown();
                            }
                        });
                    }
                });
            }

            startGate.countDown();
            assertTrue(allDone.await(15, TimeUnit.SECONDS), "All stress tasks should complete without stalling");

            // Give final queue cleanup a brief moment
            long deadline = System.currentTimeMillis() + 2000;
            while (executor.getMetrics().activeConversations() > 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10);
            }

            for (int i = 0; i < conversations; i++) {
                assertEquals(1, perConvMaxOverlap[i].get(), "Overlap detected for conversation " + (i + 1));
            }
            ConversationSerialExecutor.ExecutorMetrics metrics = executor.getMetrics();
            assertEquals(producers * tasksPerProducer, metrics.completed());
            assertEquals(0, metrics.totalQueuedTasks());
            assertEquals(0, metrics.activeConversations());
        } finally {
            producerPool.shutdownNow();
            executor.shutdown();
        }
    }
}
