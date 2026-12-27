/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.movavacuum.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * The background jobs of a handler between one initialize() and the following dispose(). Cancelling a job does not stop
 * a cloud call at once, so a job may still run while the handler is already disposed or initialized again. Such a job
 * is
 * stale: it must not start new jobs and its results must not be published.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
class MovaJobs {

    /** The jobs object whose job is running in the current thread. */
    private static final ThreadLocal<@Nullable MovaJobs> CURRENT = new ThreadLocal<>();

    private final ScheduledExecutorService scheduler;
    private final List<Future<?>> futures = new ArrayList<>();
    private volatile boolean closed;

    MovaJobs(ScheduledExecutorService scheduler) {
        this.scheduler = scheduler;
    }

    /** True if the current thread runs a job whose handler has been disposed in the meantime. */
    static boolean isStale() {
        MovaJobs current = CURRENT.get();
        return current != null && current.closed;
    }

    /** Runs a job once as soon as possible. */
    void execute(Runnable job) {
        schedule(job, 0);
    }

    /** Runs a job once after a delay. */
    void schedule(Runnable job, long delaySeconds) {
        add(() -> scheduler.schedule(() -> run(job), delaySeconds, TimeUnit.SECONDS));
    }

    /** Runs a job repeatedly. */
    void repeat(Runnable job, long delaySeconds, long intervalSeconds) {
        add(() -> scheduler.scheduleWithFixedDelay(() -> run(job), delaySeconds, intervalSeconds, TimeUnit.SECONDS));
    }

    /** Cancels all jobs; from now on the ones still running are stale. */
    void close() {
        synchronized (futures) {
            closed = true;
            futures.forEach(f -> f.cancel(true));
            futures.clear();
        }
    }

    private void add(Supplier<Future<?>> start) {
        synchronized (futures) {
            if (!closed && !isStale()) {
                futures.removeIf(Future::isDone);
                futures.add(start.get());
            }
        }
    }

    private void run(Runnable job) {
        if (closed) {
            return;
        }
        CURRENT.set(this);
        try {
            job.run();
        } finally {
            CURRENT.remove();
        }
    }
}
