package com.tclkey.mapper;

import java.util.function.BooleanSupplier;

/** A boot request is cancelled by a later manual decision, including off then on. */
final class BootPolicy {
    interface Pause {
        void sleep(long millis) throws InterruptedException;
    }

    private int revision;

    synchronized int ticket() { return revision; }
    synchronized void cancel() { revision++; }

    private synchronized boolean allowed(int ticket, BooleanSupplier enabled) {
        return ticket == revision && enabled.getAsBoolean();
    }

    boolean run(int ticket, BooleanSupplier enabled, BooleanSupplier connected, Pause pause,
                BooleanSupplier apply) throws InterruptedException {
        // Never interpret a timeout, missing network or unreadable setting as permission.
        for (int attempt = 0; attempt <= 15; attempt++) {
            if (Thread.currentThread().isInterrupted() || !allowed(ticket, enabled)) return false;
            if (connected.getAsBoolean()) {
                synchronized (this) {
                    return !Thread.currentThread().isInterrupted() && allowed(ticket, enabled) && apply.getAsBoolean();
                }
            }
            if (attempt < 15) pause.sleep(2000);
        }
        return false;
    }
}
