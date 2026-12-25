package com.terminalvelocitycabbage.engine.scheduler;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
public class SchedulerTest {

    Scheduler scheduler = null;

    private static final String TEST_NAMESPACE = "test";

    @BeforeEach
    void setup() {
        scheduler = new Scheduler(new Identifier(TEST_NAMESPACE, "scheduler", "default"), 4);
    }

    @AfterEach
    void reset() {
        scheduler.shutdown();
        scheduler = null;
    }

    @Test
    void testDelayedTaskExecution() throws InterruptedException {

        List<String> returnValues = new ArrayList<>();

        returnValues.add("delayed task 0");
        Log.info( "delayed task 0" );
        var task1 = scheduler.scheduleDelayedTask(() -> {
            returnValues.add("delayed task 1");
            Log.info( "delayed task 1" );
        }, 10);
        returnValues.add("delayed task 2");
        Log.info( "delayed task 2" );

        int iterations = 0;
        while (iterations < 15) {
            scheduler.update();
            Thread.sleep(1);
            iterations++;
        }

        assertEquals("delayed task 0", returnValues.get(0));
        assertEquals("delayed task 2", returnValues.get(1));
        assertEquals("delayed task 1", returnValues.get(2));

    }

    @Test
    void testRepeatingTaskExecution() throws InterruptedException {

        long start = System.currentTimeMillis();
        int[] runs = new int[1];

        var task = scheduler.scheduleRepeatingTask(() -> runs[0]++, 20);
        scheduler.update();
        assertEquals(0, runs[0]); //waits out its interval first

        while (runs[0] < 3) {
            scheduler.update();
            Thread.sleep(1);
        }

        assertTrue(System.currentTimeMillis() - start >= 60);
        assertFalse(task.isDone());

    }

    @Test
    void testTaskCancellation() throws InterruptedException {

        List<String> ran = new ArrayList<>();

        var repeating = scheduler.scheduleRepeatingTask(() -> ran.add("repeating"), 5);
        while (ran.size() < 3) {
            scheduler.update();
            Thread.sleep(1);
        }
        var delayed = scheduler.scheduleDelayedTask(() -> ran.add("delayed"), 5);
        repeating.cancel();
        delayed.cancel();
        ran.clear();

        //well after both were due again
        Thread.sleep(50);
        scheduler.update();
        assertEquals(List.of(), ran);
        assertTrue(repeating.isCancelled() && delayed.isCancelled());
        assertFalse(delayed.isDone());

    }

    @Test
    void testTaskCancelsItself() throws InterruptedException {

        List<String> ran = new ArrayList<>();
        TaskHandle[] handle = new TaskHandle[1];
        handle[0] = scheduler.scheduleRepeatingTask(() -> {
            ran.add("once");
            handle[0].cancel();
        }, 5);

        Thread.sleep(50);
        scheduler.update();
        scheduler.update();
        assertEquals(List.of("once"), ran);

    }

    @Test
    void testDueTasksRunInOrder() throws InterruptedException {

        List<String> ran = new ArrayList<>();
        var last = scheduler.scheduleDelayedTask(() -> ran.add("last"), 20);
        scheduler.scheduleDelayedTask(() -> ran.add("first"), 1);
        scheduler.scheduleDelayedTask(() -> ran.add("canceled"), 5).cancel();
        scheduler.scheduleDelayedTask(() -> ran.add("second"), 10);
        assertFalse(last.isDone());

        Thread.sleep(50);
        scheduler.update();
        assertEquals(List.of("first", "second", "last"), ran);
        assertTrue(last.isDone());

    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    //Runs until interrupted, as it is by cancelling it
    private static void work(CountDownLatch started, CountDownLatch interrupted) {
        started.countDown();
        try {
            Thread.sleep(10000);
        } catch (InterruptedException e) {
            interrupted.countDown();
        }
    }

    //The work runs on another thread, and what it made is handed over during an update
    @Test
    void testAsyncTask() throws InterruptedException {

        var release = new CountDownLatch(1);
        Thread[] threads = new Thread[2];
        List<Integer> results = new ArrayList<>();

        var task = scheduler.scheduleAsyncTask(
                () -> {
                    await(release);
                    threads[0] = Thread.currentThread();
                    return 3;
                },
                result -> {
                    threads[1] = Thread.currentThread();
                    results.add(result);
                }
        );

        scheduler.update();
        assertFalse(task.isDone());
        assertEquals(List.of(), results);
        release.countDown();

        while (results.isEmpty()) {
            scheduler.update();
            Thread.sleep(1);
        }

        assertEquals(List.of(3), results);
        assertTrue(task.isDone());
        assertNotSame(Thread.currentThread(), threads[0]);
        assertSame(Thread.currentThread(), threads[1]);

    }

    @Test
    void testCancelAsyncTask() throws InterruptedException {

        var started = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        List<Integer> results = new ArrayList<>();

        var task = scheduler.scheduleAsyncTask(
                () -> {
                    work(started, interrupted);
                    return 1;
                },
                results::add
        );

        await(started);
        task.cancel();
        await(interrupted);
        assertTrue(task.isCancelled());

        Thread.sleep(20);
        scheduler.update();
        assertEquals(List.of(), results);

    }

    @Test
    void testTimeoutAsyncTask() throws InterruptedException {

        var started = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        List<String> results = new ArrayList<>();

        var task = scheduler.scheduleAsyncTask(
                () -> {
                    work(started, interrupted);
                    return "finished";
                },
                results::add,
                50,
                () -> results.add("timed out")
        );
        await(started);

        while (results.isEmpty()) {
            scheduler.update();
            Thread.sleep(1);
        }
        await(interrupted);
        assertTrue(task.isCancelled());

        Thread.sleep(20);
        scheduler.update();
        assertEquals(List.of("timed out"), results);

    }

    @Test
    void testAsyncTaskInTimeDoesNotTimeOut() throws InterruptedException {

        List<String> results = new ArrayList<>();
        var ran = new CountDownLatch(1);
        scheduler.scheduleAsyncTask(() -> "finished", results::add, 30, () -> results.add("timed out"));
        var task = scheduler.scheduleAsyncTask(ran::countDown, 30, () -> results.add("timed out"));
        await(ran);

        while (results.isEmpty() || !task.isDone()) {
            scheduler.update();
            Thread.sleep(1);
        }
        Thread.sleep(50);
        scheduler.update();
        assertEquals(List.of("finished"), results);
        assertFalse(task.isCancelled());

    }

    //A full pool turns work away, for the caller to try again later
    @Test
    void testAsyncTaskInPoolOverflow() {

        var release = new CountDownLatch(1);
        Identifier pool = scheduler.registerPool(new Identifier(TEST_NAMESPACE, "pool", "customPool"), 1);

        assertNotNull(scheduler.scheduleAsyncTask(pool, () -> await(release)));
        assertNull(scheduler.scheduleAsyncTask(pool, () -> { }));
        assertNull(scheduler.scheduleAsyncTask(pool, () -> 1, _ -> { }));
        assertNotNull(scheduler.scheduleAsyncTask(() -> { })); //another pool has room
        release.countDown();

    }

    @Test
    void testAsyncTaskInPoolOverflowCallable() {

        var release = new CountDownLatch(1);
        Identifier pool = scheduler.registerPool(new Identifier(TEST_NAMESPACE, "pool", "customPool"), 1);

        assertNotNull(scheduler.scheduleAsyncTask(pool, () -> {
            await(release);
            return 1;
        }, _ -> { }));
        assertNull(scheduler.scheduleAsyncTask(pool, () -> 1, _ -> { }));
        release.countDown();

    }

    @Test
    void testPoolSlotsAreReleased() throws InterruptedException {

        Identifier pool = scheduler.registerPool(new Identifier(TEST_NAMESPACE, "pool", "customPool"), 1);

        //A finished Runnable task must free its slot for the next one
        for (int i = 0; i < 3; i++) {
            var task = scheduler.scheduleAsyncTask(pool, () -> { });
            assertNotNull(task);
            while (!task.isDone()) Thread.sleep(1);
            Thread.sleep(10);
        }
    }

}
