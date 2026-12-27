package com.tclkey.mapper;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class BootPolicyTest {
    public static void main(String[] args) throws Exception {
        BootPolicy policy = new BootPolicy();
        AtomicBoolean allowed = new AtomicBoolean(true);
        AtomicInteger polls = new AtomicInteger();
        AtomicInteger writes = new AtomicInteger();
        java.util.function.BooleanSupplier apply = () -> writes.incrementAndGet() == 1;
        BootPolicy.Pause never = ms -> { throw new AssertionError("Unexpected wait"); };
        assert !policy.run(policy.ticket(), () -> false, () -> true, never, apply);
        assert !policy.run(policy.ticket(), allowed::get, () -> false, ms -> {
            assert ms == 2000;
            polls.incrementAndGet();
        }, apply);
        assert polls.get() == 15;
        assert !policy.run(policy.ticket(), allowed::get, () -> false, ms -> allowed.set(false), apply);
        allowed.set(true);
        assert !policy.run(policy.ticket(), allowed::get, () -> {
            allowed.set(false); // Permission or preference changed in the connectivity check.
            return true;
        }, never, apply);
        allowed.set(true);
        int old = policy.ticket();
        policy.cancel();
        assert !policy.run(old, allowed::get, () -> true, never, apply);
        assert !policy.run(policy.ticket(), allowed::get, () -> false, ms -> policy.cancel(), apply);
        Thread.currentThread().interrupt();
        assert !policy.run(policy.ticket(), allowed::get, () -> true, never, apply);
        assert Thread.interrupted();
        assert writes.get() == 0;
        polls.set(0);
        assert policy.run(policy.ticket(), allowed::get, () -> polls.get() == 3,
                ms -> polls.incrementAndGet(), apply);
        assert writes.get() == 1;
        System.out.println("Boot timeout, preference, permission, manual override and interruption tests passed.");
    }
}
