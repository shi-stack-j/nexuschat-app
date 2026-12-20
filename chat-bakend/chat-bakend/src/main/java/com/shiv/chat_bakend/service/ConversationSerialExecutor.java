package com.shiv.chat_bakend.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounded, fair, in-memory serial task executor partitioned by conversation ID.
 *
 * <p>Guarantees:</p>
 * <ul>
 *   <li>At most one task runs at a time for any given {@code conversationId} (strict FIFO ordering).</li>
 *   <li>Tasks for different conversations run concurrently on the shared worker pool and interleave fairly.</li>
 *   <li>Both per-conversation and global pending task counts are strictly bounded.</li>
 *   <li>No task is silently dropped (the previous drop-oldest policy has been removed).</li>
 *   <li>Rejections are reported explicitly via {@link SubmissionResult} and {@link RejectedExecutionException}.</li>
 *   <li>Queue enqueue, drain-state transitions, and empty-queue cleanup are all performed atomically
 *       under {@link ConcurrentHashMap#compute} to eliminate scheduling/cleanup race conditions.</li>
 * </ul>
 *
 * <p><strong>Durability Limitation:</strong> This scheduler is strictly in-memory and is
 * <em>not crash-durable</em>. Pending or in-flight notification tasks are lost if the JVM crashes,
 * is forcibly terminated, or shuts down before draining completes. Achieving crash-durable delivery
 * requires a persistent transactional outbox or external message broker.</p>
 */
@Component
@Slf4j
public class ConversationSerialExecutor {

    public enum SubmissionResult {
        SCHEDULED,
        REJECTED_PER_CONVERSATION_LIMIT,
        REJECTED_GLOBAL_LIMIT,
        REJECTED_POOL_SATURATED,
        REJECTED_SHUTDOWN
    }

    public record ExecutorMetrics(
            long submitted,
            long completed,
            long failed,
            long rejectedPerConversationLimit,
            long rejectedGlobalLimit,
            long rejectedPoolSaturated,
            long rejectedShutdown,
            long scheduleRetries,
            long taskRetries,
            long droppedOnShutdown,
            int activeConversations,
            int totalQueuedTasks,
            int activeWorkerTasks,
            int poolQueueSize
    ) {}

    private static final int DEFAULT_THREAD_POOL_SIZE = 16;
    private static final int DEFAULT_GLOBAL_QUEUE_CAPACITY = 10_000;
    private static final int DEFAULT_MAX_GLOBAL_PENDING_TASKS = 10_000;
    private static final int DEFAULT_MAX_PENDING_PER_CONVERSATION = 500;
    private static final int DEFAULT_MAX_SCHEDULE_RETRIES = 3;
    private static final long DEFAULT_SCHEDULE_RETRY_DELAY_MS = 25L;

    private final int maxGlobalPendingTasks;
    private final int maxPendingPerConversation;
    private final int maxScheduleRetries;
    private final long scheduleRetryDelayMs;

    private final ThreadPoolExecutor sharedWorkerPool;
    private final ScheduledExecutorService recoveryScheduler;
    private final ConcurrentHashMap<Long, ConversationTaskQueue> queues = new ConcurrentHashMap<>();
    private final AtomicInteger totalQueuedTasks = new AtomicInteger(0);
    private final AtomicInteger activeWorkerTasks = new AtomicInteger(0);
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    private final AtomicLong submittedCount = new AtomicLong();
    private final AtomicLong completedCount = new AtomicLong();
    private final AtomicLong failedCount = new AtomicLong();
    private final AtomicLong rejectedPerConversationCount = new AtomicLong();
    private final AtomicLong rejectedGlobalCount = new AtomicLong();
    private final AtomicLong rejectedPoolSaturatedCount = new AtomicLong();
    private final AtomicLong rejectedShutdownCount = new AtomicLong();
    private final AtomicLong scheduleRetryCount = new AtomicLong();
    private final AtomicLong taskRetryCount = new AtomicLong();
    private final AtomicLong droppedOnShutdownCount = new AtomicLong();

    public ConversationSerialExecutor() {
        this(
                DEFAULT_THREAD_POOL_SIZE,
                DEFAULT_GLOBAL_QUEUE_CAPACITY,
                DEFAULT_MAX_GLOBAL_PENDING_TASKS,
                DEFAULT_MAX_PENDING_PER_CONVERSATION,
                DEFAULT_MAX_SCHEDULE_RETRIES,
                DEFAULT_SCHEDULE_RETRY_DELAY_MS
        );
    }

    @Autowired
    public ConversationSerialExecutor(
            @Value("${chat.executor.thread-pool-size:16}") int threadPoolSize,
            @Value("${chat.executor.global-queue-capacity:10000}") int globalQueueCapacity,
            @Value("${chat.executor.max-global-pending-tasks:10000}") int maxGlobalPendingTasks,
            @Value("${chat.executor.max-pending-per-conversation:500}") int maxPendingPerConversation,
            @Value("${chat.executor.max-schedule-retries:3}") int maxScheduleRetries,
            @Value("${chat.executor.schedule-retry-delay-ms:25}") long scheduleRetryDelayMs
    ) {
        if (threadPoolSize <= 0 || globalQueueCapacity <= 0 || maxGlobalPendingTasks <= 0 || maxPendingPerConversation <= 0) {
            throw new IllegalArgumentException("Executor pool and queue limits must be positive integers");
        }
        this.maxGlobalPendingTasks = maxGlobalPendingTasks;
        this.maxPendingPerConversation = maxPendingPerConversation;
        this.maxScheduleRetries = Math.max(0, maxScheduleRetries);
        this.scheduleRetryDelayMs = Math.max(1L, scheduleRetryDelayMs);

        AtomicInteger threadCount = new AtomicInteger(1);
        this.sharedWorkerPool = new ThreadPoolExecutor(
                threadPoolSize,
                threadPoolSize,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(globalQueueCapacity),
                r -> {
                    Thread t = new Thread(r, "nexus-conv-worker-" + threadCount.getAndIncrement());
                    t.setDaemon(true);
                    return t;
                },
                new ThreadPoolExecutor.AbortPolicy()
        );

        this.recoveryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "nexus-conv-recovery");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Submits a task for strictly sequential execution within {@code conversationId}.
     * Throws {@link RejectedExecutionException} if the task cannot be accepted or scheduled.
     * Never silently discards queued or incoming tasks.
     */
    public void submit(Long conversationId, Runnable task) {
        submitWithRetry(conversationId, task, 0);
    }

    /**
     * Submits an idempotent task with bounded retries for execution failures.
     * Throws {@link RejectedExecutionException} if the task cannot be accepted or scheduled.
     */
    public void submitWithRetry(Long conversationId, Runnable task, int maxTaskRetries) {
        SubmissionResult result = trySubmitWithRetry(conversationId, task, maxTaskRetries);
        if (result != SubmissionResult.SCHEDULED) {
            throw new RejectedExecutionException(
                    "Task rejected for conversationId=" + conversationId + " reason=" + result
            );
        }
    }

    /**
     * Attempts to enqueue a task without throwing on capacity/shutdown rejection.
     * Callers MUST inspect the returned {@link SubmissionResult} and must not treat
     * non-{@link SubmissionResult#SCHEDULED} values as successful scheduling.
     */
    public SubmissionResult trySubmit(Long conversationId, Runnable task) {
        return trySubmitWithRetry(conversationId, task, 0);
    }

    /**
     * Attempts to enqueue an idempotent task with bounded retries for execution failures.
     */
    public SubmissionResult trySubmitWithRetry(Long conversationId, Runnable task, int maxTaskRetries) {
        if (task == null) {
            throw new IllegalArgumentException("Task must not be null");
        }
        if (maxTaskRetries < 0) {
            throw new IllegalArgumentException("maxTaskRetries must be >= 0");
        }
        if (shuttingDown.get()) {
            rejectedShutdownCount.incrementAndGet();
            log.error("Rejected task for conversation {} because executor is shutting down", conversationId);
            return SubmissionResult.REJECTED_SHUTDOWN;
        }

        if (!tryReserveGlobalSlot()) {
            rejectedGlobalCount.incrementAndGet();
            log.error("Global pending task limit ({}) reached. Rejecting task for conversation {}.",
                    maxGlobalPendingTasks, conversationId);
            return SubmissionResult.REJECTED_GLOBAL_LIMIT;
        }

        if (conversationId == null) {
            return submitUnpartitioned(task, maxTaskRetries);
        }

        TaskEnvelope envelope = new TaskEnvelope(task, maxTaskRetries, 0);
        SubmissionResult[] outcome = new SubmissionResult[]{SubmissionResult.SCHEDULED};
        boolean[] shouldSchedule = new boolean[]{false};
        ConversationTaskQueue[] targetQueue = new ConversationTaskQueue[1];

        queues.compute(conversationId, (id, existing) -> {
            if (shuttingDown.get()) {
                outcome[0] = SubmissionResult.REJECTED_SHUTDOWN;
                return existing;
            }
            ConversationTaskQueue q = existing != null ? existing : new ConversationTaskQueue();
            if (q.tasks.size() >= maxPendingPerConversation) {
                outcome[0] = SubmissionResult.REJECTED_PER_CONVERSATION_LIMIT;
                return q;
            }
            q.tasks.offer(envelope);
            targetQueue[0] = q;
            if (!q.scheduled) {
                q.scheduled = true;
                shouldSchedule[0] = true;
            }
            return q;
        });

        if (outcome[0] != SubmissionResult.SCHEDULED) {
            totalQueuedTasks.decrementAndGet();
            if (outcome[0] == SubmissionResult.REJECTED_PER_CONVERSATION_LIMIT) {
                rejectedPerConversationCount.incrementAndGet();
                log.error("Per-conversation queue limit ({}) reached for conversation {}. Rejecting task explicitly.",
                        maxPendingPerConversation, conversationId);
            } else if (outcome[0] == SubmissionResult.REJECTED_SHUTDOWN) {
                rejectedShutdownCount.incrementAndGet();
                log.error("Rejected task for conversation {} because executor began shutting down.", conversationId);
            }
            return outcome[0];
        }

        if (shouldSchedule[0]) {
            boolean scheduled = tryScheduleInitialDrain(conversationId, targetQueue[0], envelope);
            if (!scheduled) {
                return shuttingDown.get()
                        ? SubmissionResult.REJECTED_SHUTDOWN
                        : SubmissionResult.REJECTED_POOL_SATURATED;
            }
        }

        submittedCount.incrementAndGet();
        return SubmissionResult.SCHEDULED;
    }

    private SubmissionResult submitUnpartitioned(Runnable task, int maxTaskRetries) {
        TaskEnvelope envelope = new TaskEnvelope(task, maxTaskRetries, 0);
        try {
            sharedWorkerPool.execute(() -> runUnpartitionedEnvelope(envelope));
            submittedCount.incrementAndGet();
            return SubmissionResult.SCHEDULED;
        } catch (RejectedExecutionException ex) {
            totalQueuedTasks.decrementAndGet();
            if (shuttingDown.get()) {
                rejectedShutdownCount.incrementAndGet();
                log.error("Unpartitioned task rejected during shutdown", ex);
                return SubmissionResult.REJECTED_SHUTDOWN;
            }
            rejectedPoolSaturatedCount.incrementAndGet();
            log.error("Unpartitioned task rejected because shared worker pool is saturated", ex);
            return SubmissionResult.REJECTED_POOL_SATURATED;
        }
    }

    private void runUnpartitionedEnvelope(TaskEnvelope envelope) {
        totalQueuedTasks.decrementAndGet();
        activeWorkerTasks.incrementAndGet();
        try {
            envelope.task.run();
            completedCount.incrementAndGet();
        } catch (Exception ex) {
            if (envelope.attempts < envelope.maxRetries && !shuttingDown.get()) {
                envelope.attempts++;
                taskRetryCount.incrementAndGet();
                log.warn("Retrying unpartitioned task (attempt {}/{})", envelope.attempts, envelope.maxRetries, ex);
                if (tryReserveGlobalSlot()) {
                    try {
                        sharedWorkerPool.execute(() -> runUnpartitionedEnvelope(envelope));
                        return;
                    } catch (RejectedExecutionException rex) {
                        totalQueuedTasks.decrementAndGet();
                        rejectedPoolSaturatedCount.incrementAndGet();
                        failedCount.incrementAndGet();
                        log.error("Failed to re-schedule unpartitioned retry task", rex);
                        return;
                    }
                }
            }
            failedCount.incrementAndGet();
            log.error("Error executing unpartitioned task", ex);
        } finally {
            activeWorkerTasks.decrementAndGet();
        }
    }

    private boolean tryReserveGlobalSlot() {
        while (true) {
            int current = totalQueuedTasks.get();
            if (current >= maxGlobalPendingTasks) {
                return false;
            }
            if (totalQueuedTasks.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    private boolean tryScheduleInitialDrain(Long conversationId, ConversationTaskQueue q, TaskEnvelope envelope) {
        try {
            sharedWorkerPool.execute(() -> processQueue(conversationId, q));
            return true;
        } catch (RejectedExecutionException ex) {
            // Roll back the rejected task atomically so it is never reported as scheduled or orphaned.
            boolean[] removed = new boolean[]{false};
            queues.compute(conversationId, (id, current) -> {
                if (current == null || current != q) {
                    return current;
                }
                if (current.tasks.removeLastOccurrence(envelope)) {
                    removed[0] = true;
                }
                if (current.tasks.isEmpty()) {
                    current.scheduled = false;
                    return null;
                }
                // Another task may have been appended concurrently; leave scheduled=false so recovery can re-drive.
                current.scheduled = false;
                return current;
            });

            if (removed[0]) {
                totalQueuedTasks.decrementAndGet();
            }

            if (shuttingDown.get()) {
                rejectedShutdownCount.incrementAndGet();
                log.error("Task rejected by shared pool for conversation {} during shutdown.", conversationId, ex);
            } else {
                rejectedPoolSaturatedCount.incrementAndGet();
                log.error("Task rejected by shared pool for conversation {} (pool saturated). Active={}, PoolQueue={}",
                        conversationId, sharedWorkerPool.getActiveCount(), sharedWorkerPool.getQueue().size(), ex);
            }

            // If other already-accepted tasks remain on this queue, schedule a recovery drain.
            if (queues.containsKey(conversationId) && !shuttingDown.get()) {
                scheduleContinuationDrain(conversationId, q, 0);
            }
            return false;
        }
    }

    private void scheduleContinuationDrain(Long conversationId, ConversationTaskQueue q, int retryAttempt) {
        try {
            sharedWorkerPool.execute(() -> processQueue(conversationId, q));
        } catch (RejectedExecutionException ex) {
            if (shuttingDown.get()) {
                handleStrandedQueueOnShutdown(conversationId, q, ex);
                return;
            }
            if (retryAttempt < maxScheduleRetries) {
                int nextAttempt = retryAttempt + 1;
                long delayMs = scheduleRetryDelayMs * (1L << Math.min(retryAttempt, 6));
                scheduleRetryCount.incrementAndGet();
                log.warn("Pool saturated while draining conversation {}. Scheduling retry {}/{} in {}ms.",
                        conversationId, nextAttempt, maxScheduleRetries, delayMs);
                try {
                    recoveryScheduler.schedule(() -> {
                        if (shuttingDown.get()) {
                            handleStrandedQueueOnShutdown(conversationId, q, ex);
                            return;
                        }
                        scheduleContinuationDrain(conversationId, q, nextAttempt);
                    }, delayMs, TimeUnit.MILLISECONDS);
                    return;
                } catch (RejectedExecutionException schedEx) {
                    log.error("Recovery scheduler rejected retry for conversation {}", conversationId, schedEx);
                }
            }

            rejectedPoolSaturatedCount.incrementAndGet();
            int[] pending = new int[]{0};
            queues.compute(conversationId, (id, current) -> {
                if (current == q) {
                    current.scheduled = false;
                    pending[0] = current.tasks.size();
                    return current.tasks.isEmpty() ? null : current;
                }
                return current;
            });
            log.error("CRITICAL: Exhausted {} schedule retries for conversation {}. {} accepted tasks remain pending until next submission.",
                    maxScheduleRetries, conversationId, pending[0], ex);
        }
    }

    private void handleStrandedQueueOnShutdown(Long conversationId, ConversationTaskQueue q, RejectedExecutionException ex) {
        int[] stranded = new int[]{0};
        queues.compute(conversationId, (id, current) -> {
            if (current == q) {
                current.scheduled = false;
                stranded[0] = current.tasks.size();
                totalQueuedTasks.addAndGet(-stranded[0]);
                return null;
            }
            return current;
        });
        if (stranded[0] > 0) {
            droppedOnShutdownCount.addAndGet(stranded[0]);
            log.error("CRITICAL: Executor shutting down. {} queued tasks for conversation {} could not be drained (in-memory executor is not crash-durable).",
                    stranded[0], conversationId, ex);
        }
    }

    private void processQueue(Long conversationId, ConversationTaskQueue q) {
        TaskEnvelope[] nextEnvelope = new TaskEnvelope[1];

        queues.compute(conversationId, (id, current) -> {
            if (current == null || current != q) {
                return current;
            }
            TaskEnvelope polled = current.tasks.poll();
            if (polled == null) {
                current.scheduled = false;
                return null;
            }
            nextEnvelope[0] = polled;
            totalQueuedTasks.decrementAndGet();
            return current;
        });

        TaskEnvelope envelope = nextEnvelope[0];
        if (envelope == null) {
            return;
        }

        boolean requeuedForRetry = false;
        activeWorkerTasks.incrementAndGet();
        try {
            envelope.task.run();
            completedCount.incrementAndGet();
        } catch (Exception ex) {
            if (envelope.attempts < envelope.maxRetries && !shuttingDown.get()) {
                envelope.attempts++;
                taskRetryCount.incrementAndGet();
                requeuedForRetry = requeueAtHead(conversationId, q, envelope);
                if (requeuedForRetry) {
                    log.warn("Task failed for conversation {}; re-queued at head for retry {}/{}",
                            conversationId, envelope.attempts, envelope.maxRetries, ex);
                } else {
                    failedCount.incrementAndGet();
                    log.error("Task failed for conversation {} and retry could not be re-queued due to global limit",
                            conversationId, ex);
                }
            } else {
                failedCount.incrementAndGet();
                log.error("Error executing task for conversation {} (attempts={}/{})",
                        conversationId, envelope.attempts, envelope.maxRetries, ex);
            }
        } finally {
            activeWorkerTasks.decrementAndGet();
            boolean[] hasMore = new boolean[]{false};
            queues.compute(conversationId, (id, current) -> {
                if (current == null || current != q) {
                    return current;
                }
                if (current.tasks.isEmpty()) {
                    current.scheduled = false;
                    return null;
                }
                hasMore[0] = true;
                return current;
            });
            if (hasMore[0]) {
                scheduleContinuationDrain(conversationId, q, 0);
            }
        }
    }

    private boolean requeueAtHead(Long conversationId, ConversationTaskQueue q, TaskEnvelope envelope) {
        if (!tryReserveGlobalSlot()) {
            return false;
        }
        boolean[] added = new boolean[]{false};
        queues.compute(conversationId, (id, current) -> {
            if (current == q) {
                current.tasks.offerFirst(envelope);
                added[0] = true;
                return current;
            }
            return current;
        });
        if (!added[0]) {
            totalQueuedTasks.decrementAndGet();
        }
        return added[0];
    }

    public ExecutorMetrics getMetrics() {
        return new ExecutorMetrics(
                submittedCount.get(),
                completedCount.get(),
                failedCount.get(),
                rejectedPerConversationCount.get(),
                rejectedGlobalCount.get(),
                rejectedPoolSaturatedCount.get(),
                rejectedShutdownCount.get(),
                scheduleRetryCount.get(),
                taskRetryCount.get(),
                droppedOnShutdownCount.get(),
                queues.size(),
                totalQueuedTasks.get(),
                activeWorkerTasks.get(),
                sharedWorkerPool.getQueue().size()
        );
    }

    @PreDestroy
    public void shutdown() {
        shuttingDown.set(true);
        sharedWorkerPool.shutdown();
        try {
            if (!sharedWorkerPool.awaitTermination(5, TimeUnit.SECONDS)) {
                int dropped = sharedWorkerPool.shutdownNow().size();
                if (dropped > 0) {
                    log.error("Force shutdown interrupted {} queued drainer tasks", dropped);
                }
            }
        } catch (InterruptedException e) {
            sharedWorkerPool.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            recoveryScheduler.shutdownNow();
            queues.forEach((convId, q) -> handleStrandedQueueOnShutdown(convId, q, new RejectedExecutionException("Shutdown")));
        }
    }

    private static final class TaskEnvelope {
        private final Runnable task;
        private final int maxRetries;
        private int attempts;

        private TaskEnvelope(Runnable task, int maxRetries, int attempts) {
            this.task = task;
            this.maxRetries = maxRetries;
            this.attempts = attempts;
        }
    }

    private static final class ConversationTaskQueue {
        private final Deque<TaskEnvelope> tasks = new ArrayDeque<>();
        private boolean scheduled = false;
    }
}
