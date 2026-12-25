package com.terminalvelocitycabbage.engine.scheduler;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class Scheduler {

    public static Identifier DEFAULT_ASYNC_POOL;

    private final Map<Identifier, Pool> executor;
    private final Queue<Runnable> mainThreadTasks;
    private final PriorityQueue<ScheduledTask> scheduledTasks;

    public Scheduler(Identifier defaultAsyncPoolIdentifier, int defaultPoolThreads) {
        DEFAULT_ASYNC_POOL = defaultAsyncPoolIdentifier;
        this.executor = new HashMap<>();
        registerPool(DEFAULT_ASYNC_POOL, defaultPoolThreads);
        this.mainThreadTasks = new ConcurrentLinkedQueue<>();
        this.scheduledTasks = new PriorityQueue<>(Comparator.comparingLong(t -> t.nextRun));
    }

    public Identifier registerPool(Identifier identifier, int threads) {
        return registerPool(identifier, threads, Thread.NORM_PRIORITY);
    }

    /**
     * @param identifier The pool's identifier, to schedule tasks on it
     * @param threads How many tasks it runs at once
     * @param priority Its threads' {@link Thread#setPriority priority}: below normal lets the OS run render and tick threads first
     *                 when background work (e.g. world generation) wants every core
     * @return identifier
     */
    public Identifier registerPool(Identifier identifier, int threads, int priority) {
        var defaults = Executors.defaultThreadFactory();
        executor.put(identifier, new Pool(new Semaphore(threads), Executors.newFixedThreadPool(threads, work -> {
            var thread = defaults.newThread(work);
            thread.setPriority(priority);
            return thread;
        })));
        return identifier;
    }

    //Runs work on the pool if a thread slot is free, returning null otherwise
    private FutureTask<Void> submit(Identifier identifier, Runnable work) {
        var pool = executor.get(identifier);
        if (!pool.slots().tryAcquire()) return null;
        var task = new FutureTask<Void>(work, null) {
            //Called exactly once on completion, failure or cancellation, so each slot is released exactly once
            @Override
            protected void done() {
                pool.slots().release();
            }
        };
        pool.service().execute(task);
        return task;
    }

    private record Pool(Semaphore slots, ExecutorService service) { }

    /**
     * @param asyncWork The Runnable, which should be executed off the main thread
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleAsyncTask(Runnable asyncWork) {
        return scheduleAsyncTask(DEFAULT_ASYNC_POOL, asyncWork);
    }

    /**
     * @param pool The executor Service Pool to submit this task to
     * @param asyncWork The Runnable, which should be executed off the main thread
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleAsyncTask(Identifier pool, Runnable asyncWork) {
        return scheduleAsyncTask(pool, asyncWork, -1, null);
    }

    /**
     * @param asyncWork The Runnable, which should be executed off the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleAsyncTask(Runnable asyncWork, long timeoutMillis) {
        return scheduleAsyncTask(DEFAULT_ASYNC_POOL, asyncWork, timeoutMillis);
    }

    /**
     * @param pool The executor Service Pool to submit this task to
     * @param asyncWork The Runnable, which should be executed off the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleAsyncTask(Identifier pool, Runnable asyncWork, long timeoutMillis) {
        return scheduleAsyncTask(pool, asyncWork, timeoutMillis, null);
    }

    /**
     * @param asyncWork The Runnable, which should be executed off the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @param onTimeout What happens if this task is timed out before it completes
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleAsyncTask(Runnable asyncWork, long timeoutMillis, Runnable onTimeout) {
        return scheduleAsyncTask(DEFAULT_ASYNC_POOL, asyncWork, timeoutMillis, onTimeout);
    }

    /**
     * @param asyncWork The Runnable, which should be executed off the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @param onTimeout What happens if this task is timed out before it completes
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleAsyncTask(Identifier pool, Runnable asyncWork, long timeoutMillis, Runnable onTimeout) {
        AsyncTaskHandle<Void> handle = new AsyncTaskHandle<>(null);

        var future = submit(pool, () -> {
            try {
                if (!handle.isCancelled()) {
                    asyncWork.run();
                    handle.markDone();
                }
            } catch (Exception e) {
                Log.crash("Exception occurred while running async task", e);
            }
        });
        if (future == null) return null;

        handle.setFuture(future);

        if (timeoutMillis > 0) {
            scheduleDelayedTask(() -> {
                if (!handle.isDone() && !handle.isCancelled()) {
                    handle.cancel();
                    if (onTimeout != null) {
                        onTimeout.run();
                    }
                }
            }, timeoutMillis);
        }

        return handle;
    }

    /**
     * @param asyncWork The Supplier, which should be executed off the main thread
     * @param onComplete A Consumer which accepts the result of the async work and does something with it on the main thread
     * @param <T> The type of data that is generated and consumed by the asyncWork and onComplete runnable
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public <T> TaskHandle scheduleAsyncTask(Supplier<T> asyncWork, Consumer<T> onComplete) {
        return scheduleAsyncTask(DEFAULT_ASYNC_POOL, asyncWork, onComplete, -1, null);
    }

    /**
     * @param pool The executor Service Pool to submit this task to
     * @param asyncWork The Supplier, which should be executed off the main thread
     * @param onComplete A Consumer which accepts the result of the async work and does something with it on the main thread
     * @param <T> The type of data that is generated and consumed by the asyncWork and onComplete runnable
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public <T> TaskHandle scheduleAsyncTask(Identifier pool, Supplier<T> asyncWork, Consumer<T> onComplete) {
        return scheduleAsyncTask(pool, asyncWork, onComplete, -1, null);
    }

    /**
     * @param asyncWork The Supplier, which should be executed off the main thread
     * @param onComplete A Consumer which accepts the result of the async work and does something with it on the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @param <T> The type of data that is generated and consumed by the asyncWork and onComplete runnable
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public <T> TaskHandle scheduleAsyncTask(Supplier<T> asyncWork, Consumer<T> onComplete, long timeoutMillis) {
        return scheduleAsyncTask(DEFAULT_ASYNC_POOL, asyncWork, onComplete, timeoutMillis, null);
    }

    /**
     * @param pool The executor Service Pool to submit this task to
     * @param asyncWork The Supplier, which should be executed off the main thread
     * @param onComplete A Consumer which accepts the result of the async work and does something with it on the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @param <T> The type of data that is generated and consumed by the asyncWork and onComplete runnable
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public <T> TaskHandle scheduleAsyncTask(Identifier pool, Supplier<T> asyncWork, Consumer<T> onComplete, long timeoutMillis) {
        return scheduleAsyncTask(pool, asyncWork, onComplete, timeoutMillis, null);
    }

    /**
     * @param asyncWork The Supplier, which should be executed off the main thread
     * @param onComplete A Consumer which accepts the result of the async work and does something with it on the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @param onTimeout What happens if this task is timed out before it completes
     * @param <T> The type of data that is generated and consumed by the asyncWork and onComplete runnable
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public <T> TaskHandle scheduleAsyncTask(Supplier<T> asyncWork, Consumer<T> onComplete, long timeoutMillis, Runnable onTimeout) {
        return scheduleAsyncTask(DEFAULT_ASYNC_POOL, asyncWork, onComplete, timeoutMillis, onTimeout);
    }

    /**
     * @param pool The executor Service Pool to submit this task to
     * @param asyncWork The Supplier, which should be executed off the main thread
     * @param onComplete A Consumer which accepts the result of the async work and does something with it on the main thread
     * @param timeoutMillis The maximum time in milliseconds that this task can be working before we kill it
     * @param onTimeout What happens if this task is timed out before it completes
     * @param <T> The type of data that is generated and consumed by the asyncWork and onComplete runnable
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public <T> TaskHandle scheduleAsyncTask(Identifier pool, Supplier<T> asyncWork, Consumer<T> onComplete, long timeoutMillis, Runnable onTimeout) {

        AsyncTaskHandle<T> handle = new AsyncTaskHandle<>(null);

        var future = submit(pool, () -> {
            try {
                if (handle.isCancelled()) return;
                T result = asyncWork.get();
                if (onComplete != null && !handle.isCancelled()) {
                    mainThreadTasks.add(() -> {
                        if (!handle.isCancelled()) {
                            onComplete.accept(result);
                            handle.markDone();
                        }
                    });
                }
            } catch (Exception e) {
                Log.crash("Exception occurred while running async task", e);
            }
        });
        if (future == null) return null;

        handle.setFuture(future);

        // Schedule watchdog timeout if one is needed
        if (timeoutMillis > 0) {
            scheduleDelayedTask(() -> {
                if (handle.isDone() || handle.isCancelled()) return;
                handle.cancel();
                if (onTimeout != null) onTimeout.run();
            }, timeoutMillis);
        }

        return handle;
    }

    /**
     * @param task A runnable that is executed after the specified delay
     * @param delayMillis the time in milliseconds before this task is executed
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleDelayedTask(Runnable task, long delayMillis) {
        return scheduleTask(task, delayMillis, -1);
    }

    /**
     * @param task A runnable that is executed once every 'intervalMillis' milliseconds
     * @param intervalMillis the time in milliseconds between each execution of this task
     * @return An {@link TaskHandle} representing this task in case the user needs to cancel it
     */
    public TaskHandle scheduleRepeatingTask(Runnable task, long intervalMillis) {
        return scheduleTask(task, intervalMillis, intervalMillis);
    }

    private TaskHandle scheduleTask(Runnable task, long delayMillis, long intervalMillis) {
        ScheduledTask st = new ScheduledTask(task, System.currentTimeMillis() + delayMillis, intervalMillis);
        ScheduledTaskHandle handle = new ScheduledTaskHandle(st);
        st.handle = handle;
        scheduledTasks.add(st);
        return handle;
    }

    public void update() {
        long now = System.currentTimeMillis();

        // Run due scheduled tasks
        while (!scheduledTasks.isEmpty() && scheduledTasks.peek().nextRun <= now) {
            ScheduledTask task = scheduledTasks.poll();
            if (task.handle.isCancelled()) continue; // polled already, so it is gone for good

            task.runnable.run();
            if (task.interval > 0) {
                task.nextRun = task.nextRun + task.interval;
                scheduledTasks.add(task);
            } else {
                task.handle().setDone(); // mark completed
            }
        }

        // Run any async task continuations
        Runnable continuation;
        while ((continuation = mainThreadTasks.poll()) != null) {
            continuation.run();
        }
    }

    public void shutdown() {
        executor.forEach((identifier, pool) -> {
            pool.service().shutdown();
        });
    }
}

