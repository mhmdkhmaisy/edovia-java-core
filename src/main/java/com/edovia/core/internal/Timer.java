package com.edovia.core.internal;

import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One shared daemon thread for retry delays and request timeouts. It ends by itself when idle. */
public final class Timer {

    private static final ScheduledThreadPoolExecutor EXECUTOR = create();

    private Timer() {
    }

    /**
     * Runs a task later, on the timer thread.
     *
     * @param millis how long to wait
     * @param task what to run; must be quick and never block
     * @return cancels the task
     */
    public static Future<?> after(long millis, Runnable task) {
        return EXECUTOR.schedule(task, millis, TimeUnit.MILLISECONDS);
    }

    private static ScheduledThreadPoolExecutor create() {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "edovia-timer");
            thread.setDaemon(true);
            return thread;
        });
        executor.setKeepAliveTime(30, TimeUnit.SECONDS);
        executor.allowCoreThreadTimeOut(true);
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }
}
